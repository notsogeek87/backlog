package com.davidgcd.backlog.data.babelio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BabelioLookupTest {
    @Test
    fun `a unique numeric identifier yields a direct link`() {
        val response = """{"results":{"bindings":[{"babelio":{"value":"3874"}}]}}"""
        assertEquals("https://www.babelio.com/livres/wd/3874", BabelioLookup.readBookUrl(response))
    }

    @Test
    fun `ambiguous empty and invalid responses yield no direct link`() {
        assertNull(BabelioLookup.readBookUrl("""{"results":{"bindings":[{"babelio":{"value":"3874"}},{"babelio":{"value":"362126"}}]}}"""))
        assertNull(BabelioLookup.readBookUrl("""{"results":{"bindings":[]}}"""))
        assertNull(BabelioLookup.readBookUrl("""{"results":{"bindings":[{"babelio":{"value":"invalid"}}]}}"""))
        assertNull(BabelioLookup.readBookUrl("<html>Service indisponible</html>"))
    }
}
