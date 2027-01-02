package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.media.ComedySfxSynthesizer
import com.example.media.ComedySfxType
import com.example.media.StoryboardNarratorController
import com.example.model.AiLanguage
import com.example.model.Scene3DJsonCodec
import com.example.model.Scene3DSpec
import com.example.ui.theme.ObsidianBg
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

class ThreeSceneController {
    internal var webView: WebView? = null
    internal var mainHandler = Handler(Looper.getMainLooper())
    internal val exportLock = Any()
    internal var exportStream: FileOutputStream? = null
    internal var exportFile: File? = null
    @Volatile
    private var isPageLoaded = false
    @Volatile
    private var pendingSceneJson: String? = null

    fun markPageLoaded(initialSceneJson: String, muted: Boolean, playing: Boolean) {
        isPageLoaded = true
        val sceneToLoad = pendingSceneJson ?: initialSceneJson
        pendingSceneJson = null
        mainHandler.post {
            val quoted = JSONObject.quote(sceneToLoad)
            webView?.evaluateJavascript(
                "window.loadSceneSpec && window.loadSceneSpec($quoted);" +
                    "window.setMuted && window.setMuted($muted);" +
                    "window.setPlaying && window.setPlaying($playing);",
                null,
            )
        }
    }

    fun markDestroyed() {
        isPageLoaded = false
        webView = null
    }

    fun loadScene(sceneJson: String) {
        if (!isPageLoaded || webView == null) {
            pendingSceneJson = sceneJson
            return
        }
        pendingSceneJson = null
        mainHandler.post {
            val quoted = JSONObject.quote(sceneJson)
            val wv = webView
            if (wv == null) {
                pendingSceneJson = sceneJson
            } else {
                wv.evaluateJavascript("window.loadSceneSpec && window.loadSceneSpec($quoted);", null)
            }
        }
    }

    fun setPlaying(playing: Boolean) {
        mainHandler.post {
            webView?.evaluateJavascript("window.setPlaying && window.setPlaying($playing);", null)
        }
    }

    fun restart() {
        mainHandler.post {
            webView?.evaluateJavascript("window.restartScene && window.restartScene();", null)
        }
    }

    fun setMuted(muted: Boolean) {
        mainHandler.post {
            webView?.evaluateJavascript("window.setMuted && window.setMuted($muted);", null)
        }
    }

    fun seekTo(timeMs: Long) {
        mainHandler.post {
            webView?.evaluateJavascript("window.seekToTime && window.seekToTime($timeMs);", null)
        }
    }

    fun setCameraMode(modeId: String) {
        mainHandler.post {
            val quoted = JSONObject.quote(modeId)
            webView?.evaluateJavascript("window.setCameraMode && window.setCameraMode($quoted);", null)
        }
    }

    fun setSoundMood(moodId: String) {
        mainHandler.post {
            val quoted = JSONObject.quote(moodId)
            webView?.evaluateJavascript("window.setSoundMood && window.setSoundMood($quoted);", null)
        }
    }

    fun writeExportChunk(bytes: ByteArray) {
        synchronized(exportLock) {
            runCatching { exportStream?.write(bytes) }
        }
    }

    fun closeExportStream(deleteFile: Boolean): File? {
        synchronized(exportLock) {
            runCatching { exportStream?.flush() }
            runCatching { exportStream?.close() }
            exportStream = null
            val file = exportFile
            exportFile = null
            if (deleteFile) {
                runCatching { file?.delete() }
            }
            return file
        }
    }

    fun startMediaRecorderExport(
        targetFile: File,
        bitrateBps: Int = 8_000_000,
        onStarted: (Boolean) -> Unit = {},
    ) {
        mainHandler.post {
            closeExportStream(deleteFile = false)
            val stream = runCatching { FileOutputStream(targetFile) }.getOrNull()
            synchronized(exportLock) {
                exportFile = targetFile
                exportStream = stream
            }
            val wv = webView
            if (wv == null || stream == null) {
                closeExportStream(deleteFile = true)
                onStarted(false)
                return@post
            }
            wv.evaluateJavascript(
                "window.startMediaRecorderExport ? window.startMediaRecorderExport($bitrateBps) : false;"
            ) { result ->
                val ok = result == "true"
                if (!ok) {
                    closeExportStream(deleteFile = true)
                }
                onStarted(ok)
            }
        }
    }

