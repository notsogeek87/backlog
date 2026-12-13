package com.davidgcd.backlog.util

import org.junit.Assert.assertEquals
import org.junit.Test

class BabelioTest {
    @Test
    fun opensResultsWithEncodedTitle() {
        assertEquals(
            "Recherche=%C3%89t%C3%A9+%26+mer&recherche=",
            babelioSearchBody("  Été & mer  ").decodeToString(),
        )
    }

    @Test
    fun searchesByIsbn() {
        assertEquals(
            "Recherche=9782070360024&recherche=",
            babelioSearchBody("9782070360024").decodeToString(),
        )
    }
}
