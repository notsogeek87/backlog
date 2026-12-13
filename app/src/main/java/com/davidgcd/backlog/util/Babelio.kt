package com.davidgcd.backlog.util

import java.net.URLEncoder

internal const val BABELIO_SEARCH = "https://www.babelio.com/recherche.php"

internal fun babelioSearchBody(query: String): ByteArray =
    ("Recherche=" + URLEncoder.encode(query.trim(), "UTF-8") + "&recherche=")
        .toByteArray(Charsets.US_ASCII)
