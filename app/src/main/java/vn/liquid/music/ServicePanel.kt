package vn.liquid.music

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ServicePanel(service: String, query: String, modifier: Modifier, engine: Engine) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val active = state.isAtLeast(Lifecycle.State.STARTED)
    val target = remember(service, query) { serviceUrl(service, query) }
    LaunchedEffect(engine, service, active) {
        if (active) engine.pauseForWeb()
    }
    key(service, target) {
        var browser by remember { mutableStateOf<WebView?>(null) }
        var back by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(false) }
        var problem by remember { mutableStateOf<String?>(null) }
        var resumeUrl by remember { mutableStateOf(target) }
        fun allowed(url: String) = url.startsWith("https://") && isServiceUrl(service, url)
        fun previous() {
            browser?.let { if (it.canGoBack()) it.goBack() }
        }
        BackHandler(active && back) { previous() }
        Column(modifier) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { previous() }, enabled = back) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Trang trước")
                }
                Text(problem ?: if (loading) "Đang tải…" else service,
                    Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodySmall)
                IconButton(onClick = {
                    if (allowed(resumeUrl)) browser?.loadUrl(resumeUrl)
                }) {
                    Icon(Icons.Rounded.Refresh, "Thử lại")
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Spacer(Modifier.height(4.dp))
            // onPause alone cannot guarantee that HTML media stops. Release the document on stop.
            if (active) AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { context ->
                    WebView(context).apply {
                        browser = this
                        setBackgroundColor(0xff12131b.toInt())
                        settings.apply {
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            javaScriptCanOpenWindowsAutomatically = false
                            mediaPlaybackRequiresUserGesture = true
                            setSupportMultipleWindows(true)
                        }
                        setDownloadListener { _, _, _, _, _ -> problem = "Không hỗ trợ tải tệp" }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (!request.isForMainFrame) return request.url.scheme != "https"
                                if (allowed(request.url.toString())) return false
                                problem = "Đã chặn liên kết ngoài"
                                return true
                            }
                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                if (browser !== view) return
                                if (!allowed(url)) {
                                    view.stopLoading()
                                    problem = "Đã chặn liên kết ngoài"
                                    loading = false
                                    return
                                }
                                resumeUrl = url
                                problem = null
                                loading = true
                            }
                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                if (browser !== view) return
                                back = view.canGoBack()
                                if (url != null && allowed(url)) resumeUrl = url
                            }
                            override fun onPageFinished(view: WebView, url: String) {
                                if (browser !== view) return
                                back = view.canGoBack()
                                loading = false
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (browser === view && request.isForMainFrame) {
                                    problem = "Không tải được trang. Hãy thử lại."
                                    loading = false
                                }
                            }
                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                if (browser === view && request.isForMainFrame) {
                                    problem = "Lỗi dịch vụ • ${response.statusCode}"
                                    loading = false
                                }
                            }
                        }
                        if (allowed(resumeUrl)) loadUrl(resumeUrl)
                        else problem = "Địa chỉ không hợp lệ"
                    }
                },
                onReset = null,
                onRelease = { view ->
                    if (browser === view) {
                        browser = null
                        back = false
                        loading = false
                    }
                    view.webViewClient = WebViewClient()
                    view.setDownloadListener(null)
                    view.stopLoading()
                    view.onPause()
                    view.destroy()
                },
                update = {}
            )
        }
    }
}
