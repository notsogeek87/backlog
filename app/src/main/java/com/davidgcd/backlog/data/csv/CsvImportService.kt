package com.davidgcd.backlog.data.csv

import android.content.Context
import android.net.Uri
import com.davidgcd.backlog.data.repository.BacklogRepository
import com.davidgcd.backlog.data.repository.BookAddResult
import com.davidgcd.backlog.data.repository.BookRepository
import com.davidgcd.backlog.model.GameStatus
import com.davidgcd.backlog.util.AppLogger
import com.davidgcd.backlog.util.TitleSimilarity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** [cancelled] = the user stopped the import midway; the counts cover the rows processed until then. */
data class CsvImportResult(
    val added: Int,
    val skipped: Int,
    val failedNames: List<String>,
    val cancelled: Boolean = false,
)

/** [done] rows processed out of [total] data rows. */
data class CsvImportProgress(val done: Int, val total: Int)

/**
 * Rows with an `igdbId` resolve directly against IGDB; a name-only row (the
 * historical CSVColumn.acceptedHeaders case on iOS) goes through a search
 * ranked by [TitleSimilarity], same disambiguation the iOS import uses for
 * name-only rows. A row that can't be resolved is skipped, never aborts the
 * whole import.
 */
class CsvImportService(
    private val context: Context,
    private val repository: BacklogRepository,
    /** Where `BOOK` rows go; without it (or for a file with none) only games are imported. */
    private val bookRepository: BookRepository? = null,
) {
    suspend fun import(uri: Uri, onProgress: (CsvImportProgress) -> Unit = {}): CsvImportResult {
        val bytes = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } ?: return CsvImportResult(added = 0, skipped = 0, failedNames = emptyList())
        val text = try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            bytes.toString(Charset.forName("windows-1252"))
        }
        val lines = text.removePrefix("\uFEFF").lineSequence().toList()

        if (lines.isEmpty()) return CsvImportResult(added = 0, skipped = 0, failedNames = emptyList())

        val babelio = BabelioCsv.detect(lines.first())
        val header = CsvFormat.parseRow(lines.first()).map { it.trim() }
        val nameIndex = header.indexOf(CsvColumn.NAME.header)
        val idIndex = header.indexOf(CsvColumn.IGDB_ID.header)
        val archivedIndex = header.indexOf(CsvColumn.ARCHIVED.header)
        val statusIndex = header.indexOf(CsvColumn.STATUS.header)
        val rankIndex = header.indexOf(CsvColumn.RANK.header)
        val ratingIndex = header.indexOf(CsvColumn.USER_RATING.header)
        val completedIndex = header.indexOf(CsvColumn.COMPLETED_AT.header)
        // Files written before books existed have no type column: every row is a game.
        val typeIndex = header.indexOf(BookCsv.TYPE_HEADER)

        var added = 0
        var skipped = 0
        val failedNames = mutableListOf<String>()

        val rows = lines.drop(1).filter { it.isNotBlank() }
        var cancelled = false
        onProgress(CsvImportProgress(done = 0, total = rows.size))

        try {
            rows.forEachIndexed { index, line ->
                val fields = CsvFormat.parseRow(line)
                val type = typeIndex.takeIf { it >= 0 }?.let { fields.getOrNull(it) }
                if (babelio != null || BookCsv.isBook(type)) {
                    // A book comes from the file; what it lacks (cover, description…) is completed from Open Library, best effort.
                    val book = if (babelio != null) {
                        babelio.parse(line)
                    } else {
                        BookCsv.fromRow { column ->
                            header.indexOf(column).takeIf { it >= 0 }?.let { fields.getOrNull(it) }?.trim()?.ifEmpty { null }
                        }
                    }
                    try {
                        val books = bookRepository
                        if (book != null && books != null && books.addSaved(books.completeFromCatalog(book)) is BookAddResult.Added) {
                            added++
                        } else {
                            skipped++
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLogger.network.warn("Book CSV import row failed: ${e.message}")
                        skipped++
                        book?.title?.let(failedNames::add)
                    } finally {
                        onProgress(CsvImportProgress(done = index + 1, total = rows.size))
                    }
                    return@forEachIndexed
                }
                val name = nameIndex.takeIf { it >= 0 }?.let { fields.getOrNull(it) }?.trim().orEmpty()
                val igdbId = idIndex.takeIf { it >= 0 }?.let { fields.getOrNull(it) }?.trim()?.toLongOrNull()
                val archived = archivedIndex.takeIf { it >= 0 }
                    ?.let { fields.getOrNull(it) }?.trim()?.toBooleanStrictOrNull() ?: false
                val status = statusIndex.takeIf { it >= 0 }
                    ?.let { fields.getOrNull(it) }?.let(GameStatus::fromName) ?: GameStatus.BACKLOG

                val rank = rankIndex.takeIf { it >= 0 }?.let { fields.getOrNull(it) }?.trim()?.toIntOrNull()?.takeIf { it > 0 }
                val rating = ratingIndex.takeIf { it >= 0 }?.let { fields.getOrNull(it) }?.trim()?.toIntOrNull()?.takeIf { it in 1..10 }
                val completedAt = completedIndex.takeIf { it >= 0 }?.let { fields.getOrNull(it) }?.trim()?.toLongOrNull()

                try {
                    val game = when {
                        igdbId != null -> repository.fetchRemoteGame(igdbId)
                        name.isNotBlank() -> resolveByName(name)
                        else -> null
                    }

                    if (game == null) {
                        skipped++
                        if (name.isNotBlank()) failedNames.add(name)
                        return@forEachIndexed
                    }

                    repository.addToBacklog(game)
                    if (archived) {
                        repository.findEntity(game.id)?.let { repository.setArchived(it, archived = true) }
                    }
                    if (status != GameStatus.BACKLOG) {
                        repository.findEntity(game.id)?.let { repository.setStatus(it, status) }
                    }
                    if (rank != null) repository.setRank(game.id, rank)
                    repository.findEntity(game.id)?.let { saved ->
                        if (rating != null) repository.setUserRating(saved, rating)
                        // The date the game was finished (a re-import must not move it to today).
                        if (completedAt != null && status == GameStatus.COMPLETED) repository.setCompletedAt(saved, completedAt)
                    }
                    added++
                } catch (t: kotlinx.coroutines.CancellationException) {
                    throw t
                } catch (t: Throwable) {
                    AppLogger.network.warn("CSV import row failed for \"$name\": ${t.message}")
                    skipped++
                    if (name.isNotBlank()) failedNames.add(name)
                } finally {
                    onProgress(CsvImportProgress(done = index + 1, total = rows.size))
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Games already added stay; report them instead of dropping the whole result.
            cancelled = true
        }

        return CsvImportResult(added, skipped, failedNames, cancelled)
    }

    private suspend fun resolveByName(name: String) =
        repository.searchGames(name)
            .maxByOrNull { TitleSimilarity.similarity(it.name, name) }
            ?.takeIf { TitleSimilarity.matches(it.name, name) }
}
