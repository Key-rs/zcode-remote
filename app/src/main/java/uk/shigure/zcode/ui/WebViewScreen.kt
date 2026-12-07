package uk.shigure.zcode.ui

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import uk.shigure.zcode.OAuthActivity
import uk.shigure.zcode.RemoteUrl

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewScreen(
    url: String,
    onExit: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ZCode Remote") },
                navigationIcon = {
                    TextButton(onClick = onExit) {
                        Text("返回")
                    }
                },
            )
        },
    ) { innerPadding ->
        WebViewContent(
            url = url,
            onExit = onExit,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}

@Composable
private fun WebViewContent(
    url: String,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var fileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val callback = fileChooserCallback
        fileChooserCallback = null
        if (callback == null) {
            return@rememberLauncherForActivityResult
        }
        if (result.resultCode != Activity.RESULT_OK) {
            callback.onReceiveValue(null)
            return@rememberLauncherForActivityResult
        }
        val data = result.data
        val clipData = data?.clipData
        val uris: Array<Uri> = when {
            clipData != null -> Array(clipData.itemCount) { index -> clipData.getItemAt(index).uri }
            data?.data != null -> arrayOf(data.data!!)
            else -> emptyArray()
        }
        callback.onReceiveValue(uris.ifEmpty { null })
    }

    val oauthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        result.data?.data?.let { data ->
            RemoteUrl.resolve(data.toString())?.let { resolved ->
                webView?.loadUrl(resolved)
            }
        }
    }
    BackHandler {
        val current = webView
        if (current?.canGoBack() == true) {
            current.goBack()
        } else {
            onExit()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.setSupportZoom(false)
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = true
                    settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36 ZCodeAndroid/1.2"

                    val cookies = CookieManager.getInstance()
                    cookies.setAcceptCookie(true)
                    cookies.setAcceptThirdPartyCookies(this, true)

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            loading = true
                            errorMessage = null
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            view?.evaluateJavascript(
                                "(function(){var h=document.documentElement,b=document.body;h.style.height='100%';h.style.minHeight='100vh';b.style.height='100%';b.style.minHeight='100vh';b.style.overflow='visible';['root','__next','app'].forEach(function(id){var r=document.getElementById(id);if(r){r.style.height='100%';r.style.minHeight='100vh';r.style.overflow='visible';}});})()",
                                null,
                            )
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                loading = false
                                errorMessage = error?.description?.toString() ?: "页面加载失败"
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                loading = false
                                errorMessage = "HTTP ${errorResponse?.statusCode ?: "错误"}"
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val target: Uri = request?.url ?: return false
                            val scheme = target.scheme?.lowercase()
                            if (scheme == "zcode" && target.host == "remote") {
                                RemoteUrl.resolve(target.toString())?.let { resolved ->
                                    view?.loadUrl(resolved)
                                }
                                return true
                            }
                            if (scheme == "http" || scheme == "https") {
                                val host = target.host ?: return false
                                if (host == "zcode.z.ai" || host.endsWith(".zcode.z.ai")) {
                                    return false
                                }
                                if (host == "chat.z.ai" || host.endsWith(".z.ai")) {
                                    val inApp = if (
                                        target.path?.contains("/oauth/authorize") == true
                                    ) {
                                        withAppRedirect(target)
                                    } else {
                                        target
                                    }
                                    oauthLauncher.launch(
                                        Intent(context, OAuthActivity::class.java).putExtra(OAuthActivity.EXTRA_AUTH_URL, inApp.toString()),
                                    )
                                    return true
                                }
                                openExternal(context, target)
                                return true
                            }
                            openExternal(context, target)
                            return true
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onShowFileChooser(
                            webView: WebView?,
                            filePathCallback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?,
                        ): Boolean {
                            fileChooserCallback?.onReceiveValue(null)
                            fileChooserCallback = filePathCallback
                            if (filePathCallback == null) {
                                return false
                            }
                            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                                if (fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                                }
                            }
                            return try {
                                fileChooserLauncher.launch(Intent.createChooser(intent, "选择文件"))
                                true
                            } catch (error: Exception) {
                                fileChooserCallback = null
                                false
                            }
                        }
                    }

                    setDownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, _ ->
                        if (downloadUrl.startsWith("blob:") || downloadUrl.startsWith("data:")) {
                            Toast.makeText(context, "暂不支持此类型下载", Toast.LENGTH_SHORT).show()
                            return@setDownloadListener
                        }
                        runCatching {
                            val request = DownloadManager.Request(Uri.parse(downloadUrl))
                            val fileName = URLUtil.guessFileName(downloadUrl, contentDisposition, mimeType)
                            request.setTitle(fileName)
                            request.setMimeType(mimeType)
                            request.addRequestHeader("User-Agent", userAgent)
                            CookieManager.getInstance().getCookie(downloadUrl)?.let { cookie ->
                                request.addRequestHeader("Cookie", cookie)
                            }
                            request.setNotificationVisibility(
                                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                            )
                            request.setDestinationInExternalPublicDir(
                                Environment.DIRECTORY_DOWNLOADS,
                                fileName,
                            )
                            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                            manager.enqueue(request)
                            Toast.makeText(context, "开始下载：$fileName", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, "下载失败：${it.message}", Toast.LENGTH_SHORT).show()
                        }
                    }

                    loadUrl(url)
                }.also { webView = it }
            },
            onRelease = { it.destroy() },
            update = { }
        )

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            )
        }

        errorMessage?.let { message ->
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(modifier = Modifier.height(80.dp))
                    Text(
                        text = "页面加载失败",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = {
                        errorMessage = null
                        webView?.reload()
                    }) {
                        Text("重试")
                    }
                }
            }
        }
    }
}

private fun openExternal(context: Context, uri: Uri) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun withAppRedirect(uri: Uri): Uri {
    val builder = uri.buildUpon().clearQuery()
    uri.queryParameterNames.forEach { name ->
        if (name == "redirect_uri") return@forEach
        uri.getQueryParameters(name).filterNotNull().forEach { value ->
            builder.appendQueryParameter(name, value)
        }
    }
    builder.appendQueryParameter("redirect_uri", "zcode://remote")
    return builder.build()
}
