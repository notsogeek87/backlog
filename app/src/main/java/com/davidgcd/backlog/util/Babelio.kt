package com.davidgcd.backlog.util

import java.net.URLEncoder

fun babelioSearchUrl(query: String): String =
    "https://www.babelio.com/resrecherche.php?Recherche=" +
        URLEncoder.encode(query.trim(), "UTF-8")
