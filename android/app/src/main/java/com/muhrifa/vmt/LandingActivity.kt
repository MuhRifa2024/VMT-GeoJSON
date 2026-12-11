package com.muhrifa.vmt

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import com.muhrifa.vmt.databinding.ActivityLandingBinding

/**
 * Layar pembuka: halaman Croot dari folder assets/landing/ yang ditampilkan di WebView.
 * Tautan vmt://map di halaman membuka MapActivity. Tanpa addJavascriptInterface.
 */
class LandingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLandingBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLandingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarPadding(binding.root)

        // Dari landing, tombol kembali menutup aplikasi.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
            }
        })

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        binding.webView.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }
        binding.webView.webViewClient = LandingWebViewClient(assetLoader)

        // Halaman statis, jadi cukup dimuat ulang setiap kali Activity dibuat (termasuk saat layar diputar).
        binding.webView.loadUrl(LANDING_URL)

        UpdateChecker.check(this)
    }

    override fun onResume() {
        super.onResume()
        binding.webView.onResume()
    }

    override fun onPause() {
        binding.webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        binding.webView.destroy()
        super.onDestroy()
    }

    private inner class LandingWebViewClient(
        private val assetLoader: WebViewAssetLoader,
    ) : WebViewClient() {

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? {
            val uri = request.url
            if (isLocalAsset(uri)) {
                return assetLoader.shouldInterceptRequest(uri)
            }
            // Selain aset lokal, tidak ada yang boleh dimuat dari jaringan.
            return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), null)
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            if (uri.scheme == "vmt" && uri.host == "map") {
                startActivity(Intent(this@LandingActivity, MapActivity::class.java))
                return true
            }
            // Alamat aset lokal boleh dimuat; tautan lain diblokir.
            return !isLocalAsset(uri)
        }
    }

    private fun isLocalAsset(uri: Uri): Boolean =
        uri.scheme == "https" && uri.host == WebViewAssetLoader.DEFAULT_DOMAIN

    private companion object {
        const val LANDING_URL = "https://appassets.androidplatform.net/assets/landing/index.html"
    }
}

/** Memberi jarak agar isi tidak tertutup status bar dan bilah navigasi. */
internal fun applySystemBarPadding(view: android.view.View) {
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }
}
