package com.davidgcd.backlog.util

import android.net.Uri

fun babelioSearchUrl(query: String): String =
    Uri.parse("https://www.babelio.com/recherche.php").buildUpon()
        .appendQueryParameter("Recherche", query.trim())
        .appendQueryParameter("item_recherche", "livres")
        .build()
        .toString()
