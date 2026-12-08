package com.hotelkandil.app

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/**
 * Hotel Kandil app: website ko safe WebView me kholta hai.
 *
 * Safety:
 *  - sirf HTTPS, cleartext band (network_security_config)
 *  - WebView sirf apni website (siteUrl ka host) dikhata hai; baaki links (WhatsApp, call,
 *    maps...) phone ke dusre app me khulte hain
 *  - koi addJavascriptInterface nahi, file access band, mixed content band
 *  - SSL error par page kholne se mana (bypass nahi)
 *  - camera / location / mic ki koi permission nahi maangta
 */
class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar

    private val siteHost: String by lazy { Uri.parse(BuildConfig.SITE_URL).host.orEmpty() }

    private var lastExternalUrl: String = ""
    private var lastExternalAt: Long = 0L

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        webView.setBackgroundColor(0xFFFBF7F1.toInt())

        with(webView.settings) {
            javaScriptEnabled = true            // website ko chalne ke liye zaruri
            domStorageEnabled = true            // cart / orders (localStorage) ke liye
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = false   // intro video ke liye
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = true // window.open (WhatsApp) ke liye
            setGeolocationEnabled(false)
            // Website is marker se pehchan leti hai ki wo app ke andar khuli hai
            // (taaki app ke andar "Download App" button na dikhe)
            userAgentString = "$userAgentString HotelKandilApp/${BuildConfig.VERSION_NAME}"
        }

        webView.setDownloadListener { url, _, _, _, _ ->
            val uri = Uri.parse(url)
            if (uri.scheme.equals("https", ignoreCase = true)) openExternal(uri)
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                handleUrl(request.url)

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) showOfflinePage()
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel() // kabhi proceed() nahi
                if (Uri.parse(error.url).host.equals(siteHost, ignoreCase = true)) showOfflinePage()
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                recreate()
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            // Website alert() / confirm() use karti hai (cart clear, order warnings)
            override fun onJsAlert(
                view: WebView, url: String?, message: String?, result: android.webkit.JsResult
            ): Boolean {
                AlertDialog.Builder(this@MainActivity)
                    .setMessage(message)
                    .setPositiveButton(R.string.ok) { _, _ -> result.confirm() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }

            override fun onJsConfirm(
                view: WebView, url: String?, message: String?, result: android.webkit.JsResult
            ): Boolean {
                AlertDialog.Builder(this@MainActivity)
                    .setMessage(message)
                    .setPositiveButton(R.string.ok) { _, _ -> result.confirm() }
                    .setNegativeButton(R.string.cancel) { _, _ -> result.cancel() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl(BuildConfig.SITE_URL)
        }
    }

    /** true = WebView ko roko (hum sambhalenge), false = WebView khud khole. */
    private fun handleUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        return when {
            // Apni website: andar hi khulne do
            scheme == "https" && uri.host.equals(siteHost, ignoreCase = true) -> false
            // Offline page ka "Dobara koshish karo" button
            scheme == "hotelkandil" -> {
                webView.loadUrl(BuildConfig.SITE_URL)
                true
            }
            // WhatsApp, call, SMS, maps, dusri websites: phone ke app me
            scheme in EXTERNAL_SCHEMES -> {
                openExternal(uri)
                true
            }
            // Baaki sab (http, intent:, file:, data: ...) band
            else -> true
        }
    }

    private fun openExternal(uri: Uri) {
        // Website window.open aur location.href dono try karti hai; double launch rokne ke liye
        val now = SystemClock.elapsedRealtime()
        val key = uri.toString()
        if (key == lastExternalUrl && now - lastExternalAt < 1500) return
        lastExternalUrl = key
        lastExternalAt = now
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showOfflinePage() {
        val html = assets.open("offline.html").bufferedReader().use { it.readText() }
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        webView.stopLoading()
        webView.destroy()
        super.onDestroy()
    }

    private companion object {
        val EXTERNAL_SCHEMES = setOf("https", "tel", "mailto", "sms", "smsto", "whatsapp", "geo")
    }
}
