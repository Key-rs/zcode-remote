package uk.shigure.zcode

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class BrowserActivity : Activity() {
    private var webView: WebView? = null
    private var popupWebView: WebView? = null
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            fitsSystemWindows = true
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(32, 24, 32, 24)
            setBackgroundColor(Color.WHITE)
        }
        val back = TextView(this).apply {
            text = "← 返回"
            textSize = 18f
            setTextColor(Color.parseColor("#161616"))
            setOnClickListener { goBackOrFinish() }
        }
        val title = TextView(this).apply {
            text = "ZCode"
            textSize = 18f
            setTextColor(Color.parseColor("#161616"))
            setPadding(32, 0, 0, 0)
        }
        bar.addView(back)
        bar.addView(title)

        val web = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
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
            settings.setSupportMultipleWindows(true)
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.userAgentString =
                "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

            val cookies = CookieManager.getInstance()
            cookies.setAcceptCookie(true)
            cookies.setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val target = request?.url ?: return false
                    if (target.scheme == "zcode" && target.host == "remote") {
                        RemoteUrl.resolve(target.toString())?.let { resolved ->
                            view?.loadUrl(resolved)
                        }
                        return true
                    }
                    if (target.scheme == "http" || target.scheme == "https") {
                        return false
                    }
                    return true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url?.contains("zcode.z.ai") == true) {
                        view?.evaluateJavascript(
                            "(function(){var h=document.documentElement,b=document.body;h.style.height='100%';h.style.minHeight='100vh';b.style.height='100%';b.style.minHeight='100vh';b.style.overflow='visible';['root','__next','app'].forEach(function(id){var r=document.getElementById(id);if(r){r.style.height='100%';r.style.minHeight='100vh';r.style.overflow='visible';}});})()",
                            null,
                        )
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?,
                ): Boolean {
                    val popup = WebView(this@BrowserActivity)
                    popup.settings.javaScriptEnabled = true
                    popup.settings.domStorageEnabled = true
                    popup.settings.userAgentString = settings.userAgentString
                    val popupCookies = CookieManager.getInstance()
                    popupCookies.setAcceptCookie(true)
                    popupCookies.setAcceptThirdPartyCookies(popup, true)
                    popup.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            popupView: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val target = request?.url ?: return false
                            if (target.scheme == "http" || target.scheme == "https") {
                                webView?.loadUrl(target.toString())
                                popup.destroy()
                                popupWebView = null
                                return true
                            }
                            return false
                        }
                    }
                    popupWebView = popup
                    val transport = resultMsg?.obj as? WebView.WebViewTransport
                        ?: return false
                    transport.webView = popup
                    resultMsg.sendToTarget()
                    return true
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    fileChooserCallback?.onReceiveValue(null)
                    fileChooserCallback = filePathCallback
                    if (filePathCallback == null) return false
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        if (fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        }
                    }
                    return try {
                        startActivityForResult(Intent.createChooser(intent, "选择文件"), REQUEST_FILE)
                        true
                    } catch (error: Exception) {
                        fileChooserCallback = null
                        false
                    }
                }
            }

            setDownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, _ ->
                if (downloadUrl.startsWith("blob:") || downloadUrl.startsWith("data:")) {
                    Toast.makeText(this@BrowserActivity, "暂不支持此类型下载", Toast.LENGTH_SHORT).show()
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
                    val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    manager.enqueue(request)
                    Toast.makeText(this@BrowserActivity, "开始下载：$fileName", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(this@BrowserActivity, "下载失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
        webView = web
        root.addView(bar)
        root.addView(web)
        setContentView(root)

        val url = RemoteUrl.resolve(intent?.getStringExtra(EXTRA_URL)) ?: RemoteUrl.DEFAULT
        web.loadUrl(url)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_FILE) return
        val callback = fileChooserCallback
        fileChooserCallback = null
        if (callback == null) return
        if (resultCode != RESULT_OK) {
            callback.onReceiveValue(null)
            return
        }
        val clipData = data?.clipData
        val uris: Array<Uri> = when {
            clipData != null -> Array(clipData.itemCount) { index -> clipData.getItemAt(index).uri }
            data?.data != null -> arrayOf(data.data!!)
            else -> emptyArray()
        }
        callback.onReceiveValue(uris.ifEmpty { null })
    }

    private fun goBackOrFinish() {
        val web = webView
        if (web?.canGoBack() == true) {
            web.goBack()
        } else {
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        goBackOrFinish()
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        popupWebView?.destroy()
        popupWebView = null
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        private const val REQUEST_FILE = 1001
    }
}
