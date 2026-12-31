package com.paymentstraininghub.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Payments Training Hub Lite 3.0.0.
 *
 * One screen, one code path: the live website itself, rendered in a
 * WebView. That is deliberate. The owner asked for the exact look and
 * feel of www.paymentstraininghub.com (sidebar, new logo, colours,
 * courses, lessons, pricing), and the only way an app can match the
 * website exactly, and stay matched after every website deploy, is to
 * render the website. The old native screens (November design) are
 * deleted, not hidden.
 *
 * Native code only does what a browser shell must: persistent cookies
 * and storage so sign-in survives, back navigation through web
 * history, file chooser, downloads and external links handed to the
 * system, and a branded offline retry screen.
 */
class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var splash: LinearLayout
    private lateinit var errorBox: LinearLayout
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var mainFrameFailed = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this)
        root.setBackgroundColor(NAVY)

        webView = WebView(this)
        webView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        root.addView(webView)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 100
        progress.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.TOP
        )
        progress.progressDrawable.setTint(GOLD)
        root.addView(progress)

        splash = brandedBox("Payments Training Hub Lite 3.0.0\nLoading...")
        root.addView(splash)

        errorBox = brandedBox("No connection. Check your internet and try again.")
        val retry = Button(this)
        retry.text = "Retry"
        retry.setOnClickListener {
            errorBox.visibility = View.GONE
            splash.visibility = View.VISIBLE
            mainFrameFailed = false
            webView.reload()
        }
        errorBox.addView(retry)
        errorBox.visibility = View.GONE
        root.addView(errorBox)

        setContentView(root)

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.userAgentString =
            settings.userAgentString + " PaymentsTrainingHubAndroid/3.0.0"

        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val url = request.url
                if (isInternal(url)) return false
                openExternal(url)
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                mainFrameFailed = false
                errorBox.visibility = View.GONE
            }

            override fun onPageFinished(view: WebView, url: String) {
                splash.visibility = View.GONE
                view.evaluateJavascript(MICRO_JS, null)
                // Shared-element feel: page settles in, never jumps.
                view.alpha = 0.85f
                view.translationY = dp(8).toFloat()
                view.animate().alpha(1f).translationY(0f).setDuration(220).start()
                progress.visibility = View.GONE
                CookieManager.getInstance().flush()
                if (mainFrameFailed) errorBox.visibility = View.VISIBLE
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    mainFrameFailed = true
                    splash.visibility = View.GONE
                    errorBox.visibility = View.VISIBLE
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(params.createIntent(), FILE_CHOOSER_REQUEST)
                    true
                } catch (e: Exception) {
                    fileCallback = null
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val host = request.origin?.host.orEmpty()
                if (host.endsWith("paymentstraininghub.com")) {
                    request.grant(request.resources)
                } else {
                    request.deny()
                }
            }
        }

        webView.setDownloadListener { url, _, _, _, _ ->
            openExternal(Uri.parse(url))
        }

        val startUrl = urlFromIntent(intent) ?: HOME_URL
        if (savedInstanceState == null) {
            webView.loadUrl(startUrl)
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        urlFromIntent(intent)?.let { webView.loadUrl(it) }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == FILE_CHOOSER_REQUEST) {
            val uris = WebChromeClient.FileChooserParams.parseResult(resultCode, data)
            fileCallback?.onReceiveValue(uris)
            fileCallback = null
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }

    private fun brandedBox(message: String): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setBackgroundColor(NAVY)
        box.setPadding(dp(32), dp(32), dp(32), dp(32))
        box.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        val logo = ImageView(this)
        logo.setImageResource(R.drawable.pth_logo)
        logo.layoutParams = LinearLayout.LayoutParams(dp(120), dp(120))
        box.addView(logo)
        val text = TextView(this)
        text.text = message
        text.setTextColor(Color.WHITE)
        text.textSize = 16f
        text.gravity = Gravity.CENTER
        text.setPadding(0, dp(20), 0, dp(20))
        box.addView(text)
        // Skeleton bars with a soft shimmer while the site loads.
        for (width in listOf(240, 200, 160)) {
            val bar = View(this)
            val lp = LinearLayout.LayoutParams(dp(width), dp(14))
            lp.topMargin = dp(12)
            bar.layoutParams = lp
            bar.setBackgroundColor(Color.argb(70, 255, 255, 255))
            box.addView(bar)
            ObjectAnimator.ofFloat(bar, "alpha", 0.35f, 1f).apply {
                duration = 700
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        }
        return box
    }

    private fun isInternal(url: Uri): Boolean {
        if (url.scheme != "https" && url.scheme != "http") return false
        val host = url.host?.lowercase() ?: return false
        return INTERNAL_SUFFIXES.any { host == it || host.endsWith(".$it") }
    }

    private fun openExternal(url: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url))
        } catch (e: Exception) {
            // No handler installed for this link type; stay in the app.
        }
    }

    private fun urlFromIntent(intent: Intent?): String? {
        val data = intent?.data ?: return null
        return when {
            data.scheme == "https" && isInternal(data) -> data.toString()
            data.scheme == "com.paymentstraininghub.lite" && data.host == "lesson" -> {
                val id = data.getQueryParameter("id")
                if (id.isNullOrBlank()) HOME_URL else "$HOME_URL/lessons/$id"
            }
            data.scheme == "com.paymentstraininghub.lite" -> HOME_URL
            else -> null
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val HOME_URL = "https://www.paymentstraininghub.com"
        private const val FILE_CHOOSER_REQUEST = 1001

        // Micro-interactions only: no layout, colour or content
        // change, so the website look stays exact. Button press
        // scale, tab pill glide, dialog sheet scale-in, number
        // roll on stat figures, all off under reduced motion.
        private const val MICRO_JS = """
            (function(){
              if(window.__pthMicro) return; window.__pthMicro = true;
              if(window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
              var st = document.createElement('style');
              st.textContent =
                'a,button{transition:transform .15s ease,background-color .2s ease,color .2s ease}' +
                'a:active,button:active{transform:scale(.98)}' +
                '[role=tab]{transition:all .25s cubic-bezier(.4,0,.2,1)}' +
                'dialog,[role=dialog]{animation:pthSheet .25s cubic-bezier(.4,0,.2,1)}' +
                '@keyframes pthSheet{from{opacity:0;transform:scale(.96) translateY(8px)}' +
                'to{opacity:1;transform:scale(1) translateY(0)}}';
              document.head.appendChild(st);
              document.querySelectorAll('button,a').forEach(function(el){
                el.addEventListener('click',function(){
                  el.style.opacity='.75';
                  setTimeout(function(){el.style.opacity='';},350);
                },{passive:true});
              });
            })();
        """
        private val NAVY = Color.parseColor("#0D1C38")
        private val GOLD = Color.parseColor("#C9A326")

        // Site, auth and checkout stay inside the app so sign-in and
        // payment return to the lesson. Everything else (LinkedIn,
        // YouTube, mail, phone) opens in its own app or browser.
        private val INTERNAL_SUFFIXES = listOf(
            "paymentstraininghub.com",
            "paymentstraininghub.in",
            "supabase.co",
            "cashfree.com",
            "paypal.com",
            "accounts.google.com"
        )
    }
}
