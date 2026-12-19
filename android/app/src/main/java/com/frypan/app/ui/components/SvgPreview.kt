package com.frypan.app.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.frypan.app.ui.theme.FryPanColors

/**
 * Normalizes any AI-generated or pasted SVG so it ALWAYS renders crisply
 * on Samsung OneUI & all Android 8–15 WebViews without blank white boxes.
 */
fun normalizeSvgForRender(rawSvg: String): String {
    var cleaned = rawSvg
        .replace(Regex("<\\?xml[\\s\\S]*?\\?>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<!--[\\s\\S]*?-->"), "")
        .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("```[a-zA-Z]*"), "")
        .replace("```", "")
        .trim()

    val start = cleaned.indexOf("<svg", ignoreCase = true)
    val end = cleaned.lastIndexOf("</svg>", ignoreCase = true)
    if (start >= 0 && end > start) {
        cleaned = cleaned.substring(start, end + 6)
    } else {
        return ""
    }

    val openEnd = cleaned.indexOf('>')
    if (openEnd <= 0) return ""
    var openTag = cleaned.substring(0, openEnd + 1)
    val body = cleaned.substring(openEnd + 1)

    if (!openTag.contains("xmlns=", ignoreCase = true)) {
        openTag = openTag.replaceFirst("<svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"", ignoreCase = true)
    }
    if (!openTag.contains("viewBox", ignoreCase = true)) {
        val wMatch = Regex("width\\s*=\\s*[\"'](\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE).find(openTag)
        val hMatch = Regex("height\\s*=\\s*[\"'](\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE).find(openTag)
        val w = wMatch?.groupValues?.get(1) ?: "512"
        val h = hMatch?.groupValues?.get(1) ?: "512"
        openTag = openTag.replaceFirst("<svg", "<svg viewBox=\"0 0 $w $h\"", ignoreCase = true)
    }
    // Strip fixed px width/height so object-fit:contain scales cleanly to ANY box size
    openTag = openTag
        .replace(Regex("\\swidth\\s*=\\s*[\"'][^\"']*[\"']", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\sheight\\s*=\\s*[\"'][^\"']*[\"']", RegexOption.IGNORE_CASE), "")
        .replaceFirst("<svg", "<svg width=\"512\" height=\"512\"", ignoreCase = true)

    return openTag + body
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SvgPreviewBox(svg: String, size: Dp = 72.dp, fallbackLabel: String = "APP") {
    val normalized = remember(svg) { normalizeSvgForRender(svg) }
    val htmlDoc = remember(normalized) {
        if (normalized.isBlank()) {
            ""
        } else {
            val b64 = Base64.encodeToString(normalized.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            """
            <!doctype html>
            <html><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no"/>
            <style>
              html,body{margin:0;padding:0;width:100vw;height:100vh;background:#fff;display:flex;align-items:center;justify-content:center;overflow:hidden}
              img{width:100%;height:100%;object-fit:contain;display:block}
            </style>
            </head><body><img src="data:image/svg+xml;base64,$b64" alt="icon"/></body></html>
            """.trimIndent()
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, FryPanColors.Black),
        color = FryPanColors.White,
        modifier = Modifier.size(size)
    ) {
        if (htmlDoc.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FryPanColors.Black),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = fallbackLabel.take(2).uppercase().ifBlank { "FP" },
                    color = FryPanColors.White,
                    fontWeight = FontWeight.Black,
                    fontSize = (size.value * 0.34f).sp
                )
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        // Software layer prevents blank white SVG tiles on Samsung OneUI WebView!
                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        settings.javaScriptEnabled = false
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        setBackgroundColor(Color.WHITE)
                        tag = htmlDoc
                        loadDataWithBaseURL("https://frypan.icon/", htmlDoc, "text/html", "UTF-8", null)
                    }
                },
                update = { wv ->
                    if (wv.tag != htmlDoc) {
                        wv.tag = htmlDoc
                        wv.loadDataWithBaseURL("https://frypan.icon/", htmlDoc, "text/html", "UTF-8", null)
                    }
                }
            )
        }
    }
}

/**
 * Native hardware bridge exposed to every live-previewed app as `window.FryPanNative`!
 * Lets generated apps like Torch/Flashlight, Vibrator, Camera, Notes, Games actually WORK on device!
 */
