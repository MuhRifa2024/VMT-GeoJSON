package com.muhrifa.vmt.geo

/** Ellipsoid WGS84, satu-satunya datum di aplikasi ini (PRD bagian 8). */
object Wgs84 {
    /** Sumbu panjang dalam meter. */
    const val A = 6_378_137.0

    /** Kepepatan. */
    const val F = 1.0 / 298.257223563

    /** Sumbu pendek dalam meter. */
    const val B = A * (1.0 - F)
}
