package com.muhrifa.vmt.geo

import org.maplibre.android.geometry.LatLng
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Format koordinat untuk tampilan. Angka memakai titik desimal agar mudah disalin. */
object CoordFormat {

    /**
     * Satu-satunya jalan dari urutan GeoJSON [lon, lat] ke LatLng(lat, lon) MapLibre (PRD G8).
     */
    fun toLatLng(lonLat: List<Double>): LatLng = LatLng(lonLat[1], lonLat[0])

    fun decimal(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.6f, %.6f", lat, lon)

    /** Contoh: 6°52'24.6" LS, 107°34'34.3" BT. */
    fun dms(lat: Double, lon: Double): String =
        "${dmsPart(lat, "LU", "LS")}, ${dmsPart(lon, "BT", "BB")}"

    fun mercator(lat: Double, lon: Double): String =
        String.format(Locale.US, "X %.2f m, Y %.2f m", WebMercator.x(lon), WebMercator.y(lat))

    /** Null bila UTM tidak tersedia untuk lintang ini. */
    fun utm(lat: Double, lon: Double): String? {
        val u = Utm.fromLatLon(lat, lon) ?: return null
        return String.format(
            Locale.US, "%d%s E %.2f m, N %.2f m",
            u.zone, if (u.south) "S" else "N", u.easting, u.northing,
        )
    }

    private fun dmsPart(value: Double, positive: String, negative: String): String {
        // Dihitung dalam sepersepuluh detik supaya 59,95" dibulatkan menjadi menit berikutnya, bukan 60,0".
        val tenths = (abs(value) * 36_000).roundToLong()
        val degrees = tenths / 36_000
        val minutes = tenths % 36_000 / 600
        val seconds = tenths % 600 / 10.0
        val hemisphere = if (value < 0) negative else positive
        return String.format(Locale.US, "%d°%d'%.1f\" %s", degrees, minutes, seconds, hemisphere)
    }
}
