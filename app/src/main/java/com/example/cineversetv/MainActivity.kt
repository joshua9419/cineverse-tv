package com.example.cineversetv

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var fullscreenContainer: FrameLayout
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val targetUrl = "https://cineverselk.space/"
    private val allowedRootHost = "cineverselk.space"

    // Basic list; tune as needed so video CDN hosts are not accidentally blocked.
    private val blockedHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "adservice.google.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "revcontent.com",
        "mgid.com",
        "exoclick.com",
        "juicyads.com",
        "hilltopads.net",
        "trafficjunky.com"
    )

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.web_view)
        fullscreenContainer = findViewById(R.id.fullscreen_container)

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        webView.requestFocus()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT

            // Block pop-up windows / new tabs
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return true
                if (isBlockedUri(uri)) {
                    return true
                }
                // Keep allowed navigation inside the WebView
                return false
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val uri = request?.url ?: return null
                // Only block obvious ad/pop-under subresources, not main page CSS/JS/video
                if (!request.isForMainFrame && isBlockedSubresourceHost(uri)) {
                    return WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                return super.shouldInterceptRequest(view, request)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                // Swallow pop-ups instead of opening a secondary WebView or external browser
                return false
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                webView.visibility = View.GONE
                fullscreenContainer.visibility = View.VISIBLE
                fullscreenContainer.addView(
                    view,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                fullscreenContainer.requestFocus()
            }

            override fun onHideCustomView() {
                fullscreenContainer.removeAllViews()
                fullscreenContainer.visibility = View.GONE
                webView.visibility = View.VISIBLE
                webView.requestFocus()
                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customView != null -> webView.webChromeClient?.onHideCustomView()
                    webView.canGoBack() -> webView.goBack()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })

        webView.loadUrl(targetUrl)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (customView == null && event.action == KeyEvent.ACTION_DOWN) {
            if (!webView.hasFocus()) {
                webView.requestFocus()
            }

            val stepY = (webView.height * 0.35f).toInt().coerceAtLeast(120)
            val stepX = (webView.width * 0.25f).toInt().coerceAtLeast(120)

            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    // Focus outline helper + smooth scroll fallback for non-focusable grids
                    webView.evaluateJavascript(
                        """
                        (function() {
                          const active = document.activeElement;
                          if (!active || active === document.body) {
                            const first = document.querySelector('a, button, [tabindex], video');
                            if (first) { first.focus({preventScroll: true}); }
                          }
                        })();
                        """.trimIndent(),
                        null
                    )
                    if (!webView.pageDown(false)) {
                        webView.scrollBy(0, stepY)
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (webView.scrollY > 0) {
                        webView.smoothScrollBySafe(0, -stepY)
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (webView.computeHorizontalScrollRange() > webView.width) {
                        webView.scrollBy(stepX, 0)
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (webView.scrollX > 0) {
                        webView.scrollBy(-stepX, 0)
                        return true
                    }
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_MEDIA_PLAY,
                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    webView.evaluateJavascript(
                        """
                        (function() {
                          const v = document.querySelector('video');
                          if (!v) return;
                          if (v.paused) v.play().catch(()=>{}); else v.pause();
                        })();
                        """.trimIndent(),
                        null
                    )
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun WebView.smoothScrollBySafe(dx: Int, dy: Int) {
        val targetY = (scrollY + dy).coerceAtLeast(0)
        scrollTo(scrollX + dx, targetY)
    }

    private fun isBlockedUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return true
        if (scheme != "https" && scheme != "http") return true

        val host = uri.host?.lowercase() ?: return true
        if (host == allowedRootHost || host.endsWith(".$allowedRootHost")) {
            return false
        }
        if (matchesBlockedHost(host)) return true

        val full = uri.toString().lowercase()
        return listOf("popunder", "onclick=", "redirect_ad", "syndication").any { full.contains(it) }
    }

    private fun isBlockedSubresourceHost(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        return matchesBlockedHost(host)
    }

    private fun matchesBlockedHost(host: String): Boolean {
        return blockedHosts.any { blocked -> host == blocked || host.endsWith(".$blocked") }
    }
}
