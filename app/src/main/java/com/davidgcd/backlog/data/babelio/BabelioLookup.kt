package com.davidgcd.backlog.data.babelio

import com.davidgcd.backlog.util.Isbn
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject

internal object BabelioLookup {
    private val client = OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).build()
    private val numericId = Regex("[0-9]+")

    suspend fun bookUrl(isbn: String): String? {
        val isbn13 = Isbn.toIsbn13(isbn) ?: return null
        val isbn10 = Isbn.toIsbn10(isbn)
        val isbn10Match = if (isbn10 != null) {
            """UNION {
                ?edition wdt:P957 ?isbn.
                FILTER(REPLACE(UCASE(STR(?isbn)), "[^0-9X]", "") = "$isbn10")
            }"""
        } else {
            ""
        }
        val query = """
            SELECT DISTINCT ?babelio WHERE {
                hint:Query hint:optimizer "None".
                {
                    ?edition wdt:P3631 ?babelio.
                } UNION {
                    ?work wdt:P3631 ?babelio.
                    ?edition wdt:P629 ?work.
                }
                {
                    {
                        ?edition wdt:P212 ?isbn.
                        FILTER(REPLACE(STR(?isbn), "[^0-9]", "") = "$isbn13")
                    }
                    $isbn10Match
                }
            } LIMIT 2
        """.trimIndent()
        val endpoint = "https://query.wikidata.org/sparql".toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .build()
        val request = Request.Builder().url(endpoint)
            .header("Accept", "application/sparql-results+json")
            .header("User-Agent", "BacklogAndroid/1.0 (https://github.com/notsogeek87/backlog)")
            .build()
        return withContext(Dispatchers.IO) {
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    response.body?.string()?.let(::readBookUrl)
                }
            } catch (_: IOException) {
                null
            }
        }
    }

    internal fun readBookUrl(body: String): String? = try {
        val bindings = JSONObject(body).getJSONObject("results").getJSONArray("bindings")
        val identifiers = (0 until bindings.length()).map { index ->
            bindings.getJSONObject(index).getJSONObject("babelio").getString("value")
        }.distinct()
        identifiers.singleOrNull()?.takeIf(numericId::matches)?.let { "https://www.babelio.com/livres/wd/$it" }
    } catch (_: JSONException) {
        null
    }
}
