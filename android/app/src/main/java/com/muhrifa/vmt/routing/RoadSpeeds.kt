package com.muhrifa.vmt.routing

// Kotlin murni: tanpa import android.* agar bisa dites unit (PRD R11).

/** Moda perjalanan. */
enum class TravelMode { WALK, MOTOR, CAR }

/**
 * Kelas jalan dari tag `highway` beserta kecepatan asumsi (km/jam) per moda.
 * `null` berarti ruas tidak boleh dilalui moda itu. Nilai dari tabel PRD bagian 8.
 */
enum class RoadClass(val walkKmh: Double?, val motorKmh: Double?, val carKmh: Double?) {
    MOTORWAY(null, null, 40.0),
    TRUNK(5.0, 35.0, 30.0),
    PRIMARY(5.0, 30.0, 25.0),
    SECONDARY(5.0, 28.0, 22.0),
    TERTIARY(5.0, 25.0, 20.0),
    UNCLASSIFIED(5.0, 22.0, 18.0),
    RESIDENTIAL(5.0, 20.0, 15.0),
    LOCAL(5.0, 12.0, 10.0), // living_street, service
    PATH(5.0, null, null), // pedestrian, footway, path, corridor, cycleway
    STEPS(3.0, null, null),
    TRACK(4.0, null, null),
}

/** Kelompok nilai tag `access`. */
enum class AccessClass { NORMAL, PRIVATE, RESTRICTED, NO }

object RoadSpeeds {

    /** Kelas jalan untuk nilai `highway`; `null` bila tidak boleh dilalui moda apa pun. */
    fun roadClassOf(highway: String?): RoadClass? = when (highway) {
        "motorway", "motorway_link" -> RoadClass.MOTORWAY
        "trunk", "trunk_link" -> RoadClass.TRUNK
        "primary", "primary_link" -> RoadClass.PRIMARY
        "secondary", "secondary_link" -> RoadClass.SECONDARY
        "tertiary", "tertiary_link" -> RoadClass.TERTIARY
        "unclassified" -> RoadClass.UNCLASSIFIED
        "residential" -> RoadClass.RESIDENTIAL
        "living_street", "service" -> RoadClass.LOCAL
        "pedestrian", "footway", "path", "corridor", "cycleway" -> RoadClass.PATH
        "steps" -> RoadClass.STEPS
        "track" -> RoadClass.TRACK
        else -> null // construction dan nilai yang tidak ada di tabel
    }

    fun accessClassOf(access: String?): AccessClass = when (access) {
        "no" -> AccessClass.NO
        "private" -> AccessClass.PRIVATE
        "destination", "customers", "permit" -> AccessClass.RESTRICTED
        else -> AccessClass.NORMAL
    }

    /** Kecepatan (km/jam) kelas jalan untuk moda; `null` bila tidak boleh dilalui. */
    fun speedKmh(roadClass: RoadClass, mode: TravelMode): Double? = when (mode) {
        TravelMode.WALK -> roadClass.walkKmh
        TravelMode.MOTOR -> roadClass.motorKmh
        TravelMode.CAR -> roadClass.carKmh
    }

    /** Pengali biaya karena akses; `null` bila tidak boleh dilalui. */
    fun accessMultiplier(access: AccessClass, mode: TravelMode): Double? = when (access) {
        AccessClass.NO -> null
        AccessClass.PRIVATE -> if (mode == TravelMode.WALK) 1.0 else 3.0
        AccessClass.RESTRICTED -> if (mode == TravelMode.WALK) 1.0 else 1.5
        AccessClass.NORMAL -> 1.0
    }

    /**
     * Apakah ruas searah (hanya searah urutan koordinat) untuk kendaraan.
     * `yes` searah; kosong dianggap searah hanya untuk motorway dan motorway_link;
     * `no`, `alternating`, dan nilai lain dua arah (PRD R5).
     */
    fun isOneway(oneway: String?, highway: String?): Boolean = when {
        oneway == "yes" -> true
        oneway.isNullOrEmpty() -> highway == "motorway" || highway == "motorway_link"
        else -> false
    }
}
