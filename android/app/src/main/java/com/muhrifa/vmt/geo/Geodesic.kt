package com.muhrifa.vmt.geo

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Jarak geodesik pada ellipsoid WGS84 (Vincenty 1975, rumus inversi). */
object Geodesic {
    private const val MAX_ITERATIONS = 200
    private const val TOLERANCE = 1e-12

    /** Jarak dalam meter, atau null bila iterasi tidak konvergen (titik hampir berseberangan). */
    fun vincenty(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double? {
        val f = Wgs84.F
        val a = Wgs84.A
        val b = Wgs84.B
        val l = Math.toRadians(lon2 - lon1)
        val u1 = atan((1 - f) * tan(Math.toRadians(lat1)))
        val u2 = atan((1 - f) * tan(Math.toRadians(lat2)))
        val sinU1 = sin(u1)
        val cosU1 = cos(u1)
        val sinU2 = sin(u2)
        val cosU2 = cos(u2)

        var lambda = l
        var sinSigma: Double
        var cosSigma: Double
        var sigma: Double
        var cos2Alpha: Double
        var cos2SigmaM: Double
        var iteration = 0
        while (true) {
            val sinLambda = sin(lambda)
            val cosLambda = cos(lambda)
            val p = cosU2 * sinLambda
            val q = cosU1 * sinU2 - sinU1 * cosU2 * cosLambda
            sinSigma = sqrt(p * p + q * q)
            if (sinSigma == 0.0) return 0.0 // Titik berimpit.
            cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosLambda
            sigma = atan2(sinSigma, cosSigma)
            val sinAlpha = cosU1 * cosU2 * sinLambda / sinSigma
            cos2Alpha = 1 - sinAlpha * sinAlpha
            // Garis di ekuator: cos2Alpha = 0.
            cos2SigmaM = if (cos2Alpha != 0.0) cosSigma - 2 * sinU1 * sinU2 / cos2Alpha else 0.0
            val c = f / 16 * cos2Alpha * (4 + f * (4 - 3 * cos2Alpha))
            val previous = lambda
            lambda = l + (1 - c) * f * sinAlpha *
                (sigma + c * sinSigma * (cos2SigmaM + c * cosSigma * (-1 + 2 * cos2SigmaM * cos2SigmaM)))
            if (abs(lambda - previous) < TOLERANCE) break
            if (++iteration >= MAX_ITERATIONS) return null
        }

        val uSq = cos2Alpha * (a * a - b * b) / (b * b)
        val bigA = 1 + uSq / 16384 * (4096 + uSq * (-768 + uSq * (320 - 175 * uSq)))
        val bigB = uSq / 1024 * (256 + uSq * (-128 + uSq * (74 - 47 * uSq)))
        val deltaSigma = bigB * sinSigma * (
            cos2SigmaM + bigB / 4 * (
                cosSigma * (-1 + 2 * cos2SigmaM * cos2SigmaM) -
                    bigB / 6 * cos2SigmaM * (-3 + 4 * sinSigma * sinSigma) * (-3 + 4 * cos2SigmaM * cos2SigmaM)
                )
            )
        return b * bigA * (sigma - deltaSigma)
    }
}
