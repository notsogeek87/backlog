package com.davidgcd.backlog.data.csv

import com.davidgcd.backlog.data.local.BookEntity
import com.davidgcd.backlog.model.ReadStatus
import com.davidgcd.backlog.util.Isbn
import com.davidgcd.backlog.util.LibraryQuery
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import kotlin.math.roundToInt

/** Reads Babelio's French library export without a Babelio account or a network request. */
internal class BabelioCsv private constructor(
    private val delimiter: Char,
    private val columns: List<String>,
) {
    fun parse(line: String, now: Long = System.currentTimeMillis()): BookEntity? {
        val fields = CsvFormat.parseRow(line, delimiter)
        fun field(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
            fields.getOrNull(columns.indexOf(name))?.trim()?.takeIf { it.isNotEmpty() }
        }

        val isbn = Isbn.fromQuery(field("isbn", "isbn13", "ean", "isbn10").orEmpty())
        val year = field("date de publication", "date parution", "date de parution", "annee")
            ?.let { yearPattern.find(it)?.value }
        val status = when (LibraryQuery.normalize(field("statut").orEmpty())) {
            "lu" -> ReadStatus.READ
            "en cours" -> ReadStatus.READING
            "abandonne" -> ReadStatus.ABANDONED
            else -> ReadStatus.TO_READ
        }
        val rating = field("note")?.replace(',', '.')?.toDoubleOrNull()
            ?.takeIf { it in 0.5..5.0 }?.roundToInt()
        val addedAt = field("date d'entree", "date d'entree dans babelio", "date d'ajout", "date ajout")
            ?.let(::dateMillis)
        return BookCsv.fromRow(now) { column ->
            when (column) {
                "name" -> field("titre")
                "authors" -> field("auteur", "auteurs")?.let { author ->
                    // The export puts the surname first. Keep compound names as supplied.
                    val names = author.split(Regex("\\s+"))
                    if (names.size == 2) "${names[1]} ${names[0]}" else author
                }
                "isbn13" -> Isbn.toIsbn13(isbn)
                "isbn10" -> Isbn.toIsbn10(isbn)
                "publisher" -> field("editeur", "edition")
                "publishedYear" -> year
                "status" -> status.name
                "rating" -> rating?.toString()
                "addedAt" -> addedAt?.toString()
                else -> null
            }
        }
    }

    companion object {
        private val yearPattern = Regex("""\b(?:1\d{3}|20\d{2})\b""")
        private val dateFormats = listOf(DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT))

        fun detect(header: String): BabelioCsv? {
            for (delimiter in listOf(';', ',', '\t')) {
                val columns = CsvFormat.parseRow(header.removePrefix("\uFEFF"), delimiter)
                    .map { LibraryQuery.normalize(it.replace('’', '\'').replace('`', '\'')) }
                if ("titre" in columns && ("auteur" in columns || "auteurs" in columns) &&
                    columns.any { it in setOf("isbn", "isbn13", "isbn10", "ean") } && "statut" in columns
                ) {
                    return BabelioCsv(delimiter, columns)
                }
            }
            return null
        }

        private fun dateMillis(value: String): Long? = dateFormats.firstNotNullOfOrNull { format ->
            try {
                val dateTime = if (format == DateTimeFormatter.ISO_LOCAL_DATE && ' ' in value) {
                    LocalDateTime.parse(value.replace(' ', 'T'))
                } else {
                    LocalDate.parse(value, format).atStartOfDay()
                }
                dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                null
            }
        }
    }
}
