package com.muhrifa.vmt.geo

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.muhrifa.vmt.R
import com.muhrifa.vmt.databinding.ActivityMapBinding
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/**
 * Fitur referensi spasial (PRD bagian 8): mode "Cek koordinat" dengan penanda dan kartu
 * koordinat, baris "Pusat peta", dan dialog "Tentang referensi spasial".
 */
class SpatialController(
    private val activity: AppCompatActivity,
    private val binding: ActivityMapBinding,
    savedState: Bundle?,
    /** Dipanggil saat mode diaktifkan, supaya pemilihan titik rute dimatikan (PRD G1). */
    private val onModeEnabled: () -> Unit,
) {
    private var map: MapLibreMap? = null
    private var style: Style? = null

    // Status yang bertahan saat layar diputar (PRD G7).
    private var active = false
    private var point: LatLng? = null
    private var centerFormat = 0

    init {
        if (savedState != null) {
            active = savedState.getBoolean(KEY_ACTIVE)
            if (savedState.containsKey(KEY_LAT)) point = LatLng(savedState.getDouble(KEY_LAT), savedState.getDouble(KEY_LON))
            centerFormat = savedState.getInt(KEY_FORMAT).coerceIn(0, FORMAT_COUNT - 1)
        }
        setupUi()
        showPoint()
    }

    fun saveState(out: Bundle) {
        out.putBoolean(KEY_ACTIVE, active)
        point?.let { out.putDouble(KEY_LAT, it.latitude); out.putDouble(KEY_LON, it.longitude) }
        out.putInt(KEY_FORMAT, centerFormat)
    }

    private fun setupUi() {
        // Pasang nilai yang dipulihkan dulu, baru listener.
        binding.coordSwitch.isChecked = active
        binding.coordSwitch.setOnCheckedChangeListener { _, checked -> setActive(checked) }
        binding.coordCloseButton.setOnClickListener { setPoint(null) }
        binding.spatialInfoButton.setOnClickListener {
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.spatial_info_title)
                .setMessage(R.string.spatial_info_body)
                .setPositiveButton(R.string.dialog_ok, null)
                .show()
        }
        binding.centerFormatSpinner.setSelection(centerFormat, false)
        binding.centerFormatSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                centerFormat = position
                updateCenter()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    /** Mematikan mode; dipanggil saat pemilihan titik rute dimulai (PRD G1). */
    fun deactivate() {
        if (active) binding.coordSwitch.isChecked = false
    }

    private fun setActive(value: Boolean) {
        if (active == value) return
        active = value
        if (value) onModeEnabled() else setPoint(null)
    }

    private fun setPoint(p: LatLng?) {
        point = p
        showPoint()
    }

    // ---------- Peta ----------

    fun attachMap(m: MapLibreMap) {
        map = m
        m.addOnMapClickListener { latLng ->
            if (!active) return@addOnMapClickListener false
            setPoint(latLng)
            true
        }
        m.addOnCameraIdleListener { updateCenter() }
        updateCenter()
    }

    fun onStyleLoaded(s: Style) {
        style = s
        s.addSource(GeoJsonSource(SOURCE_CHECK))
        s.addLayer(
            CircleLayer(LAYER_CHECK, SOURCE_CHECK).apply {
                setProperties(
                    PropertyFactory.circleRadius(7f),
                    PropertyFactory.circleColor("#0f766e"),
                    PropertyFactory.circleStrokeColor("#ffffff"),
                    PropertyFactory.circleStrokeWidth(2f),
                )
            }
        )
        showPoint()
    }

    private fun showPoint() {
        val p = point
        style?.getSourceAs<GeoJsonSource>(SOURCE_CHECK)?.setGeoJson(
            FeatureCollection.fromFeatures(
                if (p == null) emptyList() else listOf(Feature.fromGeometry(Point.fromLngLat(p.longitude, p.latitude)))
            )
        )
        if (p == null) {
            binding.coordCard.visibility = View.GONE
            return
        }
        val lat = p.latitude
        val lon = p.longitude
        binding.coordDecimal.text = activity.getString(R.string.coord_decimal, CoordFormat.decimal(lat, lon))
        binding.coordDms.text = activity.getString(R.string.coord_dms, CoordFormat.dms(lat, lon))
        binding.coordMercator.text = activity.getString(R.string.coord_mercator, CoordFormat.mercator(lat, lon))
        binding.coordUtm.text = CoordFormat.utm(lat, lon)?.let { activity.getString(R.string.coord_utm, it) }
            ?: activity.getString(R.string.coord_utm_unavailable)
        binding.coordCard.visibility = View.VISIBLE
    }

    private fun updateCenter() {
        val target = map?.cameraPosition?.target ?: return
        val lat = target.latitude
        val lon = target.longitude
        binding.centerText.text = when (centerFormat) {
            1 -> CoordFormat.dms(lat, lon)
            2 -> CoordFormat.mercator(lat, lon)
            3 -> CoordFormat.utm(lat, lon) ?: activity.getString(R.string.coord_utm_unavailable)
            else -> CoordFormat.decimal(lat, lon)
        }
    }

    private companion object {
        const val FORMAT_COUNT = 4
        const val LAYER_CHECK = "titik-cek"
        const val SOURCE_CHECK = "titik-cek-sumber"
        const val KEY_ACTIVE = "coord_active"
        const val KEY_LAT = "coord_lat"
        const val KEY_LON = "coord_lon"
        const val KEY_FORMAT = "coord_format"
    }
}
