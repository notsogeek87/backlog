package com.davidgcd.backlog.ui.search

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.davidgcd.backlog.R
import com.davidgcd.backlog.ui.components.MediaType
import com.davidgcd.backlog.ui.components.SearchScope
import com.davidgcd.backlog.ui.theme.Glass
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal data class RecentSearch(val query: String, val scope: SearchScope)

internal class SearchHistory(context: Context, media: MediaType) {
    private val preferences = context.getSharedPreferences("search_history", Context.MODE_PRIVATE)
    private val key = media.name

    var entries by mutableStateOf(read())
        private set

    fun record(query: String, scope: SearchScope) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val updated = (listOf(RecentSearch(trimmed, scope)) + entries.filterNot {
            it.scope == scope && it.query.equals(trimmed, ignoreCase = true)
        }).take(MAX_ENTRIES)
        if (updated == entries) return

        val json = JSONArray()
        updated.forEach {
            json.put(JSONObject().put("query", it.query).put("scope", it.scope.name))
        }
        preferences.edit().putString(key, json.toString()).apply()
        entries = updated
    }

    private fun read(): List<RecentSearch> {
        val stored = preferences.getString(key, null) ?: return emptyList()
        val json = try {
            JSONArray(stored)
        } catch (_: JSONException) {
            return emptyList()
        }
        return buildList {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val query = item.optString("query")
                val scope = SearchScope.entries.firstOrNull { it.name == item.optString("scope") }
                if (query.isNotBlank() && scope != null) add(RecentSearch(query, scope))
            }
        }.take(MAX_ENTRIES)
    }

    private companion object {
        const val MAX_ENTRIES = 10
    }
}

@Composable
internal fun rememberSearchHistory(
    media: MediaType,
    active: Boolean,
    query: String,
    scope: SearchScope,
): SearchHistory {
    val context = LocalContext.current.applicationContext
    val history = remember(context, media) { SearchHistory(context, media) }
    LaunchedEffect(history, active, query, scope) {
        if (active && query.isNotBlank()) {
            delay(CrossSearchViewModel.DEBOUNCE_MS)
            history.record(query, scope)
        }
    }
    return history
}

@Composable
internal fun RecentSearches(entries: List<RecentSearch>, onSelect: (RecentSearch) -> Unit) {
    val focusManager = LocalFocusManager.current
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        item {
            Text(
                text = stringResource(R.string.search_recent),
                style = MaterialTheme.typography.titleSmall,
                color = Glass.TextMuted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        items(entries) { entry ->
            val scopeLabel = when (entry.scope) {
                SearchScope.LIBRARY -> R.string.search_scope_library
                SearchScope.CATALOG -> R.string.search_scope_catalog
            }
            ListItem(
                headlineContent = { Text(entry.query) },
                supportingContent = { Text(stringResource(scopeLabel)) },
                colors = ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    headlineColor = Glass.Text,
                    supportingColor = Glass.TextMuted,
                ),
                modifier = Modifier.clickable {
                    focusManager.clearFocus()
                    onSelect(entry)
                },
            )
        }
    }
}
