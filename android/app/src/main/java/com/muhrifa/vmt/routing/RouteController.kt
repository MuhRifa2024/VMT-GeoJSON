package com.muhrifa.vmt.routing

import android.content.res.ColorStateList
import android.content.res.AssetManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.doOnPreDraw
import com.google.android.material.button.MaterialButton
import com.muhrifa.vmt.R
import com.muhrifa.vmt.databinding.ActivityMapBinding
import com.muhrifa.vmt.geo.CoordFormat
import com.muhrifa.vmt.geo.Geodesic
import com.muhrifa.vmt.geo.WebMercator
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Menghubungkan peta dengan fitur rute: pemilihan titik A/B, moda, pemuatan graf di thread
 * latar, pencarian rute di thread latar, layer `rute` dan penanda, serta kartu hasil.
 */
class RouteController(
    private val activity: AppCompatActivity,
    private val binding: ActivityMapBinding,
    savedState: Bundle?,
    /** Dipanggil saat rute baru hasil tindakan pengguna tampil (mis. untuk melipat panel). */
    private val onRouteShown: () -> Unit = {},
    /** Dipanggil saat pemilihan titik dimulai, supaya mode "Cek koordinat" mati (PRD G1). */
    private val onPickStarted: () -> Unit = {},
) {
    private enum class Pick { NONE, START, END }

    /** Hasil perhitungan di thread latar, ditampilkan di thread UI. */
    private sealed class Outcome {
        class Message(val text: String) : Outcome()
        class Route(
            val points: List<Point>,
            val distanceM: Double,
            val straightM: Double,
            val durationS: Double,
            val mode: TravelMode,
        ) : Outcome()
    }

    private val main = Handler(Looper.getMainLooper())
    private var destroyed = false
    private var generation = 0

    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var graph: Graph? = cachedGraph
    private var loadFailed = false

    // Status yang bertahan saat layar diputar (PRD R10).
    private var start: LatLng? = null
    private var end: LatLng? = null
    private var mode = TravelMode.WALK
    private var pick = Pick.NONE
    private var methodExpanded = false

    private var routePoints: List<Point> = emptyList()

    init {
        restoreState(savedState)
        setupUi()
        if (graph == null) loadGraph()
        updateStatus()
        updateButtons()
        recompute(fitCamera = false)
    }

    // ---------- Status ----------

    private fun restoreState(state: Bundle?) {
        if (state == null) return
        if (state.containsKey(KEY_START_LAT)) start = LatLng(state.getDouble(KEY_START_LAT), state.getDouble(KEY_START_LON))
        if (state.containsKey(KEY_END_LAT)) end = LatLng(state.getDouble(KEY_END_LAT), state.getDouble(KEY_END_LON))
        mode = TravelMode.entries.getOrElse(state.getInt(KEY_MODE)) { TravelMode.WALK }
        pick = Pick.entries.getOrElse(state.getInt(KEY_PICK)) { Pick.NONE }
        methodExpanded = state.getBoolean(KEY_METHOD_EXPANDED)
    }

    fun saveState(out: Bundle) {
        start?.let { out.putDouble(KEY_START_LAT, it.latitude); out.putDouble(KEY_START_LON, it.longitude) }
        end?.let { out.putDouble(KEY_END_LAT, it.latitude); out.putDouble(KEY_END_LON, it.longitude) }
        out.putInt(KEY_MODE, mode.ordinal)
        out.putInt(KEY_PICK, pick.ordinal)
        out.putBoolean(KEY_METHOD_EXPANDED, methodExpanded)
    }

    fun destroy() {
        destroyed = true
        main.removeCallbacksAndMessages(null)
    }

    // ---------- Antarmuka ----------

    private fun setupUi() {
        binding.modeGroup.check(
            when (mode) {
                TravelMode.WALK -> R.id.modeWalk
                TravelMode.MOTOR -> R.id.modeMotor
                TravelMode.CAR -> R.id.modeCar
            }
        )
        binding.modeGroup.setOnCheckedChangeListener { _, checkedId ->
            mode = when (checkedId) {
                R.id.modeMotor -> TravelMode.MOTOR
                R.id.modeCar -> TravelMode.CAR
                else -> TravelMode.WALK
            }
            recompute(fitCamera = true)
        }
        binding.pickStartButton.setOnClickListener { togglePick(Pick.START) }
        binding.pickEndButton.setOnClickListener { togglePick(Pick.END) }
        binding.swapButton.setOnClickListener {
            val a = start
            start = end
            end = a
            updateMarkers()
            recompute(fitCamera = true)
        }
        binding.clearButton.setOnClickListener {
            start = null
            end = null
            pick = Pick.NONE
            updateMarkers()
            updateButtons()
            updateStatus()
            recompute(fitCamera = false)
        }
        binding.methodToggle.setOnClickListener {
            methodExpanded = !methodExpanded
            applyMethodExpanded()
        }
        applyMethodExpanded()
    }

    private fun togglePick(target: Pick) {
        pick = if (pick == target) Pick.NONE else target
        if (pick != Pick.NONE) onPickStarted()
        updateButtons()
        updateStatus()
    }

    /** Membatalkan pemilihan titik; dipanggil saat mode "Cek koordinat" diaktifkan. */
    fun cancelPick() {
        if (pick == Pick.NONE) return
        pick = Pick.NONE
        updateButtons()
        updateStatus()
    }

    private fun applyMethodExpanded() {
        binding.methodBody.visibility = if (methodExpanded) View.VISIBLE else View.GONE
        binding.methodToggle.setText(if (methodExpanded) R.string.method_title_expanded else R.string.method_title_collapsed)
    }

    /**
     * Perbandingan jarak garis lurus A ke B (PRD G4). Ellipsoid adalah acuan; Mercator mentah
     * hanya dipakai di sini sebagai pembanding, tidak untuk jarak rute.
     */
    private fun updateMethodSection() {
        val a = start
        val b = end
        if (a == null || b == null || binding.routeCard.visibility != View.VISIBLE) {
            binding.methodSection.visibility = View.GONE
            return
        }
        val ellipsoid = Geodesic.vincenty(a.latitude, a.longitude, b.latitude, b.longitude)
        val haversine = Geo.haversine(a.latitude, a.longitude, b.latitude, b.longitude)
        val mercator = WebMercator.rawDistance(a.latitude, a.longitude, b.latitude, b.longitude)
        fun row(res: Int, meters: Double): String {
            val text = activity.getString(res, formatMeters(meters))
            // Bila ellipsoid tidak tersedia, selisih persen disembunyikan.
            if (ellipsoid == null || ellipsoid == 0.0) return text
            return text + String.format(ID_LOCALE, " (%+.2f%%)", (meters / ellipsoid - 1) * 100)
        }
        binding.methodEllipsoid.text = activity.getString(
            R.string.method_ellipsoid,
            ellipsoid?.let { formatMeters(it) } ?: activity.getString(R.string.method_unavailable),
        )
        binding.methodHaversine.text = row(R.string.method_haversine, haversine)
        binding.methodMercator.text = row(R.string.method_mercator, mercator)
        binding.methodSection.visibility = View.VISIBLE
    }

    private fun updateButtons() {
        val ready = graph != null
        for (button in listOf(binding.pickStartButton, binding.pickEndButton, binding.swapButton, binding.clearButton)) {
            button.isEnabled = ready
        }
        styleToggle(binding.pickStartButton, pick == Pick.START, START_COLOR)
        styleToggle(binding.pickEndButton, pick == Pick.END, END_COLOR)
    }

    private fun styleToggle(button: MaterialButton, active: Boolean, color: Int) {
        button.backgroundTintList = ColorStateList.valueOf(if (active) color else Color.TRANSPARENT)
        button.setTextColor(if (active) Color.WHITE else color)
        button.strokeColor = ColorStateList.valueOf(color)
    }

    private fun updateStatus() {
        binding.routeStatus.text = when {
            loadFailed -> activity.getString(R.string.route_status_failed)
            graph == null -> activity.getString(R.string.route_status_loading)
            pick == Pick.START -> activity.getString(R.string.route_status_pick_start)
            pick == Pick.END -> activity.getString(R.string.route_status_pick_end)
            else -> activity.getString(
                R.string.route_status_ready,
                String.format(ID_LOCALE, "%.1f", cachedLoadMs / 1000.0),
            )
        }
    }

    // ---------- Peta ----------

    fun attachMap(m: MapLibreMap) {
        map = m
        m.addOnMapClickListener { latLng -> onMapTap(latLng) }
    }

    private fun onMapTap(latLng: LatLng): Boolean {
        if (pick == Pick.NONE || graph == null) return false
        if (pick == Pick.START) start = latLng else end = latLng
        pick = Pick.NONE
        updateButtons()
        updateStatus()
        updateMarkers()
        recompute(fitCamera = true)
        return true
    }

    /** Menambah sumber dan layer rute setelah style dimuat. Layer `rute` di atas `gedung`. */
    fun onStyleLoaded(s: Style) {
        style = s
        s.addSource(GeoJsonSource(SOURCE_ROUTE))
        s.addSource(GeoJsonSource(SOURCE_START))
        s.addSource(GeoJsonSource(SOURCE_END))

        val casing = LineLayer(LAYER_ROUTE_CASING, SOURCE_ROUTE).apply {
            setProperties(
                PropertyFactory.lineColor("#ffffff"),
                PropertyFactory.lineWidth(9f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            )
        }
        val line = LineLayer(LAYER_ROUTE, SOURCE_ROUTE).apply {
            setProperties(
                PropertyFactory.lineColor("#7c3aed"),
                PropertyFactory.lineWidth(5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            )
        }
        s.addLayerAbove(casing, LAYER_BUILDINGS)
        s.addLayerAbove(line, LAYER_ROUTE_CASING)
        s.addLayerAbove(markerLayer(LAYER_START, SOURCE_START, "#16a34a"), LAYER_ROUTE)
        s.addLayerAbove(markerLayer(LAYER_END, SOURCE_END, "#dc2626"), LAYER_START)

        updateMarkers()
        drawRoute()
    }

    private fun markerLayer(id: String, source: String, color: String) = CircleLayer(id, source).apply {
        setProperties(
            PropertyFactory.circleRadius(8f),
            PropertyFactory.circleColor(color),
            PropertyFactory.circleStrokeColor("#ffffff"),
            PropertyFactory.circleStrokeWidth(2f),
        )
    }

    private fun updateMarkers() {
        val s = style ?: return
        s.getSourceAs<GeoJsonSource>(SOURCE_START)?.setGeoJson(pointCollection(start))
        s.getSourceAs<GeoJsonSource>(SOURCE_END)?.setGeoJson(pointCollection(end))
    }

    private fun pointCollection(p: LatLng?): FeatureCollection =
        if (p == null) {
            FeatureCollection.fromFeatures(emptyList<Feature>())
        } else {
            FeatureCollection.fromFeatures(listOf(Feature.fromGeometry(Point.fromLngLat(p.longitude, p.latitude))))
        }

    private fun drawRoute() {
        val s = style ?: return
        val collection = if (routePoints.size >= 2) {
            FeatureCollection.fromFeatures(listOf(Feature.fromGeometry(LineString.fromLngLats(routePoints))))
        } else {
            FeatureCollection.fromFeatures(emptyList<Feature>())
        }
        s.getSourceAs<GeoJsonSource>(SOURCE_ROUTE)?.setGeoJson(collection)
    }

    private fun fitCameraToRoute() {
        val m = map ?: return
        if (routePoints.size < 2) return
        val builder = LatLngBounds.Builder()
        for (p in routePoints) builder.include(CoordFormat.toLatLng(p.coordinates()))
        val padding = (ROUTE_PADDING_DP * activity.resources.displayMetrics.density).toInt()
        // Jarak tepi 80 dp (PRD R3), ditambah area yang tertutup panel (atas) dan kartu hasil (bawah).
        var top = padding + binding.panel.bottom
        var bottom = padding + (binding.uiLayer.height - binding.routeCard.top).coerceAtLeast(0)
        // Layar terlalu pendek (mis. mendatar): kembali ke jarak tepi seragam.
        if (top + bottom > binding.mapView.height * 0.7) {
            top = padding
            bottom = padding
        }
        runCatching {
            m.animateCamera(
                CameraUpdateFactory.newLatLngBounds(builder.build(), padding, top, padding, bottom),
                FIT_DURATION_MS,
            )
        }
    }

    // ---------- Graf dan rute ----------

    private fun loadGraph() {
        val assets: AssetManager = activity.applicationContext.assets
        executor.execute {
            val loaded = cachedGraph ?: try {
                val t0 = SystemClock.elapsedRealtime()
                val g = assets.open(GRAPH_ASSET).use { GraphLoader.load(it) }
                cachedLoadMs = SystemClock.elapsedRealtime() - t0
                cachedGraph = g
                g
            } catch (e: Exception) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
            main.post {
                if (destroyed) return@post
                if (loaded == null) {
                    loadFailed = true
                } else {
                    graph = loaded
                }
                updateButtons()
                updateStatus()
                recompute(fitCamera = true)
            }
        }
    }

    private fun recompute(fitCamera: Boolean) {
        val gen = ++generation
        val a = start
        val b = end
        if (a == null && b == null) {
            show(null, 0, fitCamera)
            return
        }
        val g = graph
        if (g == null) {
            if (!loadFailed) show(Outcome.Message(activity.getString(R.string.route_not_ready)), 0, fitCamera)
            return
        }
        val m = mode
        val strings = MessageStrings.from(activity, m)
        executor.execute {
            val t0 = SystemClock.elapsedRealtime()
            val outcome = compute(g, a, b, m, strings)
            val elapsed = SystemClock.elapsedRealtime() - t0
            main.post {
                if (!destroyed && gen == generation) show(outcome, elapsed, fitCamera)
            }
        }
    }

    /** Teks pesan disiapkan di thread UI agar thread latar tidak menyentuh Activity. */
    private class MessageStrings(
        val startLabel: String,
        val endLabel: String,
        val outOfArea: String,
        val tooFar: String,
        val samePoint: String,
        val notConnected: String,
        val needStart: String,
        val needEnd: String,
        val modeName: String,
    ) {
        companion object {
            fun from(a: AppCompatActivity, mode: TravelMode): MessageStrings {
                val modeName = a.getString(modeNameRes(mode))
                return MessageStrings(
                    startLabel = a.getString(R.string.route_point_start),
                    endLabel = a.getString(R.string.route_point_end),
                    outOfArea = a.getString(R.string.route_out_of_area),
                    tooFar = a.getString(R.string.route_too_far),
                    samePoint = a.getString(R.string.route_same_point),
                    notConnected = a.getString(R.string.route_not_connected, modeName.lowercase(ID_LOCALE)),
                    needStart = a.getString(R.string.route_need_start),
                    needEnd = a.getString(R.string.route_need_end),
                    modeName = modeName,
                )
            }
        }
    }

    private fun compute(g: Graph, a: LatLng?, b: LatLng?, m: TravelMode, s: MessageStrings): Outcome {
        fun snapError(result: SnapResult, label: String): Outcome? = when (result) {
            is SnapResult.OutOfArea -> Outcome.Message(String.format(s.outOfArea, label))
            is SnapResult.TooFar -> Outcome.Message(String.format(s.tooFar, label, s.modeName.lowercase(ID_LOCALE)))
            is SnapResult.Snapped -> null
        }

        val snapA = a?.let { g.snap(it.latitude, it.longitude, m) }
        val snapB = b?.let { g.snap(it.latitude, it.longitude, m) }
        snapA?.let { r -> snapError(r, s.startLabel)?.let { return it } }
        snapB?.let { r -> snapError(r, s.endLabel)?.let { return it } }
        if (snapA == null) return Outcome.Message(s.needStart)
        if (snapB == null) return Outcome.Message(s.needEnd)

        val from = (snapA as SnapResult.Snapped).node
        val to = (snapB as SnapResult.Snapped).node
        if (from == to) return Outcome.Message(s.samePoint)

        return when (val r = Router(g).route(from, to, m)) {
            is RouteResult.NotConnected -> Outcome.Message(s.notConnected)
            is RouteResult.Found -> Outcome.Route(
                points = r.nodes.map { Point.fromLngLat(g.lon[it], g.lat[it]) },
                distanceM = r.distanceM,
                // Garis lurus antara node awal dan tujuan, sehingga jarak rute tidak pernah lebih kecil (R4).
                straightM = g.distance(from, to),
                durationS = r.durationS,
                mode = m,
            )
        }
    }

    private fun show(outcome: Outcome?, elapsedMs: Long, fitCamera: Boolean) {
        when (outcome) {
            null -> {
                routePoints = emptyList()
                binding.routeCard.visibility = View.GONE
            }
            is Outcome.Message -> {
                routePoints = emptyList()
                binding.routeMessage.text = outcome.text
                binding.routeMessage.visibility = View.VISIBLE
                binding.routeDetails.visibility = View.GONE
                binding.routeCard.visibility = View.VISIBLE
            }
            is Outcome.Route -> {
                routePoints = outcome.points
                binding.routeMessage.visibility = View.GONE
                binding.routeDetails.visibility = View.VISIBLE
                binding.routeDistance.text = activity.getString(R.string.route_distance, formatDistance(outcome.distanceM))
                binding.routeStraight.text = activity.getString(R.string.route_straight, formatDistance(outcome.straightM))
                binding.routeDuration.text = activity.getString(R.string.route_duration, formatDuration(outcome.durationS))
                binding.routeMode.text = activity.getString(R.string.route_mode, activity.getString(modeNameRes(outcome.mode)))
                binding.routeTiming.text = activity.getString(R.string.route_timing, elapsedMs.toInt())
                binding.routeCard.visibility = View.VISIBLE
            }
        }
        updateMethodSection()
        drawRoute()
        if (fitCamera && outcome is Outcome.Route) {
            onRouteShown()
            // Tunggu tata letak selesai supaya tinggi kartu hasil sudah diketahui.
            binding.uiLayer.doOnPreDraw { if (!destroyed) fitCameraToRoute() }
        }
    }

    // ---------- Format ----------

    /** Meter dengan dua desimal, supaya selisih kecil antar-metode terlihat. */
    private fun formatMeters(meters: Double): String = String.format(ID_LOCALE, "%,.2f m", meters)

    private fun formatDistance(meters: Double): String =
        if (meters < 1000) {
            "${meters.roundToInt()} m"
        } else {
            String.format(ID_LOCALE, "%.2f km", meters / 1000.0)
        }

    private fun formatDuration(seconds: Double): String {
        if (seconds < 60) return activity.getString(R.string.duration_under_minute)
        val minutes = (seconds / 60.0).roundToInt()
        return if (minutes < 60) {
            activity.getString(R.string.duration_minutes, minutes)
        } else {
            activity.getString(R.string.duration_hours, minutes / 60, minutes % 60)
        }
    }

    companion object {
        /** Graf disimpan selama proses hidup, jadi memutar layar tidak membangunnya ulang. */
        @Volatile private var cachedGraph: Graph? = null
        @Volatile private var cachedLoadMs: Long = 0

        /** Satu thread latar untuk memuat graf dan mencari rute. */
        private val executor: ExecutorService = Executors.newSingleThreadExecutor()

        private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")

        private const val GRAPH_ASSET = "jalan.geojson"
        private const val LAYER_BUILDINGS = "gedung"
        private const val LAYER_ROUTE = "rute"
        private const val LAYER_ROUTE_CASING = "rute-tepi"
        private const val LAYER_START = "titik-awal"
        private const val LAYER_END = "titik-tujuan"
        private const val SOURCE_ROUTE = "rute-sumber"
        private const val SOURCE_START = "titik-awal-sumber"
        private const val SOURCE_END = "titik-tujuan-sumber"

        private const val ROUTE_PADDING_DP = 80
        private const val FIT_DURATION_MS = 1000

        private val START_COLOR = Color.parseColor("#16A34A")
        private val END_COLOR = Color.parseColor("#DC2626")

        private const val KEY_START_LAT = "route_start_lat"
        private const val KEY_START_LON = "route_start_lon"
        private const val KEY_END_LAT = "route_end_lat"
        private const val KEY_END_LON = "route_end_lon"
        private const val KEY_MODE = "route_mode"
        private const val KEY_PICK = "route_pick"
        private const val KEY_METHOD_EXPANDED = "route_method_expanded"

        private fun modeNameRes(mode: TravelMode): Int = when (mode) {
            TravelMode.WALK -> R.string.mode_walk
            TravelMode.MOTOR -> R.string.mode_motor
            TravelMode.CAR -> R.string.mode_car
        }
    }
}
