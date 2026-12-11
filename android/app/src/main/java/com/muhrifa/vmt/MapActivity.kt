package com.muhrifa.vmt

import android.content.res.ColorStateList
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.Gravity
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.muhrifa.vmt.databinding.ActivityMapBinding
import com.muhrifa.vmt.geo.SpatialController
import com.muhrifa.vmt.routing.RouteController
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sinh

/**
 * Layar peta: MapView MapLibre Native yang memuat assets/style.json (tile VMT).
 */
class MapActivity : AppCompatActivity() {

    private enum class Basemap { OSM, SAT, NONE }

    private lateinit var binding: ActivityMapBinding
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private lateinit var routeController: RouteController
    private lateinit var spatialController: SpatialController

    // Status yang bertahan saat layar diputar.
    private var basemap = Basemap.OSM
    private val layerVisible = linkedMapOf(
        LAYER_NEGARA to true,
        LAYER_PROVINSI to true,
        LAYER_JALAN to true,
        LAYER_GEDUNG to true,
    )
    private var panelCollapsed = false
    private var savedCamera: CameraPosition? = null

    private var systemBars: Insets = Insets.NONE
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Inisialisasi MapLibre wajib sebelum setContentView (PRD M7).
        MapLibre.getInstance(this)
        binding = ActivityMapBinding.inflate(layoutInflater)
        setContentView(binding.root)

        restoreState(savedInstanceState)
        setupInsets()
        setupPanel()
        routeController = RouteController(
            this, binding, savedInstanceState,
            onRouteShown = {
                // Lipat panel saat rute tampil supaya garis rute tidak tertutup.
                if (!panelCollapsed) {
                    panelCollapsed = true
                    applyPanelCollapsed()
                }
            },
            // Mode "Cek koordinat" dan pemilihan titik rute saling mematikan (PRD G1).
            onPickStarted = { spatialController.deactivate() },
        )
        spatialController = SpatialController(this, binding, savedInstanceState) { routeController.cancelPick() }

        binding.retryButton.setOnClickListener { loadMap() }
        binding.backButton.setOnClickListener { finish() }

