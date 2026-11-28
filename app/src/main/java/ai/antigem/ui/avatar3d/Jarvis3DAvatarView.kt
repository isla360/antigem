package ai.antigem.ui.avatar3d

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import ai.antigem.data.avatar3d.JarvisCompanionBrain.AvatarPose
import org.json.JSONObject

/**
 * Hardware-accelerated transparent WebView rendering the offline Three.js 3D companion avatar.
 * Non-interactive on purpose (`isClickable = false`, touches pass through to Compose/WindowManager drag handlers).
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun Jarvis3DAvatarView(
    pose: AvatarPose,
    voiceLevel: Float,
    micLevel: Float,
    theme: String,
    compact: Boolean,
    paused: Boolean,
    statusText: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pageReady by remember { mutableStateOf(false) }
    var lastPushMs by remember { mutableLongStateOf(0L) }
    var lastStaticSig by remember { mutableStateOf("") }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    val webView = remember(context) {
        WebView(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
            setOnTouchListener { _, _ -> false }

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                allowFileAccess = false
                allowContentAccess = false
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    return assetLoader.shouldInterceptRequest(uri)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    pageReady = true
                }
            }

            loadUrl("https://appassets.androidplatform.net/assets/jarvis3d/index.html")
        }
    }

    LaunchedEffect(paused) {
        if (paused) webView.onPause() else webView.onResume()
    }

    LaunchedEffect(pageReady, pose, voiceLevel, micLevel, theme, compact, paused, statusText) {
        if (!pageReady) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val staticSig = "${pose.name}|$theme|$compact|$paused|$statusText"
        val isAudioActive = pose == AvatarPose.SPEAKING || pose == AvatarPose.LISTENING
        if (staticSig == lastStaticSig && isAudioActive && now - lastPushMs < 40L) {
            return@LaunchedEffect
        }
        lastStaticSig = staticSig
        lastPushMs = now

        val payload = JSONObject().apply {
            put("pose", pose.name)
            put("level", voiceLevel.toDouble())
            put("micLevel", micLevel.toDouble())
            put("theme", theme)
            put("compact", compact)
            put("paused", paused)
            put("status", statusText.take(48))
        }.toString()

        webView.evaluateJavascript("window.jarvis3d && window.jarvis3d.update($payload);", null)
    }

    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.stopLoading()
                webView.onPause()
                webView.destroy()
            }
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier
    )
}
