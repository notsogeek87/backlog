package com.davidgcd.backlog.ui.components

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.davidgcd.backlog.R
import com.davidgcd.backlog.util.BABELIO_SEARCH
import com.davidgcd.backlog.util.babelioSearchBody

// Babelio expects a form POST. Allow its scripts for the site's security check.
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun BabelioSearchDialog(query: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column {
                TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    if (!request.isForMainFrame) return false
                                    val url = request.url
                                    return url.scheme != "https" ||
                                        (url.host != "www.babelio.com" && url.host != "babelio.com")
                                }
                            }
                            postUrl(BABELIO_SEARCH, babelioSearchBody(query))
                        }
                    },
                    onReset = null,
                    onRelease = { it.destroy() },
                )
            }
        }
    }
}
