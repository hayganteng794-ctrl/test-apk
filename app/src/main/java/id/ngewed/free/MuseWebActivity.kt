
package id.ngewed.free

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null

    companion object {
        private const val FILE_CHOOSER_REQUEST = 7401
        private const val MAX_URL_LENGTH = 2048
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val profileId = intent.getStringExtra("profile_id").orEmpty()
        val cloneName = intent.getStringExtra("clone_name") ?: "Muse AI"
        val cloneUrl = intent.getStringExtra("clone_url").orEmpty()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            fitsSystemWindows = true
        }

        if (!profileId.matches(Regex("[a-zA-Z0-9_-]{1,80}"))) {
            showMessage(layout, "ID profil tidak valid.")
            return
        }

        val validUrl = normalizeHttpsUrl(cloneUrl)

        if (validUrl == null) {
            showMessage(
                layout,
                "Alamat website tidak valid. Gunakan HTTPS."
            )
            return
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(8), dp(4))
            setBackgroundColor(Color.WHITE)
            elevation = dp(2).toFloat()
        }

        val title = TextView(this).apply {
            text = cloneName
            textSize = 15f
            setTextColor(Color.BLACK)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END

            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            )
        }

        val backButton = Button(this).apply {
            text = "Kembali"
            isAllCaps = false
            setOnClickListener {
                goBackOrFinish()
            }
        }

        header.addView(title)
        header.addView(backButton)

        layout.addView(
            header,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            )
        )

        if (
            !WebViewFeature.isFeatureSupported(
                WebViewFeature.MULTI_PROFILE
            )
        ) {
            showMessage(
                layout,
                "Multi-Profile belum didukung Android System WebView perangkat ini. Coba perbarui Android System WebView atau Chrome."
            )
            return
        }

        try {
            // Gunakan profil permanen agar setiap clone memiliki
            // cookie dan sesi login masing-masing.
            val profileStore = ProfileStore.getInstance()
            profileStore.getOrCreateProfile(profileId)

            val browser = WebView(this)

            WebViewCompat.setProfile(browser, profileId)

            // Prioritas renderer disesuaikan agar renderer yang
            // tidak terlihat dapat dilepas saat sistem kekurangan RAM.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                browser.setRendererPriorityPolicy(
                    WebView.RENDERER_PRIORITY_BOUND,
                    true
                )
            }

            browser.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true

                loadsImagesAutomatically = true
                cacheMode = android.webkit.WebSettings.LOAD_DEFAULT

                allowFileAccess = false
                allowContentAccess = true

                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)

                useWideViewPort = true
                loadWithOverviewMode = true

                mixedContentMode =
                    android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW

                mediaPlaybackRequiresUserGesture = true

                textZoom = 100
            }

            browser.isVerticalScrollBarEnabled = false
            browser.isHorizontalScrollBarEnabled = false

            browser.webViewClient = object : WebViewClient() {

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    return !request.url.scheme.equals(
                        "https",
                        ignoreCase = true
                    )
                }
            }

            browser.webChromeClient = object : WebChromeClient() {

                override fun onShowFileChooser(
                    webView: WebView,
                    filePathCallback: ValueCallback<Array<Uri>>,
                    fileChooserParams: FileChooserParams
                ): Boolean {

                    fileChooserCallback?.onReceiveValue(null)
                    fileChooserCallback = filePathCallback

                    return try {
                        val intent = fileChooserParams.createIntent()

                        @Suppress("DEPRECATION")
                        startActivityForResult(
                            intent,
                            FILE_CHOOSER_REQUEST
                        )

                        true
                    } catch (_: Exception) {
                        fileChooserCallback?.onReceiveValue(null)
                        fileChooserCallback = null
                        false
                    }
                }
            }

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

            browser.loadUrl(validUrl)

        } catch (e: Exception) {
            releaseWebView()

            showMessage(
                layout,
                "Gagal membuka clone: ${
                    e.message ?: "Kesalahan tidak diketahui"
                }"
            )
        }
    }

    private fun normalizeHttpsUrl(input: String): String? {
        if (input.isBlank() || input.length > MAX_URL_LENGTH) {
            return null
        }

        if (
            input.any {
                it.isWhitespace() || it.isISOControl()
            }
        ) {
            return null
        }

        return runCatching {
            val uri = Uri.parse(input)

            if (
                !uri.isHierarchical ||
                !uri.scheme.equals("https", ignoreCase = true) ||
                uri.host.isNullOrBlank() ||
                uri.userInfo != null ||
                uri.port == 0 ||
                uri.port > 65535
            ) {
                return null
            }

            uri.normalizeScheme().toString()
        }.getOrNull()
    }

    private fun showMessage(
        layout: LinearLayout,
        message: String
    ) {
        val messageView = TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(Color.BLACK)
            setPadding(dp(18), dp(22), dp(18), dp(16))
        }

        layout.addView(messageView)

        val backButton = Button(this).apply {
            text = "Kembali"
            isAllCaps = false
            setOnClickListener {
                finish()
            }
        }

        layout.addView(
            backButton,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(18)
            }
        )

        setContentView(layout)
    }

    private fun goBackOrFinish() {
        val browser = webView

        if (browser?.canGoBack() == true) {
            browser.goBack()
        } else {
            finish()
        }
    }

    private fun releaseWebView() {
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = null

        val browser = webView
        webView = null

        browser?.apply {
            stopLoading()
            onPause()

            webChromeClient = null
            webViewClient = WebViewClient()

            (parent as? ViewGroup)?.removeView(this)

            removeAllViews()
            destroy()
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        goBackOrFinish()
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode != FILE_CHOOSER_REQUEST) return

        val callback = fileChooserCallback ?: return
        fileChooserCallback = null

        val results = if (resultCode == RESULT_OK) {
            WebChromeClient.FileChooserParams.parseResult(
                resultCode,
                data
            )
        } else {
            null
        }

        callback.onReceiveValue(results)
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
        releaseWebView()
        super.onDestroy()
    }
}
