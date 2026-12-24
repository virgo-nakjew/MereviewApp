package net.prototux.aare.ui.car

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import net.prototux.aare.car.CarData
import net.prototux.aare.host.VehicleStatus
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun CarDataScreen(modifier: Modifier = Modifier) {
    val data by CarData.state.collectAsState()
    val latestData by rememberUpdatedState(data)
    val webViewRef = remember { arrayOfNulls<WebView>(1) }

    fun sendVehicleData(webView: WebView, state: CarData.State) {
        val payload = VehicleStatus.json(state) ?: JSONObject()
        payload.put("connected", state.connected)
        webView.evaluateJavascript(
            "window.mereviewSetVehicleData && window.mereviewSetVehicleData($payload)",
            null,
        )
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                webViewRef[0] = this
                setBackgroundColor(android.graphics.Color.rgb(8, 13, 24))
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                webChromeClient = android.webkit.WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        sendVehicleData(view, latestData)
                    }
                }
                loadUrl("file:///android_asset/index02.html")
            }
        },
        update = { webView ->
            sendVehicleData(webView, data)
        },
    )

    DisposableEffect(Unit) {
        onDispose {
            webViewRef[0]?.apply {
                stopLoading()
                loadUrl("about:blank")
                webViewClient = WebViewClient()
                webChromeClient = null
                destroy()
            }
            webViewRef[0] = null
        }
    }
}