        binding.mapView.onCreate(savedInstanceState)
        binding.mapView.addOnDidFailLoadingMapListener { message ->
            showError(getString(R.string.map_error_load, message))
        }
        binding.mapView.getMapAsync { mapLibreMap ->
            map = mapLibreMap
            configureMap(mapLibreMap)
            routeController.attachMap(mapLibreMap)
            spatialController.attachMap(mapLibreMap)
            loadMap()
        }
    }

    // ---------- Status ----------

    private fun restoreState(state: Bundle?) {
        if (state == null) return
        basemap = Basemap.entries.getOrElse(state.getInt(KEY_BASEMAP)) { Basemap.OSM }
        for (id in layerVisible.keys) {
            layerVisible[id] = state.getBoolean(KEY_LAYER_PREFIX + id, true)
        }
        panelCollapsed = state.getBoolean(KEY_PANEL_COLLAPSED, false)
        if (state.containsKey(KEY_CAM_ZOOM)) {
            savedCamera = CameraPosition.Builder()
                .target(LatLng(state.getDouble(KEY_CAM_LAT), state.getDouble(KEY_CAM_LON)))
                .zoom(state.getDouble(KEY_CAM_ZOOM))
                .build()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_BASEMAP, basemap.ordinal)
        for ((id, visible) in layerVisible) {
            outState.putBoolean(KEY_LAYER_PREFIX + id, visible)
        }
        outState.putBoolean(KEY_PANEL_COLLAPSED, panelCollapsed)
        val camera = map?.cameraPosition ?: savedCamera
        val target = camera?.target
        if (camera != null && target != null) {
            outState.putDouble(KEY_CAM_LAT, target.latitude)
            outState.putDouble(KEY_CAM_LON, target.longitude)
            outState.putDouble(KEY_CAM_ZOOM, camera.zoom)
        }
        routeController.saveState(outState)
        spatialController.saveState(outState)
        binding.mapView.onSaveInstanceState(outState)
    }

    // ---------- Tata letak ----------

    private fun setupInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.uiLayer.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            binding.errorOverlay.setPadding(
                systemBars.left + dp(24), systemBars.top + dp(24),
                systemBars.right + dp(24), systemBars.bottom + dp(24),
            )
            map?.let { applyMapUiMargins(it) }
            insets
        }
    }

    private fun setupPanel() {
        applyPanelCollapsed()
        binding.collapseButton.setOnClickListener {
            panelCollapsed = !panelCollapsed
            applyPanelCollapsed()
        }

        binding.worldButton.setOnClickListener {
            val minZoom = map?.minZoomLevel ?: 0.0
            flyTo(WORLD_LAT, WORLD_LON, max(WORLD_ZOOM, minZoom))
        }
        binding.indonesiaButton.setOnClickListener { flyTo(INDONESIA_LAT, INDONESIA_LON, INDONESIA_ZOOM) }
        binding.bandungButton.setOnClickListener { flyTo(BANDUNG_LAT, BANDUNG_LON, BANDUNG_JUMP_ZOOM) }

        // Pasang nilai yang dipulihkan dulu, baru listener.
        binding.basemapGroup.check(
            when (basemap) {
                Basemap.OSM -> R.id.basemapOsm
                Basemap.SAT -> R.id.basemapSat
                Basemap.NONE -> R.id.basemapNone
            }
        )
        binding.basemapGroup.setOnCheckedChangeListener { _, checkedId ->
            basemap = when (checkedId) {
                R.id.basemapSat -> Basemap.SAT
                R.id.basemapNone -> Basemap.NONE
                else -> Basemap.OSM
            }
            applyBasemap()
        }

        val switches = mapOf(
            LAYER_NEGARA to binding.switchNegara,
            LAYER_PROVINSI to binding.switchProvinsi,
            LAYER_JALAN to binding.switchJalan,
            LAYER_GEDUNG to binding.switchGedung,
        )
        for ((id, switch) in switches) {
            switch.isChecked = layerVisible[id] ?: true
            switch.setOnCheckedChangeListener { _, checked ->
                layerVisible[id] = checked
                style?.let { setLayerVisible(it, id, checked) }
            }
        }

        applyAttribution()
        updateZoomUi(savedCamera?.zoom ?: BANDUNG_START_ZOOM)
    }

    private fun applyPanelCollapsed() {
        binding.panelBody.visibility = if (panelCollapsed) View.GONE else View.VISIBLE
        binding.collapseButton.setText(if (panelCollapsed) R.string.panel_expand else R.string.panel_collapse)
    }

    // ---------- Peta ----------

    private fun configureMap(m: MapLibreMap) {
        // Atribusi ditampilkan sendiri (hanya peta dasar yang aktif), lihat applyAttribution().
        m.uiSettings.isAttributionEnabled = false
        applyMapUiMargins(m)

        val camera = savedCamera ?: CameraPosition.Builder()
            .target(LatLng(BANDUNG_LAT, BANDUNG_LON))
            .zoom(BANDUNG_START_ZOOM)
            .build()
        m.moveCamera(CameraUpdateFactory.newCameraPosition(camera))

        // Batas kamera tidak diubah selama kamera bergerak, karena mengubahnya di tengah
        // animasi memutus animasi tombol Dunia/Indonesia/Bandung.
        m.addOnCameraMoveListener {
            updateZoomUi(m.cameraPosition.zoom)
        }
        m.addOnCameraIdleListener {
            updateZoomUi(m.cameraPosition.zoom)
            updateCameraLimits()
        }
        binding.mapView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateCameraLimits() }
        updateCameraLimits()
    }

    private fun applyMapUiMargins(m: MapLibreMap) {
        val margin = dp(8)
        m.uiSettings.compassGravity = Gravity.TOP or Gravity.END
        m.uiSettings.setCompassMargins(0, systemBars.top + margin, systemBars.right + margin, 0)
        m.uiSettings.logoGravity = Gravity.BOTTOM or Gravity.START
        m.uiSettings.setLogoMargins(systemBars.left + margin, 0, 0, systemBars.bottom + margin)
    }

    /** Memuat style; bila tidak ada jaringan, tampilkan overlay kesalahan (PRD M4). */
    private fun loadMap() {
        val m = map ?: return
        if (!isOnline()) {
            showError(getString(R.string.map_error_offline))
            return
        }
        hideError()
        if (style != null) return // Style sudah ada; MapLibre memuat ulang tile sendiri saat jaringan kembali.
        m.setStyle(Style.Builder().fromUri(STYLE_URI)) { loaded ->
            style = loaded
            applyBasemap()
            for ((id, visible) in layerVisible) setLayerVisible(loaded, id, visible)
            routeController.onStyleLoaded(loaded)
            spatialController.onStyleLoaded(loaded)
        }
    }

    private fun showError(detail: String) {
        binding.errorDetail.text = detail
        binding.errorOverlay.visibility = View.VISIBLE
    }

    private fun hideError() {
        binding.errorOverlay.visibility = View.GONE
    }

    private fun flyTo(lat: Double, lon: Double, zoom: Double) {
        val m = map ?: return
        // Sebelum animasi, longgarkan batas ke zoom terbesar di antara posisi sekarang dan tujuan.
        // Batas dari zoom kecil (mis. Dunia, bujur ±110°) akan menahan tujuan seperti Indonesia (118°).
        updateCameraLimits(forZoom = max(m.cameraPosition.zoom, zoom))
        val position = CameraPosition.Builder().target(LatLng(lat, lon)).zoom(zoom).build()
        m.animateCamera(CameraUpdateFactory.newCameraPosition(position), FLY_DURATION_MS)
    }

    private fun applyBasemap() {
        val s = style
        if (s != null) {
            setLayerVisible(s, LAYER_OSM, basemap == Basemap.OSM)
            setLayerVisible(s, LAYER_SAT, basemap == Basemap.SAT)
        }
        applyAttribution()
    }

    private fun applyAttribution() {
        val text = when (basemap) {
            Basemap.OSM -> getString(R.string.attribution_osm)
            Basemap.SAT -> getString(R.string.attribution_sat)
            Basemap.NONE -> null
        }
        binding.attributionText.text = text
        binding.attributionText.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    private fun setLayerVisible(s: Style, layerId: String, visible: Boolean) {
        s.getLayer(layerId)?.setProperties(
            PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE)
        )
    }

    private fun updateZoomUi(zoom: Double) {
        binding.zoomBadge.text = String.format(Locale.US, "z %.1f", zoom)
        val active = when {
            zoom < 3.5 -> binding.worldButton
            zoom <= 10.0 -> binding.indonesiaButton
            else -> binding.bandungButton
        }
        for (button in listOf(binding.worldButton, binding.indonesiaButton, binding.bandungButton)) {
            setJumpButtonActive(button, button == active)
        }
    }

    private fun setJumpButtonActive(button: MaterialButton, active: Boolean) {
        val accent = ContextCompat.getColor(this, R.color.accent)
        button.backgroundTintList = ColorStateList.valueOf(if (active) accent else Color.TRANSPARENT)
        button.setTextColor(if (active) Color.WHITE else accent)
    }

    /**
     * Batas dunia (PRD M3): zoom minimum membuat dunia setinggi layar, dan titik tengah kamera
     * dibatasi supaya tepi layar tidak melewati tepi dunia (bujur ±180, lintang batas Mercator).
     * Batas dihitung untuk [forZoom] (bawaan: zoom saat ini) dan diperbarui saat kamera berhenti.
     */
    private fun updateCameraLimits(forZoom: Double? = null) {
        val m = map ?: return
        val density = resources.displayMetrics.density
        val widthDp = binding.mapView.width / density
        val heightDp = binding.mapView.height / density
        if (widthDp <= 0f || heightDp <= 0f) return

        val minZoom = max(0.0, log2(heightDp.toDouble() / WORLD_TILE_DP))
        m.setMinZoomPreference(minZoom)

        val zoom = max(forZoom ?: m.cameraPosition.zoom, minZoom)
        val worldDp = WORLD_TILE_DP * 2.0.pow(zoom)
        // Setengah lebar/tinggi layar sebagai pecahan dunia (0..1).
        val halfWidth = widthDp / worldDp / 2.0
        val halfHeight = heightDp / worldDp / 2.0

        val lonLimit = max(EPSILON, 180.0 - halfWidth * 360.0)
        val latLimit = max(EPSILON, mercatorYToLat(min(0.5 - EPSILON, halfHeight)))
        m.setLatLngBoundsForCameraTarget(LatLngBounds.from(latLimit, lonLimit, -latLimit, -lonLimit))
    }

    // ---------- Jaringan ----------

    private fun isOnline(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                runOnUiThread {
                    if (binding.errorOverlay.visibility != View.VISIBLE && !isOnline()) {
                        Snackbar.make(binding.root, R.string.network_lost, Snackbar.LENGTH_LONG).show()
                    }
                }
            }
        }
        cm.registerDefaultNetworkCallback(callback)
        networkCallback = callback
    }

    private fun unregisterNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        networkCallback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        networkCallback = null
    }

    // ---------- Siklus hidup (PRD M6) ----------

    override fun onStart() {
        super.onStart()
        binding.mapView.onStart()
        registerNetworkCallback()
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        binding.mapView.onPause()
        super.onPause()
    }

    override fun onStop() {
        unregisterNetworkCallback()
        binding.mapView.onStop()
        super.onStop()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        binding.mapView.onLowMemory()
    }

    override fun onDestroy() {
        routeController.destroy()
        binding.mapView.onDestroy()
        super.onDestroy()
    }

    // ---------- Bantuan ----------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /** y Mercator ternormalisasi (0 = tepi utara, 1 = tepi selatan) ke lintang. */
    private fun mercatorYToLat(y: Double): Double = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y))))

    private companion object {
        const val STYLE_URI = "asset://style.json"

        const val LAYER_OSM = "osm"
        const val LAYER_SAT = "sat"
        const val LAYER_NEGARA = "negara-garis"
        const val LAYER_PROVINSI = "provinsi-garis"
        const val LAYER_JALAN = "jalan"
        const val LAYER_GEDUNG = "gedung"

        // Kamera (PRD bagian 7).
        const val WORLD_LAT = 20.0
        const val WORLD_LON = 0.0
        const val WORLD_ZOOM = 1.0
        const val INDONESIA_LAT = -2.0
        const val INDONESIA_LON = 118.0
        const val INDONESIA_ZOOM = 4.0
        const val BANDUNG_LAT = -6.8735
        const val BANDUNG_LON = 107.5762
        const val BANDUNG_START_ZOOM = 14.0
        const val BANDUNG_JUMP_ZOOM = 15.0
        const val FLY_DURATION_MS = 2500

        /** Lebar dunia pada zoom 0 dalam dp di MapLibre. */
        const val WORLD_TILE_DP = 512.0
        const val EPSILON = 1e-6

        const val KEY_BASEMAP = "basemap"
        const val KEY_LAYER_PREFIX = "layer_"
        const val KEY_PANEL_COLLAPSED = "panel_collapsed"
        const val KEY_CAM_LAT = "cam_lat"
        const val KEY_CAM_LON = "cam_lon"
        const val KEY_CAM_ZOOM = "cam_zoom"
    }
}
