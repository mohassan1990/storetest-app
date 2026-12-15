package com.magmo3t.page

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible

/**
 * تطبيق «صفحة»: نافذة WebView نظيفة على لينك واحد.
 * اللينك والاسم واسم الحزمة بيتحددوا وقت البناء من android/app-config.properties.
 */
class MainActivity : ComponentActivity() {

    private lateinit var root: FrameLayout
    private lateinit var swipe: SwipeRefresh
    private lateinit var webView: WebView
    private lateinit var offline: View

    private var fullscreenView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var lastBackPress = 0L

    private val startUrl: String
        get() {
            val raw = getString(R.string.base_url).trim()
            return when {
                raw.startsWith("http://") || raw.startsWith("https://") -> raw
                raw.isEmpty() -> "about:blank"
                else -> "https://$raw"
            }
        }

    private val startHost: String?
        get() = Uri.parse(startUrl).host?.lowercase()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        root = findViewById(R.id.root)
        swipe = findViewById(R.id.swipe)
        webView = findViewById(R.id.webview)
        offline = findViewById(R.id.offline)

        swipe.scrollableChild = webView
        swipe.setColorSchemeColors(Color.parseColor("#2F7CF6"))
        swipe.setOnRefreshListener { webView.reload() }
        findViewById<Button>(R.id.retry).setOnClickListener { loadStart() }

        setupWebView()

        // targetSdk 35 بيرسم تحت شريط الحالة، فبنسيب مساحة للشرايط بنفسنا.
        ViewCompat.setOnApplyWindowInsetsListener(swipe) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        onBackPressedDispatcher.addCallback(this) { handleBack() }

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
            if (webView.url.isNullOrEmpty()) loadStart()
        } else {
            loadStart()
        }
    }

    // ---------------------------------------------------------------- webview

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.setBackgroundColor(Color.WHITE)
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setGeolocationEnabled(false)
        }
        CookieManager.getInstance().setAcceptCookie(true)

        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        webView.requestFocus()

        webView.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean = handleUrl(request.url)

            override fun onPageFinished(view: WebView, url: String) {
                swipe.isRefreshing = false
                if (url.startsWith("http")) {
                    offline.isVisible = false
                    swipe.isVisible = true
                }
                injectFocusCss()
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    swipe.isRefreshing = false
                    showOffline()
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse
            ) {
                if (request.isForMainFrame && errorResponse.statusCode >= 500) {
                    swipe.isRefreshing = false
                    showOffline()
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (fullscreenView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                fullscreenView = view
                customViewCallback = callback
                root.addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                swipe.isVisible = false
                enterFullscreenUi()
            }

            override fun onHideCustomView() = exitFullscreen()
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            startDownload(url, userAgent, contentDisposition, mimeType)
        }
    }

    private fun loadStart() {
        offline.isVisible = false
        swipe.isVisible = true
        swipe.isRefreshing = true
        webView.loadUrl(startUrl)
    }

    // ---------------------------------------------------------------- links

    /** نفس الموقع يفتح جوه التطبيق، وأي حاجة بره تفتح في المتصفح / التطبيق المناسب. */
    private fun handleUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") {
            val host = uri.host?.lowercase()
            val base = startHost
            if (host == null || base == null) return false
            val sameSite = host == base || host.endsWith(".$base") || base.endsWith(".$host")
            if (sameSite) return false
        }
        openExternal(uri)
        return true
    }

    private fun openExternal(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
    }

    private fun startDownload(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
        try {
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                setTitle(fileName)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalFilesDir(this@MainActivity, Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, R.string.download_started, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.download_failed, Toast.LENGTH_LONG).show()
        }
    }

    // ---------------------------------------------------------------- ui

    private fun showOffline() {
        swipe.isVisible = false
        offline.isVisible = true
        offline.requestFocus()
    }

    /** عشان الريموت يبان عليه هو واقف فين على الشاشة. */
    private fun injectFocusCss() {
        val js = "(function(){try{if(window.__pageAppFocus)return;window.__pageAppFocus=1;" +
            "var s=document.createElement('style');" +
            "s.textContent='a:focus,button:focus,input:focus,select:focus,textarea:focus,[tabindex]:focus" +
            "{outline:3px solid #2F7CF6 !important;outline-offset:2px}';" +
            "(document.head||document.documentElement).appendChild(s);}catch(e){}})();"
        webView.evaluateJavascript(js, null)
    }

    private fun enterFullscreenUi() {
        WindowInsetsControllerCompat(window, root).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun exitFullscreen() {
        fullscreenView?.let { root.removeView(it) }
        fullscreenView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        swipe.isVisible = true
        WindowInsetsControllerCompat(window, root).show(WindowInsetsCompat.Type.systemBars())
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun handleBack() {
        if (fullscreenView != null) {
            exitFullscreen()
            return
        }
        if (webView.canGoBack()) {
            webView.goBack()
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastBackPress < 2000) {
            finish()
            return
        }
        lastBackPress = now
        Toast.makeText(this, R.string.press_back_again, Toast.LENGTH_SHORT).show()
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onDestroy() {
        webView.loadUrl("about:blank")
        webView.destroy()
        super.onDestroy()
    }
}