    fun cancelMediaRecorderExport() {
        mainHandler.post {
            webView?.evaluateJavascript("window.cancelMediaRecorderExport && window.cancelMediaRecorderExport();", null)
            closeExportStream(deleteFile = true)
        }
    }

    suspend fun captureFrameBitmap(timeMs: Long): Bitmap? = withTimeoutOrNull(4_000L) {
        suspendCancellableCoroutine { cont ->
            mainHandler.post {
                val wv = webView
                if (wv == null || !isPageLoaded) {
                    if (cont.isActive) cont.resume(null)
                    return@post
                }
                runCatching {
                    wv.evaluateJavascript("window.renderFrameAtTime ? window.renderFrameAtTime($timeMs) : '';") { raw ->
                        if (!cont.isActive) return@evaluateJavascript
                        val decoded = runCatching {
                            val unquoted = if (raw != null && raw.startsWith("\"") && raw.endsWith("\"")) {
                                JSONObject("{\"u\":$raw}").optString("u")
                            } else {
                                raw.orEmpty()
                            }
                            val comma = unquoted.indexOf(',')
                            val b64 = if (comma >= 0) unquoted.substring(comma + 1) else ""
                            if (b64.isBlank()) null else {
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }
                        }.getOrNull()
                        cont.resume(decoded)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    fun endDeterministicExport() {
        mainHandler.post {
            webView?.evaluateJavascript("window.endDeterministicExport && window.endDeterministicExport();", null)
        }
    }
}

private class ThreeJsAndroidBridge(
    private val controller: ThreeSceneController,
    private val mainHandler: Handler,
    private val onReady: () -> Unit,
    private val onError: (String) -> Unit,
    private val onSubtitleCue: (text: String, sfx: String) -> Unit,
    private val onExportProgress: (Float) -> Unit,
    private val onExportFinished: (File, String) -> Unit,
    private val onExportFailed: (String) -> Unit,
    private val onTimeUpdate: (Long) -> Unit,
) {
    @JavascriptInterface
    fun onSceneReady(title: String?) {
        mainHandler.post { onReady() }
    }

    @JavascriptInterface
    fun onSceneError(message: String?) {
        mainHandler.post { onError(message ?: "Gagal merender adegan 3D.") }
    }

    @JavascriptInterface
    fun onSubtitleCue(payloadJson: String?) {
        if (payloadJson.isNullOrBlank()) return
        runCatching {
            val obj = JSONObject(payloadJson)
            val text = obj.optString("text", "")
            val sfx = obj.optString("sfx", "pop")
            mainHandler.post { onSubtitleCue(text, sfx) }
        }
    }

    @JavascriptInterface
    fun onExportChunk(base64Chunk: String?) {
        if (base64Chunk.isNullOrBlank()) return
        runCatching {
            val bytes = Base64.decode(base64Chunk, Base64.DEFAULT)
            controller.writeExportChunk(bytes)
        }
    }

    @JavascriptInterface
    fun onExportProgress(progressStr: String?) {
        val p = progressStr?.toFloatOrNull()?.coerceIn(0f, 1f) ?: return
        mainHandler.post { onExportProgress(p) }
    }

    @JavascriptInterface
    fun onExportDone(mimeType: String?) {
        mainHandler.post {
            val finishedFile = controller.closeExportStream(deleteFile = false)
            if (finishedFile != null && finishedFile.exists() && finishedFile.length() > 1_024L) {
                onExportFinished(finishedFile, mimeType?.ifBlank { "video/webm" } ?: "video/webm")
            } else {
                runCatching { finishedFile?.delete() }
                onExportFailed("Rekaman MediaRecorder kosong. Coba gunakan Export MP4 Universal.")
            }
        }
    }

    @JavascriptInterface
    fun onExportError(message: String?) {
        mainHandler.post {
            controller.closeExportStream(deleteFile = true)
            onExportFailed(message ?: "Gagal merekam video 3D.")
        }
    }

    @JavascriptInterface
    fun onTimeUpdate(msStr: String?) {
        val ms = msStr?.toLongOrNull()?.coerceAtLeast(0L) ?: return
        mainHandler.post { onTimeUpdate(ms) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ThreeScenePreview(
    spec: Scene3DSpec,
    language: AiLanguage,
    isPlaying: Boolean,
    isMuted: Boolean,
    controller: ThreeSceneController,
    onSceneReady: () -> Unit = {},
    onSceneError: (String) -> Unit = {},
    onExportProgress: (Float) -> Unit = {},
    onExportFinished: (File, String) -> Unit = { _, _ -> },
    onExportFailed: (String) -> Unit = {},
    onTimeUpdate: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val narrator = remember(context) { StoryboardNarratorController(context) }
    val sceneJson = remember(spec) { Scene3DJsonCodec.toJsonString(spec) }
    val aspect = spec.aspectRatio.ratio.coerceIn(0.56f, 1.85f)

    val latestSceneJson by rememberUpdatedState(sceneJson)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestMuted by rememberUpdatedState(isMuted)
    val latestLanguage by rememberUpdatedState(language)
    val latestSceneReady by rememberUpdatedState(onSceneReady)
    val latestSceneError by rememberUpdatedState(onSceneError)
    val latestExportProgress by rememberUpdatedState(onExportProgress)
    val latestExportFinished by rememberUpdatedState(onExportFinished)
    val latestExportFailed by rememberUpdatedState(onExportFailed)
    val latestTimeUpdate by rememberUpdatedState(onTimeUpdate)

    DisposableEffect(controller) {
        onDispose {
            narrator.release()
            controller.cancelMediaRecorderExport()
            controller.webView?.destroy()
            controller.markDestroyed()
        }
    }

    LaunchedEffect(isPlaying, isMuted) {
        controller.setPlaying(isPlaying)
        controller.setMuted(isMuted)
        if (!isPlaying || isMuted) {
            narrator.stop()
        }
    }

    LaunchedEffect(sceneJson) {
        controller.loadScene(sceneJson)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianBg),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    setBackgroundColor(android.graphics.Color.parseColor("#090C18"))
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowFileAccess = true
                    settings.allowContentAccess = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    webChromeClient = WebChromeClient()

                    val bridge = ThreeJsAndroidBridge(
                        controller = controller,
                        mainHandler = mainHandler,
                        onReady = { latestSceneReady() },
                        onError = { latestSceneError(it) },
                        onSubtitleCue = { text, sfxRaw ->
                            if (!latestMuted) {
                                val sfxType = when (sfxRaw.lowercase()) {
                                    "boing" -> ComedySfxType.BOING
                                    "drumroll" -> ComedySfxType.DRUMROLL
                                    "rimshot" -> ComedySfxType.RIMSHOT
                                    "whoosh" -> ComedySfxType.WHOOSH
                                    "laugh" -> ComedySfxType.LAUGH
                                    else -> ComedySfxType.POP
                                }
                                ComedySfxSynthesizer.playSfxAsync(sfxType, volume = 0.6f)
                                narrator.speak(text, latestLanguage, rate = 1.05f)
                            }
                        },
                        onExportProgress = { latestExportProgress(it) },
                        onExportFinished = { file, mime -> latestExportFinished(file, mime) },
                        onExportFailed = { latestExportFailed(it) },
                        onTimeUpdate = { latestTimeUpdate(it) },
                    )
                    addJavascriptInterface(bridge, "AndroidBridge")

                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            controller.markPageLoaded(
                                initialSceneJson = latestSceneJson,
                                muted = latestMuted,
                                playing = latestIsPlaying,
                            )
                        }
                    }

                    controller.webView = this
                    loadUrl("file:///android_asset/three_scene_renderer.html")
                }
            },
            update = { webView ->
                controller.webView = webView
            },
        )
    }
}
