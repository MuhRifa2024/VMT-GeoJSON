package com.muhrifa.vmt

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.muhrifa.vmt.databinding.ActivityMapBinding

/**
 * Layar peta. Pada Fase 1 hanya berisi teks sederhana;
 * MapView MapLibre ditambahkan pada Fase 3.
 */
class MapActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMapBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMapBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarPadding(binding.root)
    }
}
