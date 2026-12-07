package uk.shigure.zcode

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView

class OAuthActivity : Activity() {
    private var webView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            fitsSystemWindows = true
        }
        val title = TextView(this).apply {
            text = "ZCode 登录"
            textSize = 18f
            setTextColor(Color.parseColor("#161616"))
            setPadding(48, 32, 48, 32)
            setOnClickListener { finish() }
        }
        val web = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true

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
                        finishWith(target)
                        return true
                    }
                    if (
                        target.scheme == "https" &&
                        target.host == "zcode.z.ai" &&
                        target.path?.startsWith("/remote") == true
                    ) {
                        finishWith(target)
                        return true
                    }
                    return false
                }
            }
        }
        webView = web
        root.addView(title)
        root.addView(web)
        setContentView(root)

        val url = intent?.getStringExtra(EXTRA_AUTH_URL)
        if (url.isNullOrBlank()) {
            finish()
            return
        }
        web.loadUrl(url)
    }

    private fun finishWith(uri: Uri) {
        setResult(RESULT_OK, Intent().setData(uri))
        finish()
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_AUTH_URL = "auth_url"
    }
}
