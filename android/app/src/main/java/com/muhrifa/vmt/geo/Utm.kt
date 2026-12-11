package com.muhrifa.vmt.geo

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/** Koordinat UTM pada ellipsoid WGS84. */
data class UtmCoord(val zone: Int, val south: Boolean, val easting: Double, val northing: Double)

/**
 * Transverse Mercator dengan deret Krüger orde n^6 (Karney 2011, "Transverse Mercator with an
 * accuracy of a few nanometers", persamaan 7, 9, 11a/b, 35). Zona khusus Norwegia dan Svalbard diabaikan.
 */
object Utm {
    const val MIN_LAT = -80.0
    const val MAX_LAT = 84.0
    private const val K0 = 0.9996
    private const val FALSE_EASTING = 500_000.0
    private const val FALSE_NORTHING_SOUTH = 10_000_000.0

    private val n = Wgs84.F / (2 - Wgs84.F)
    private val e = 2 * sqrt(n) / (1 + n)
    private val rectifyingRadius: Double
    private val alpha: DoubleArray

    init {
        val n2 = n * n
        val n3 = n2 * n
        val n4 = n3 * n
        val n5 = n4 * n
        val n6 = n5 * n
        rectifyingRadius = Wgs84.A / (1 + n) * (1 + n2 / 4 + n4 / 64 + n6 / 256)
        alpha = doubleArrayOf(
            n / 2 - 2 * n2 / 3 + 5 * n3 / 16 + 41 * n4 / 180 - 127 * n5 / 288 + 7891 * n6 / 37800,
            13 * n2 / 48 - 3 * n3 / 5 + 557 * n4 / 1440 + 281 * n5 / 630 - 1983433 * n6 / 1935360,
            61 * n3 / 240 - 103 * n4 / 140 + 15061 * n5 / 26880 + 167603 * n6 / 181440,
            49561 * n4 / 161280 - 179 * n5 / 168 + 6601661 * n6 / 7257600,
            34729 * n5 / 80640 - 3418889 * n6 / 1995840,
            212378941 * n6 / 319334400,
        )
    }

    /** Zona 1..60; bujur 180 masuk zona 60. */
    fun zone(lon: Double): Int = (floor((lon + 180) / 6).toInt() + 1).coerceIn(1, 60)

    fun centralMeridian(zone: Int): Double = (zone - 1) * 6.0 - 180 + 3

    /** Null bila lintang di luar -80..84 derajat (UTM tidak tersedia). */
    fun fromLatLon(lat: Double, lon: Double): UtmCoord? {
        if (lat < MIN_LAT || lat > MAX_LAT || lon.isNaN()) return null
        val zone = zone(lon)
        val phi = Math.toRadians(lat)
        val lambda = Math.toRadians(lon - centralMeridian(zone))

        val sinPhi = sin(phi)
        val t = sinh(atanh(sinPhi) - e * atanh(e * sinPhi))
        val xiP = atan2(t, cos(lambda))
        val etaP = atanh(sin(lambda) / sqrt(1 + t * t))

        var xi = xiP
        var eta = etaP
        for (j in 1..6) {
            val a = alpha[j - 1]
            xi += a * sin(2 * j * xiP) * cosh(2 * j * etaP)
            eta += a * cos(2 * j * xiP) * sinh(2 * j * etaP)
        }
        val south = lat < 0
        return UtmCoord(
            zone = zone,
            south = south,
            easting = FALSE_EASTING + K0 * rectifyingRadius * eta,
            northing = K0 * rectifyingRadius * xi + if (south) FALSE_NORTHING_SOUTH else 0.0,
        )
    }

    private fun atanh(x: Double): Double = 0.5 * kotlin.math.ln((1 + x) / (1 - x))
}
