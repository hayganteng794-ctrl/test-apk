
package id.ngewed.free

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

class MuseWebActivity : Activity() {

    private var webView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val profileId = intent.getStringExtra("profile_id") ?: ""
        val cloneName = intent.getStringExtra("clone_name") ?: "Muse AI"
        val cloneUrl = intent.getStringExtra("clone_url") ?: ""

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        if (profileId.isBlank() || cloneUrl.isBlank()) {
            finish()
            return
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12, 12, 12, 12)
        }

        val title = TextView(this).apply {
            text = cloneName
            textSize = 18f
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            )
        }

        val backButton = Button(this).apply {
            text = "Kembali"
            setOnClickListener { finish() }
        }

        header.addView(title)
        header.addView(backButton)
        layout.addView(header)

        if (!WebViewFeature.isFeatureSupported(
                WebViewFeature.MULTI_PROFILE
            )
        ) {
            val message = TextView(this).apply {
                text = "Multi-Profile tidak didukung WebView perangkat ini. Perbarui Android System WebView atau Chrome."
                textSize = 16f
                setPadding(20, 30, 20, 20)
            }

            layout.addView(message)
            setContentView(layout)
            return
        }

        try {
            ProfileStore.getInstance()
                .getOrCreateProfile(profileId)

            val browser = WebView(this)

            // Pasang profil sebelum mengubah pengaturan WebView.
            WebViewCompat.setProfile(browser, profileId)

            browser.settings.javaScriptEnabled = true
            browser.settings.domStorageEnabled = true
            browser.settings.loadsImagesAutomatically = true

            browser.webViewClient = WebViewClient()
            browser.webChromeClient = WebChromeClient()

            browser.loadUrl(cloneUrl)

            webView = browser

            layout.addView(
                browser,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            )

            setContentView(layout)

        } catch (e: Exception) {
            val message = TextView(this).apply {
                text = "Gagal membuka clone: ${e.message}"
                textSize = 16f
                setPadding(20, 30, 20, 20)
            }

            layout.addView(message)
            setContentView(layout)
        }
    }

    override fun onBackPressed() {
        val browser = webView

        if (browser?.canGoBack() == true) {
            browser.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onPause() {
        webView?.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
    }

    override fun onDestroy() {
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
            removeAllViews()
            destroy()
        }

        webView = null
        super.onDestroy()
    }
}
