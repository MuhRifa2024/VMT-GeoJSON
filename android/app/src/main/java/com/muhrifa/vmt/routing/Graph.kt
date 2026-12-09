package com.muhrifa.vmt.routing

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

// Kotlin murni: tanpa import android.* agar bisa dites unit (PRD R11).

object Geo {
    const val EARTH_RADIUS_M = 6_371_000.0

    /** Jarak haversine dalam meter. */
    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = (lat2 - lat1) * DEG
        val dLon = (lon2 - lon1) * DEG
        val a = sin(dLat / 2).let { it * it } +
            cos(lat1 * DEG) * cos(lat2 * DEG) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(a)))
    }

    private const val DEG = PI / 180.0
}

/** Hasil pemetaan titik ketukan ke node jalan terdekat (PRD R7). */
sealed class SnapResult {
    data class Snapped(val node: Int, val distanceM: Double) : SnapResult()
    /** Titik di luar kotak batas data jalan. */
    data object OutOfArea : SnapResult()
    /** Tidak ada node yang bisa dilalui moda dalam jarak maksimum. */
    data object TooFar : SnapResult()
}

/**
 * Graf jalan berbasis array primitif. Node = koordinat dibulatkan ke 7 desimal.
 * Setiap ruas disimpan sekali (arah urutan koordinat); daftar ketetanggaan (CSR) memuat
 * kedua arah, dikodekan sebagai `edge * 2 + arah` (0 = maju, 1 = mundur).
 */
class Graph internal constructor(
    val nodeCount: Int,
    val lat: DoubleArray,
    val lon: DoubleArray,
    val edgeCount: Int,
    private val edgeFrom: IntArray,
    private val edgeTo: IntArray,
    private val edgeLength: DoubleArray,
    private val edgeClass: ByteArray,
    private val edgeAccess: ByteArray,
    private val edgeOneway: BooleanArray,
    private val adjStart: IntArray,
    private val adjEntry: IntArray,
    private val cellKeys: LongArray,
    private val cellStart: IntArray,
    private val cellNodes: IntArray,
) {
    val minLat: Double
    val maxLat: Double
    val minLon: Double
    val maxLon: Double

    init {
        var a = Double.MAX_VALUE; var b = -Double.MAX_VALUE
        var c = Double.MAX_VALUE; var d = -Double.MAX_VALUE
        for (i in 0 until nodeCount) {
            if (lat[i] < a) a = lat[i]; if (lat[i] > b) b = lat[i]
            if (lon[i] < c) c = lon[i]; if (lon[i] > d) d = lon[i]
        }
        minLat = a; maxLat = b; minLon = c; maxLon = d
    }

    fun edgeLength(edge: Int): Double = edgeLength[edge]

    fun roadClass(edge: Int): RoadClass = ROAD_CLASSES[edgeClass[edge].toInt()]

    /** Mulai dan akhir rentang entri ketetanggaan untuk node. */
    internal fun adjacencyStart(node: Int): Int = adjStart[node]
    internal fun adjacencyEnd(node: Int): Int = adjStart[node + 1]
    internal fun adjacencyEntry(i: Int): Int = adjEntry[i]

    /** Node di ujung lain entri ketetanggaan. */
    internal fun targetOf(entry: Int): Int {
        val edge = entry ushr 1
        return if (entry and 1 == 0) edgeTo[edge] else edgeFrom[edge]
    }

    /** Apakah ruas boleh dilalui moda pada arah tertentu (maju = urutan koordinat). */
    fun isAllowed(edge: Int, forward: Boolean, mode: TravelMode): Boolean {
        if (RoadSpeeds.speedKmh(roadClass(edge), mode) == null) return false
        if (RoadSpeeds.accessMultiplier(ACCESS_CLASSES[edgeAccess[edge].toInt()], mode) == null) return false
        if (!forward && mode != TravelMode.WALK && edgeOneway[edge]) return false
        return true
    }

    /** Biaya ruas = panjang (m) × pengali akses moda. Panggil hanya bila [isAllowed]. */
    fun cost(edge: Int, mode: TravelMode): Double =
        edgeLength[edge] * RoadSpeeds.accessMultiplier(ACCESS_CLASSES[edgeAccess[edge].toInt()], mode)!!

    /** Kecepatan ruas (m/detik) untuk moda. Panggil hanya bila [isAllowed]. */
    fun speedMps(edge: Int, mode: TravelMode): Double =
        RoadSpeeds.speedKmh(roadClass(edge), mode)!! / 3.6

    /** Apakah node punya minimal satu ruas yang bisa dilalui moda (ke arah mana pun). */
    fun isUsable(node: Int, mode: TravelMode): Boolean {
        for (i in adjStart[node] until adjStart[node + 1]) {
            val entry = adjEntry[i]
            if (isAllowed(entry ushr 1, entry and 1 == 0, mode)) return true
        }
        return false
    }

    fun distance(a: Int, b: Int): Double = Geo.haversine(lat[a], lon[a], lat[b], lon[b])

    /**
     * Node terdekat yang bisa dilalui moda, memakai indeks grid sel [CELL_DEG] derajat.
     * Jarak maksimum [maxDistanceM] meter.
     */
    fun snap(latitude: Double, longitude: Double, mode: TravelMode, maxDistanceM: Double = MAX_SNAP_M): SnapResult {
        val margin = maxDistanceM / METERS_PER_DEG_LAT
        if (nodeCount == 0 ||
            latitude < minLat - margin || latitude > maxLat + margin ||
            longitude < minLon - margin || longitude > maxLon + margin
        ) return SnapResult.OutOfArea

        val cosLat = cos(latitude * PI / 180.0).coerceAtLeast(0.01)
        val rLat = ceil(maxDistanceM / METERS_PER_DEG_LAT / CELL_DEG).toInt()
        val rLon = ceil(maxDistanceM / (METERS_PER_DEG_LAT * cosLat) / CELL_DEG).toInt()
        val cLat = cellIndex(latitude)
        val cLon = cellIndex(longitude)

        var best = -1
        var bestDist = Double.MAX_VALUE
        for (dy in -rLat..rLat) {
            for (dx in -rLon..rLon) {
                val k = cellKeys.binarySearch(cellKey(cLat + dy, cLon + dx))
                if (k < 0) continue
                for (i in cellStart[k] until cellStart[k + 1]) {
                    val node = cellNodes[i]
                    val d = Geo.haversine(latitude, longitude, lat[node], lon[node])
                    if (d < bestDist && d <= maxDistanceM && isUsable(node, mode)) {
                        best = node
                        bestDist = d
                    }
                }
            }
        }
        return if (best < 0) SnapResult.TooFar else SnapResult.Snapped(best, bestDist)
    }

    companion object {
        const val MAX_SNAP_M = 150.0
        const val CELL_DEG = 0.001
        private const val METERS_PER_DEG_LAT = 111_320.0
        private val ROAD_CLASSES = RoadClass.entries.toTypedArray()
        private val ACCESS_CLASSES = AccessClass.entries.toTypedArray()

        internal fun cellIndex(degrees: Double): Int = floor(degrees / CELL_DEG).toInt()

        private const val LAT_CELL_OFFSET = 90_000
        private const val LON_CELL_OFFSET = 180_000
        internal const val LON_CELL_BITS = 19

        /**
         * Kunci sel: indeks lintang dan bujur (diberi offset agar selalu positif) digabung
         * dalam satu Long. Urutan kunci sama dengan urutan (lintang, bujur).
         */
        internal fun cellKey(latCell: Int, lonCell: Int): Long =
            ((latCell + LAT_CELL_OFFSET).toLong() shl LON_CELL_BITS) or (lonCell + LON_CELL_OFFSET).toLong()
    }
}

