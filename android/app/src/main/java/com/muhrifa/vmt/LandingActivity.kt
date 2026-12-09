package com.muhrifa.vmt

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.muhrifa.vmt.databinding.ActivityLandingBinding

/**
 * Layar pembuka. Pada Fase 1 hanya berisi teks sederhana dan tombol sementara;
 * pada Fase 2 isinya diganti halaman Croot di WebView.
 */
class LandingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLandingBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLandingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarPadding(binding.root)

        binding.openMapButton.setOnClickListener {
            startActivity(Intent(this, MapActivity::class.java))
        }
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
