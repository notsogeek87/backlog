package com.davidgcd.backlog.data.csv

import com.davidgcd.backlog.model.ReadStatus
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BabelioCsvTest {
    @Test
    fun `French export imports the reading state and metadata`() {
        val format = requireNotNull(
            BabelioCsv.detect("\uFEFFISBN;Titre;Auteur;Éditeur;Date de publication;Date d`entrée dans Babelio;Statut;Note"),
        )
        val book = requireNotNull(
            format.parse("978-2-07-036822-8;\"Dune; tome 1\";Herbert Frank;Gallimard;2020-01-01;2024-06-09 19:07:24;Lu;4,5", now = 42),
        )

        assertEquals("Dune; tome 1", book.title)
        assertEquals("Frank Herbert", book.authors)
        assertEquals("9782070368228", book.isbn13)
        assertEquals("Gallimard", book.publisher)
        assertEquals(2020, book.publishedYear)
        assertEquals(ReadStatus.READ.name, book.status)
        assertEquals(5, book.userRating)
        assertEquals(
            LocalDateTime.of(2024, 6, 9, 19, 7, 24).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            book.addedAt,
        )
        assertNull(book.completedAt)
    }

    @Test
    fun `unrated wishlist books need neither an ISBN nor a catalogue match`() {
        val format = requireNotNull(BabelioCsv.detect("ISBN,Titre,Auteur,Statut,Note"))
        val book = requireNotNull(format.parse("SI1035858976,Les Brumes,Test Anne,Pense-bête,0"))

        assertEquals(ReadStatus.TO_READ.name, book.status)
        assertNull(book.isbn13)
        assertNull(book.userRating)
        assertNull(format.parse(",,Anne Test,Lu,3"))
    }

    @Test
    fun `Backlog files keep their existing format`() {
        assertNull(BabelioCsv.detect(BookCsv.HEADER.joinToString(",")))
        assertNull(BabelioCsv.detect("name,igdbId,status"))
    }
}