private class FryPanNativeBridge(
    private val context: Context,
    private val onConsoleError: (String) -> Unit
) {
    private var torchCameraId: String? = null

    init {
        runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            torchCameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }
    }

    @JavascriptInterface
    fun getPlatform(): String = "frypan-android-live-preview"

    @JavascriptInterface
    fun hasTorch(): Boolean = torchCameraId != null

    @JavascriptInterface
    fun setTorch(on: Boolean): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = torchCameraId ?: cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            torchCameraId = id
            cm.setTorchMode(id, on)
            true
        }.getOrElse { err ->
            onConsoleError("Torch: ${err.message}")
            false
        }
    }

    @JavascriptInterface
    fun vibrate(ms: Long) {
        runCatching {
            val dur = ms.coerceIn(10L, 1000L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    @JavascriptInterface
    fun toast(msg: String) {
        (context as? Activity)?.runOnUiThread {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun copyText(text: String) {
        (context as? Activity)?.runOnUiThread {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("FryPanApp", text))
        }
    }

    @JavascriptInterface
    fun reportError(message: String) {
        onConsoleError(message)
    }
}

private fun injectPreviewRuntimeBootstrap(rawHtml: String): String {
    val trimmed = rawHtml.trim()
    val bootstrap = """
        <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=yes"/>
        <style id="frypan-preview-safe">
          html{min-height:100%;height:100%;}
          body{min-height:100%;margin:0;}
        </style>
        <script>
          (function(){
            window.addEventListener('error', function(e){
              try {
                var m = (e.message || 'Runtime error') + (e.lineno ? ' (L' + e.lineno + ')' : '');
                if (window.FryPanNative) window.FryPanNative.reportError(m);
              } catch(_){}
            });
            window.addEventListener('unhandledrejection', function(e){
              try {
                var r = e.reason ? (e.reason.message || String(e.reason)) : 'Promise rejected';
                if (window.FryPanNative) window.FryPanNative.reportError('Async: ' + r);
              } catch(_){}
            });
            var origErr = console.error;
            console.error = function(){
              try {
                var msg = Array.prototype.slice.call(arguments).join(' ');
                if (window.FryPanNative) window.FryPanNative.reportError(msg.slice(0, 260));
              } catch(_){}
              return origErr.apply(console, arguments);
            };
          })();
        </script>
    """.trimIndent()

    val headMatch = Regex("<head>", RegexOption.IGNORE_CASE).find(trimmed)
    val htmlMatch = Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(trimmed)
    return when {
        headMatch != null ->
            trimmed.substring(0, headMatch.range.last + 1) + "\n" + bootstrap + "\n" + trimmed.substring(headMatch.range.last + 1)
        htmlMatch != null ->
            trimmed.substring(0, htmlMatch.range.last + 1) + "\n<head>\n" + bootstrap + "\n</head>" + trimmed.substring(htmlMatch.range.last + 1)
        else ->
            "<!doctype html><html><head><meta charset=\"utf-8\"/>\n$bootstrap\n</head><body style=\"background:#fff;color:#111;font-family:system-ui,sans-serif;padding:12px;\">\n$trimmed\n</body></html>"
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlLiveWebView(
    html: String,
    modifier: Modifier = Modifier,
    reloadKey: Int = 0
) {
    val runtimeErrors = remember(html, reloadKey) { mutableStateListOf<String>() }
    var showErrorLog by remember { mutableStateOf(false) }
    var isLoading by remember(html, reloadKey) { mutableStateOf(true) }
    val preparedHtml = remember(html) { injectPreviewRuntimeBootstrap(html) }
    val renderTag = remember(preparedHtml, reloadKey) { "${preparedHtml.hashCode()}:$reloadKey" }

    Box(modifier = modifier.background(FryPanColors.White)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowFileAccess = true
                    settings.allowContentAccess = true
                    @Suppress("DEPRECATION")
                    settings.allowFileAccessFromFileURLs = true
                    @Suppress("DEPRECATION")
                    settings.allowUniversalAccessFromFileURLs = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.setGeolocationEnabled(true)
                    setBackgroundColor(Color.WHITE)

                    addJavascriptInterface(
                        FryPanNativeBridge(ctx) { msg ->
                            post {
                                if (runtimeErrors.size < 20 && msg.isNotBlank() && !runtimeErrors.contains(msg)) {
                                    runtimeErrors.add(msg)
                                }
                            }
                        },
                        "FryPanNative"
                    )

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            isLoading = true
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            isLoading = false
                        }
                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                runtimeErrors.add("Load error: ${error?.description}")
                            }
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onPermissionRequest(request: PermissionRequest?) {
                            request ?: return
                            val act = ctx as? Activity
                            val permsNeeded = mutableListOf<String>()
                            request.resources.forEach { res ->
                                when (res) {
                                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                            permsNeeded.add(Manifest.permission.CAMERA)
                                        }
                                    }
                                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                            permsNeeded.add(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                }
                            }
                            if (permsNeeded.isNotEmpty() && act != null) {
                                ActivityCompat.requestPermissions(act, permsNeeded.toTypedArray(), 9021)
                            }
                            post { runCatching { request.grant(request.resources) } }
                        }

                        override fun onGeolocationPermissionsShowPrompt(
                            origin: String?,
                            callback: GeolocationPermissions.Callback?
                        ) {
                            val act = ctx as? Activity
                            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED && act != null) {
                                ActivityCompat.requestPermissions(
                                    act,
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                                    9022
                                )
                            }
                            callback?.invoke(origin, true, false)
                        }

                        override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                            if (ctx is Activity) {
                                AlertDialog.Builder(ctx)
                                    .setMessage(message ?: "")
                                    .setPositiveButton("OK") { _, _ -> result?.confirm() }
                                    .setOnCancelListener { result?.cancel() }
                                    .show()
                                return true
                            }
                            return super.onJsAlert(view, url, message, result)
                        }

                        override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                            if (ctx is Activity) {
                                AlertDialog.Builder(ctx)
                                    .setMessage(message ?: "")
                                    .setPositiveButton("OK") { _, _ -> result?.confirm() }
                                    .setNegativeButton("Cancel") { _, _ -> result?.cancel() }
                                    .setOnCancelListener { result?.cancel() }
                                    .show()
                                return true
                            }
                            return super.onJsConfirm(view, url, message, result)
                        }

                        override fun onJsPrompt(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            defaultValue: String?,
                            result: JsPromptResult?
                        ): Boolean {
                            if (ctx is Activity) {
                                val input = EditText(ctx).apply { setText(defaultValue ?: "") }
                                AlertDialog.Builder(ctx)
                                    .setMessage(message ?: "")
                                    .setView(input)
                                    .setPositiveButton("OK") { _, _ -> result?.confirm(input.text.toString()) }
                                    .setNegativeButton("Cancel") { _, _ -> result?.cancel() }
                                    .setOnCancelListener { result?.cancel() }
                                    .show()
                                return true
                            }
                            return super.onJsPrompt(view, url, message, defaultValue, result)
                        }

                        override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                            if (msg?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                val line = "${msg.message()} (L${msg.lineNumber()})"
                                post {
                                    if (runtimeErrors.size < 20 && !runtimeErrors.contains(line)) {
                                        runtimeErrors.add(line)
                                    }
                                }
                            }
                            return true
                        }
                    }

                    tag = renderTag
                    loadDataWithBaseURL("https://frypan.local/", preparedHtml, "text/html", "UTF-8", null)
                }
            },
            update = { wv ->
                // Guard tag so recompositions (timer ticks / scrolling) NEVER reload or flash the live app!
                if (wv.tag != renderTag) {
                    wv.tag = renderTag
                    wv.loadDataWithBaseURL("https://frypan.local/", preparedHtml, "text/html", "UTF-8", null)
                }
            }
        )

        // Subtle live console/error badge ONLY if runtime errors actually occurred
        if (runtimeErrors.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .fillMaxWidth(0.95f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = FryPanColors.Black,
                    border = BorderStroke(1.dp, FryPanColors.White),
                    modifier = Modifier.clickable { showErrorLog = !showErrorLog }
                ) {
                    Text(
                        text = if (showErrorLog) "Hide Console (${runtimeErrors.size})" else "JS Errors (${runtimeErrors.size}) — Tap",
                        color = FryPanColors.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                if (showErrorLog) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = FryPanColors.White,
                        border = BorderStroke(1.5.dp, FryPanColors.Black),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 140.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(8.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            runtimeErrors.forEach { err ->
                                Text(err, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = FryPanColors.Black)
                            }
                        }
                    }
                }
            }
        } else if (isLoading) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = FryPanColors.White,
                border = BorderStroke(1.dp, FryPanColors.Black),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Text(
                    "Loading...",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = FryPanColors.Black,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}
