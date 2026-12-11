package com.muhrifa.vmt.geo

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.tan

/** Web Mercator (EPSG:3857): bola berjari-jari 6.378.137 m. */
object WebMercator {
    const val R = 6_378_137.0
    const val MAX_LAT = 85.05112878

    fun x(lon: Double): Double = R * Math.toRadians(lon)

    fun y(lat: Double): Double {
        val phi = Math.toRadians(lat.coerceIn(-MAX_LAT, MAX_LAT))
        return R * ln(tan(PI / 4 + phi / 2))
    }

    /**
     * Jarak lurus antara dua titik di bidang Mercator. Hanya untuk baris perbandingan
     * "Metode jarak"; jarak ini membesar 1/cos(lintang) dan bukan jarak sebenarnya.
     */
    fun rawDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double =
        hypot(x(lon2) - x(lon1), y(lat2) - y(lat1))
}