/**
 * Menyusun [Graph] dari LineString. Semua penyimpanan memakai array primitif yang tumbuh;
 * tidak ada satu objek per node (PRD bagian 4).
 */
class GraphBuilder {
    private var lat = DoubleArray(1024)
    private var lon = DoubleArray(1024)
    private var nodeCount = 0
    private val nodeIndex = LongIntMap()

    private var edgeFrom = IntArray(1024)
    private var edgeTo = IntArray(1024)
    private var edgeLength = DoubleArray(1024)
    private var edgeClass = ByteArray(1024)
    private var edgeAccess = ByteArray(1024)
    private var edgeOneway = BooleanArray(1024)
    private var edgeCount = 0

    /**
     * Menambah satu LineString. [lats] dan [lons] berisi [count] koordinat berurutan.
     * Ruas yang tidak bisa dilalui moda apa pun (highway tak dikenal, construction,
     * access=no) dilewati.
     */
    fun addWay(
        lats: DoubleArray,
        lons: DoubleArray,
        count: Int,
        highway: String?,
        oneway: String?,
        access: String?,
    ) {
        val roadClass = RoadSpeeds.roadClassOf(highway) ?: return
        val accessClass = RoadSpeeds.accessClassOf(access)
        if (accessClass == AccessClass.NO) return
        val isOneway = RoadSpeeds.isOneway(oneway, highway)

        var prev = nodeFor(lats[0], lons[0])
        for (i in 1 until count) {
            val next = nodeFor(lats[i], lons[i])
            if (next != prev) addEdge(prev, next, roadClass, accessClass, isOneway)
            prev = next
        }
    }

    private fun nodeFor(latitude: Double, longitude: Double): Int {
        val latE7 = (latitude * 1e7).roundToLong()
        val lonE7 = (longitude * 1e7).roundToLong()
        val key = (latE7 shl 32) or (lonE7 and 0xFFFF_FFFFL)
        val existing = nodeIndex.get(key)
        if (existing >= 0) return existing
        if (nodeCount == lat.size) {
            lat = lat.copyOf(lat.size * 2)
            lon = lon.copyOf(lon.size * 2)
        }
        lat[nodeCount] = latE7 / 1e7
        lon[nodeCount] = lonE7 / 1e7
        nodeIndex.put(key, nodeCount)
        return nodeCount++
    }

