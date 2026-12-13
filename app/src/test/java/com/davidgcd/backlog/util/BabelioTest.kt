package com.davidgcd.backlog.util

import org.junit.Assert.assertEquals
import org.junit.Test

class BabelioTest {
    @Test
    fun opensResultsWithEncodedTitle() {
        assertEquals(
            "https://www.babelio.com/resrecherche.php?Recherche=%C3%89t%C3%A9+%26+mer",
            babelioSearchUrl("  Été & mer  "),
        )
    }

    @Test
    fun searchesByIsbn() {
        assertEquals(
            "https://www.babelio.com/resrecherche.php?Recherche=9782070360024",
            babelioSearchUrl("9782070360024"),
        )
    }
}
