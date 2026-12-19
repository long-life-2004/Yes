package com.frypan.app.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.frypan.app.ui.theme.FryPanColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SvgPreviewBox(svg: String, size: Dp = 72.dp) {
    val html = """
        <!doctype html>
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1"/>
        <style>html,body{margin:0;padding:0;width:100%;height:100%;display:flex;align-items:center;justify-content:center;background:#fff;overflow:hidden}svg{width:100%;height:100%}</style>
        </head><body>$svg</body></html>
    """.trimIndent()

    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, FryPanColors.Black),
        color = FryPanColors.White,
        modifier = Modifier.size(size)
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    setBackgroundColor(0xFFFFFFFF.toInt())
                    loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                }
            },
            update = { wv ->
                wv.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlLiveWebView(html: String, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                setBackgroundColor(0xFFFFFFFF.toInt())
                loadDataWithBaseURL("https://frypan.local/", html, "text/html", "UTF-8", null)
            }
        },
        update = { wv ->
            wv.loadDataWithBaseURL("https://frypan.local/", html, "text/html", "UTF-8", null)
        }
    )
}
