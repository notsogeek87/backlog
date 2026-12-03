package com.davidgcd.backlog.ui.search

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.davidgcd.backlog.ui.components.MediaType
import com.davidgcd.backlog.ui.components.SearchScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchHistoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun restoresQueriesInOrderWithTheirScope() {
        val history = SearchHistory(context, MediaType.GAMES)
        history.record("  Zelda  ", SearchScope.LIBRARY)
        history.record("Hades", SearchScope.CATALOG)
        history.record("zelda", SearchScope.LIBRARY)
        history.record("Zelda", SearchScope.CATALOG)
        history.record("  ", SearchScope.LIBRARY)

        assertEquals(
            listOf(
                RecentSearch("Zelda", SearchScope.CATALOG),
                RecentSearch("zelda", SearchScope.LIBRARY),
                RecentSearch("Hades", SearchScope.CATALOG),
            ),
            SearchHistory(context, MediaType.GAMES).entries,
        )
        assertTrue(SearchHistory(context, MediaType.MOVIES).entries.isEmpty())
    }

    @Test
    fun retainsOnlyTheTenMostRecentQueries() {
        val history = SearchHistory(context, MediaType.BOOKS)
        for (number in 1..12) {
            history.record("Livre $number", SearchScope.CATALOG)
        }

        assertEquals(
            (12 downTo 3).map { RecentSearch("Livre $it", SearchScope.CATALOG) },
            SearchHistory(context, MediaType.BOOKS).entries,
        )
    }
}
