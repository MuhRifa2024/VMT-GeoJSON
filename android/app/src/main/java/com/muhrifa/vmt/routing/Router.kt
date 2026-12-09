package com.muhrifa.vmt.routing

// Kotlin murni: tanpa import android.* agar bisa dites unit (PRD R11).

/** Hasil pencarian rute. */
sealed class RouteResult {
    /**
     * Rute ditemukan. [nodes] berurutan dari awal ke tujuan. [distanceM] adalah panjang asli
     * (tanpa pengali), [durationS] = jumlah panjang ruas / kecepatan ruas untuk moda.
     */
    class Found(val nodes: IntArray, val distanceM: Double, val durationS: Double) : RouteResult()

    /** Awal dan tujuan berada di komponen jaringan yang berbeda untuk moda ini. */
    data object NotConnected : RouteResult()
}

/**
 * Pencarian rute A* (PRD R6): biaya ruas = panjang meter × pengali akses moda,
 * heuristik = jarak haversine ke tujuan (tidak pernah melebihi biaya sebenarnya karena pengali ≥ 1).
 */
class Router(private val graph: Graph) {

    fun route(from: Int, to: Int, mode: TravelMode): RouteResult {
        if (from == to) return RouteResult.Found(intArrayOf(from), 0.0, 0.0)

        val n = graph.nodeCount
        val g = DoubleArray(n) { Double.POSITIVE_INFINITY }
        val viaEntry = IntArray(n) { -1 } // entri ketetanggaan yang dipakai untuk mencapai node
        val viaNode = IntArray(n) { -1 }
        val closed = BooleanArray(n)
        val heap = MinHeap()

        g[from] = 0.0
        heap.push(from, graph.distance(from, to))

        while (heap.isNotEmpty()) {
            val node = heap.popNode()
            if (closed[node]) continue
            if (node == to) return buildResult(from, to, viaEntry, viaNode, mode)
            closed[node] = true

            for (i in graph.adjacencyStart(node) until graph.adjacencyEnd(node)) {
                val entry = graph.adjacencyEntry(i)
                val edge = entry ushr 1
                val forward = entry and 1 == 0
                if (!graph.isAllowed(edge, forward, mode)) continue
                val next = graph.targetOf(entry)
                if (closed[next]) continue
                val candidate = g[node] + graph.cost(edge, mode)
                if (candidate < g[next]) {
                    g[next] = candidate
                    viaEntry[next] = entry
                    viaNode[next] = node
                    heap.push(next, candidate + graph.distance(next, to))
                }
            }
        }
        return RouteResult.NotConnected
    }

    private fun buildResult(from: Int, to: Int, viaEntry: IntArray, viaNode: IntArray, mode: TravelMode): RouteResult {
        var count = 1
        var cursor = to
        while (cursor != from) { cursor = viaNode[cursor]; count++ }

        val nodes = IntArray(count)
        var distance = 0.0
        var duration = 0.0
        cursor = to
        var i = count - 1
        while (true) {
            nodes[i--] = cursor
            if (cursor == from) break
            val edge = viaEntry[cursor] ushr 1
            val length = graph.edgeLength(edge)
            distance += length
            duration += length / graph.speedMps(edge, mode)
            cursor = viaNode[cursor]
        }
        return RouteResult.Found(nodes, distance, duration)
    }

    /** Antrean prioritas biner berbasis array primitif (penghapusan malas). */
    private class MinHeap {
        private var nodes = IntArray(1024)
        private var keys = DoubleArray(1024)
        private var size = 0

        fun isNotEmpty() = size > 0

        fun push(node: Int, key: Double) {
            if (size == nodes.size) {
                nodes = nodes.copyOf(size * 2)
                keys = keys.copyOf(size * 2)
            }
            var i = size++
            while (i > 0) {
                val parent = (i - 1) / 2
                if (keys[parent] <= key) break
                nodes[i] = nodes[parent]; keys[i] = keys[parent]
                i = parent
            }
            nodes[i] = node; keys[i] = key
        }

        fun popNode(): Int {
            val top = nodes[0]
            size--
            if (size > 0) {
                val node = nodes[size]
                val key = keys[size]
                var i = 0
                while (true) {
                    val left = 2 * i + 1
                    if (left >= size) break
                    val right = left + 1
                    val child = if (right < size && keys[right] < keys[left]) right else left
                    if (keys[child] >= key) break
                    nodes[i] = nodes[child]; keys[i] = keys[child]
                    i = child
                }
                nodes[i] = node; keys[i] = key
            }
            return top
        }
    }
}
