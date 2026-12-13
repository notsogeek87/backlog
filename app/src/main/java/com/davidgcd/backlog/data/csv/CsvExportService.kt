package com.davidgcd.backlog.data.csv

import android.content.Context
import android.net.Uri
import com.davidgcd.backlog.data.local.GameEntity
import com.davidgcd.backlog.data.local.GameJsonCache

class CsvExportService(private val context: Context) {

    fun export(uri: Uri, games: List<GameEntity>) {
        write(uri, render(games))
    }

    /** Le CSV complet en mémoire : une erreur de génération survient avant que le fichier cible ne soit touché. */
    fun render(games: List<GameEntity>): ByteArray {
        val csv = StringBuilder()
        csv.appendLine(CsvFormat.writeRow(CsvColumn.EXPORT_ORDER.map { it.header }))
        games.forEach { game -> csv.appendLine(CsvFormat.writeRow(row(game))) }
        return csv.toString().toByteArray(Charsets.UTF_8)
    }

    /** Écrit [content] dans [uri] en mode « wt » (tronque puis écrit) ; échoue si le fournisseur n'ouvre pas le flux. */
    fun write(uri: Uri, content: ByteArray) {
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw java.io.IOException("Impossible d'ouvrir $uri en écriture")
        output.use { it.write(content) }
    }

    private fun row(game: GameEntity): List<String> = CsvColumn.EXPORT_ORDER.map { column ->
        when (column) {
            CsvColumn.NAME -> game.name
            CsvColumn.IGDB_ID -> game.igdbId.toString()
            // A machine format, never a localized date — game.firstReleaseDate is already UTC epoch seconds.
            CsvColumn.RELEASE_DATE -> game.firstReleaseDate?.let {
                java.time.Instant.ofEpochSecond(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
            } ?: ""
            CsvColumn.GENRES -> GameJsonCache.genreNames(game).joinToString(";")
            CsvColumn.PLATFORMS -> GameJsonCache.platformNames(game).joinToString(";")
            CsvColumn.ARCHIVED -> game.isArchived.toString()
            CsvColumn.STEAM_APP_ID -> game.steamAppId?.toString() ?: ""
            CsvColumn.STATUS -> game.status
            CsvColumn.RANK -> game.userRank?.toString() ?: ""
            CsvColumn.USER_RATING -> game.userRating?.toString() ?: ""
            CsvColumn.COMPLETED_AT -> game.completedAt?.toString() ?: ""
        }
    }
}