    private fun addEdge(from: Int, to: Int, roadClass: RoadClass, access: AccessClass, oneway: Boolean) {
        if (edgeCount == edgeFrom.size) {
            val n = edgeFrom.size * 2
            edgeFrom = edgeFrom.copyOf(n); edgeTo = edgeTo.copyOf(n)
            edgeLength = edgeLength.copyOf(n); edgeClass = edgeClass.copyOf(n)
            edgeAccess = edgeAccess.copyOf(n); edgeOneway = edgeOneway.copyOf(n)
        }
        edgeFrom[edgeCount] = from
        edgeTo[edgeCount] = to
        edgeLength[edgeCount] = Geo.haversine(lat[from], lon[from], lat[to], lon[to])
        edgeClass[edgeCount] = roadClass.ordinal.toByte()
        edgeAccess[edgeCount] = access.ordinal.toByte()
        edgeOneway[edgeCount] = oneway
        edgeCount++
    }

    fun build(): Graph {
        // Ketetanggaan CSR: setiap ruas muncul di kedua ujungnya.
        val adjStart = IntArray(nodeCount + 1)
        for (e in 0 until edgeCount) {
            adjStart[edgeFrom[e] + 1]++
            adjStart[edgeTo[e] + 1]++
        }
        for (i in 0 until nodeCount) adjStart[i + 1] += adjStart[i]
        val fill = adjStart.copyOf(nodeCount)
        val adjEntry = IntArray(edgeCount * 2)
        for (e in 0 until edgeCount) {
            adjEntry[fill[edgeFrom[e]]++] = e * 2 // maju: from -> to
            adjEntry[fill[edgeTo[e]]++] = e * 2 + 1 // mundur: to -> from
        }

        // Indeks grid: urutkan pasangan (sel, node) yang dikemas dalam satu Long.
        val packed = LongArray(nodeCount)
        for (n in 0 until nodeCount) {
            val cell = Graph.cellKey(Graph.cellIndex(lat[n]), Graph.cellIndex(lon[n]))
            packed[n] = (cell shl NODE_BITS) or n.toLong()
        }
        packed.sort()
        val cellNodes = IntArray(nodeCount)
        val keys = LongArray(nodeCount)
        val starts = IntArray(nodeCount + 1)
        var cells = 0
        for (i in 0 until nodeCount) {
            val cell = packed[i] ushr NODE_BITS
            cellNodes[i] = (packed[i] and NODE_MASK).toInt()
            if (cells == 0 || keys[cells - 1] != cell) {
                keys[cells] = cell
                starts[cells] = i
                cells++
            }
        }
        starts[cells] = nodeCount

        return Graph(
            nodeCount = nodeCount,
            lat = lat.copyOf(nodeCount),
            lon = lon.copyOf(nodeCount),
            edgeCount = edgeCount,
            edgeFrom = edgeFrom.copyOf(edgeCount),
            edgeTo = edgeTo.copyOf(edgeCount),
            edgeLength = edgeLength.copyOf(edgeCount),
            edgeClass = edgeClass.copyOf(edgeCount),
            edgeAccess = edgeAccess.copyOf(edgeCount),
            edgeOneway = edgeOneway.copyOf(edgeCount),
            adjStart = adjStart,
            adjEntry = adjEntry,
            cellKeys = keys.copyOf(cells),
            cellStart = starts.copyOf(cells + 1),
            cellNodes = cellNodes,
        )
    }

    private companion object {
        // Sel butuh 18 + 19 bit, node 24 bit (sampai 16 juta node): total 61 bit.
        const val NODE_BITS = 24
        const val NODE_MASK = (1L shl NODE_BITS) - 1
    }
}

/** Peta hash Long -> Int dengan pengalamatan terbuka, tanpa objek per entri. */
internal class LongIntMap(initialCapacity: Int = 1 shl 12) {
    private var keys = LongArray(initialCapacity)
    private var values = IntArray(initialCapacity) { -1 }
    private var used = BooleanArray(initialCapacity)
    private var size = 0

    /** Nilai untuk kunci, atau -1 bila tidak ada. */
    fun get(key: Long): Int {
        var i = slot(key, keys.size)
        while (used[i]) {
            if (keys[i] == key) return values[i]
            i = (i + 1) and (keys.size - 1)
        }
        return -1
    }

    fun put(key: Long, value: Int) {
        if ((size + 1) * 2 > keys.size) grow()
        var i = slot(key, keys.size)
        while (used[i]) {
            if (keys[i] == key) { values[i] = value; return }
            i = (i + 1) and (keys.size - 1)
        }
        used[i] = true; keys[i] = key; values[i] = value; size++
    }

    private fun grow() {
        val oldKeys = keys; val oldValues = values; val oldUsed = used
        keys = LongArray(oldKeys.size * 2)
        values = IntArray(oldKeys.size * 2) { -1 }
        used = BooleanArray(oldKeys.size * 2)
        size = 0
        for (i in oldKeys.indices) if (oldUsed[i]) put(oldKeys[i], oldValues[i])
    }

    private fun slot(key: Long, capacity: Int): Int {
        var h = key * -0x61c8864680b583ebL
        h = h xor (h ushr 29)
        return (h.toInt()) and (capacity - 1)
    }
}
