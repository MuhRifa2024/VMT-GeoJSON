package com.muhrifa.vmt.routing

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tes unit Router dengan graf kecil buatan tangan (PRD R11 dan bagian 11 poin E).
 *
 * Titik-titik diletakkan di khatulistiwa dengan jarak 0,001 derajat. Di khatulistiwa,
 * 0,001 derajat (lintang maupun bujur) = 6.371.000 × 0,001 × π/180 ≈ 111,195 m.
 */
class RouterTest {

    private val step = 6_371_000.0 * 0.001 * Math.PI / 180.0 // ≈ 111,195 m

    private fun GraphBuilder.way(
        vararg points: Pair<Double, Double>,
        highway: String = "residential",
        oneway: String? = null,
        access: String? = null,
    ) {
        val lats = DoubleArray(points.size) { points[it].first }
        val lons = DoubleArray(points.size) { points[it].second }
        addWay(lats, lons, points.size, highway, oneway, access)
    }

    private fun node(graph: Graph, lat: Double, lon: Double): Int =
        (graph.snap(lat, lon, TravelMode.WALK) as SnapResult.Snapped).node

    private fun found(result: RouteResult): RouteResult.Found {
        assertTrue("Rute harus ditemukan, didapat $result", result is RouteResult.Found)
        return result as RouteResult.Found
    }

    @Test
    fun ruteTerpendekPadaGrafKecil() {
        // A(0,0) - B(0,0.001) - C(0.001,0.001): 2 langkah.
        // A - D(0.001,0) - E(0.002,0) - F(0.002,0.001) - C: 4 langkah.
        val g = GraphBuilder().apply {
            way(0.0 to 0.0, 0.0 to 0.001, 0.001 to 0.001)
            way(0.0 to 0.0, 0.001 to 0.0, 0.002 to 0.0, 0.002 to 0.001, 0.001 to 0.001)
        }.build()
        val a = node(g, 0.0, 0.0)
        val b = node(g, 0.0, 0.001)
        val c = node(g, 0.001, 0.001)

        val r = found(Router(g).route(a, c, TravelMode.WALK))
        assertArrayEquals(intArrayOf(a, b, c), r.nodes)
        // Dihitung tangan: 2 × 111,195 m = 222,39 m.
        assertEquals(2 * step, r.distanceM, 0.01)
        // Jalan kaki 5 km/jam = 1,3889 m/detik: 222,39 / 1,3889 = 160,1 detik.
        assertEquals(2 * step / (5.0 / 3.6), r.durationS, 0.01)
        // Jarak rute tidak lebih kecil dari garis lurus (≈ 157,25 m).
        assertTrue(r.distanceM >= g.distance(a, c))
    }

    @Test
    fun jalanSatuArahMemaksaMobilMemutarTetapiTidakPejalanKaki() {
        // A -> B satu arah (searah urutan koordinat); jalan memutar B - C - D - A dua arah.
        val g = GraphBuilder().apply {
            way(0.0 to 0.0, 0.0 to 0.001, oneway = "yes")
            way(0.0 to 0.001, 0.001 to 0.001, 0.001 to 0.0, 0.0 to 0.0)
        }.build()
        val a = node(g, 0.0, 0.0)
        val b = node(g, 0.0, 0.001)

        val walk = found(Router(g).route(b, a, TravelMode.WALK))
        assertEquals(step, walk.distanceM, 0.01)

        val car = found(Router(g).route(b, a, TravelMode.CAR))
        assertEquals(3 * step, car.distanceM, 0.01)

        // Searah dengan jalan satu arah, mobil boleh lewat langsung.
        val carForward = found(Router(g).route(a, b, TravelMode.CAR))
        assertEquals(step, carForward.distanceM, 0.01)
    }

    @Test
    fun footwayDanStepsHanyaUntukPejalanKaki() {
        for (highway in listOf("footway", "steps")) {
            // A - B langsung lewat footway/steps; jalan memutar A - C - D - B lewat residential.
            val g = GraphBuilder().apply {
                way(0.0 to 0.0, 0.0 to 0.001, highway = highway)
                way(0.0 to 0.0, 0.001 to 0.0, 0.001 to 0.001, 0.0 to 0.001)
            }.build()
            val a = node(g, 0.0, 0.0)
            val b = node(g, 0.0, 0.001)

            val walk = found(Router(g).route(a, b, TravelMode.WALK))
            assertEquals(highway, step, walk.distanceM, 0.01)

            for (mode in listOf(TravelMode.MOTOR, TravelMode.CAR)) {
                val r = found(Router(g).route(a, b, mode))
                assertEquals("$highway $mode", 3 * step, r.distanceM, 0.01)
            }
        }
    }

    @Test
    fun komponenBerbedaTidakTerhubung() {
        val g = GraphBuilder().apply {
            way(0.0 to 0.0, 0.0 to 0.001)
            way(0.01 to 0.01, 0.01 to 0.011)
        }.build()
        val a = node(g, 0.0, 0.0)
        val c = node(g, 0.01, 0.01)
        for (mode in TravelMode.entries) {
            assertSame(RouteResult.NotConnected, Router(g).route(a, c, mode))
        }
    }

    @Test
    fun titikLebihDari150MeterDitolak() {
        val g = GraphBuilder().apply {
            way(0.0 to 0.0, 0.0 to 0.001, 0.0 to 0.002, 0.0 to 0.003)
        }.build()

        // Ke node terdekat: √(1² + 0,5²) langkah ≈ 124 m: masih diterima.
        val near = g.snap(0.001, 0.0015, TravelMode.WALK)
        assertTrue(near is SnapResult.Snapped)
        // Ke node terdekat: √(1,3² + 0,5²) langkah ≈ 155 m: ditolak, padahal masih di dalam area data.
        assertSame(SnapResult.TooFar, g.snap(0.0013, 0.0005, TravelMode.WALK))
        // Jauh di luar kotak data.
        assertSame(SnapResult.OutOfArea, g.snap(1.0, 1.0, TravelMode.WALK))
    }

    @Test
    fun snapHanyaKeNodeYangBisaDilaluiModa() {
        // Hanya footway: mobil tidak punya node yang bisa dipakai.
        val g = GraphBuilder().apply {
            way(0.0 to 0.0, 0.0 to 0.001, highway = "footway")
        }.build()
        assertTrue(g.snap(0.0, 0.0, TravelMode.WALK) is SnapResult.Snapped)
        assertSame(SnapResult.TooFar, g.snap(0.0, 0.0, TravelMode.CAR))
    }

    @Test
    fun aksesPrivatMenaikkanBiayaKendaraan() {
        // A - B langsung lewat jalan privat (1 langkah, biaya mobil 3 langkah karena pengali 3);
        // jalan umum memutar sepanjang 2 langkah.
        val g = GraphBuilder().apply {
            way(0.0 to 0.0, 0.0 to 0.001, access = "private")
            way(0.0 to 0.0, 0.0005 to 0.0, 0.0005 to 0.001, 0.0 to 0.001)
        }.build()
        val a = node(g, 0.0, 0.0)
        val b = node(g, 0.0, 0.001)
        // Memutar = 0,5 + 1 + 0,5 = 2 langkah < 3 langkah biaya privat.
        val car = found(Router(g).route(a, b, TravelMode.CAR))
        assertEquals(2 * step, car.distanceM, 0.01)
        // Jalan kaki: pengali 1, jadi lewat jalan privat.
        val walk = found(Router(g).route(a, b, TravelMode.WALK))
        assertEquals(step, walk.distanceM, 0.01)
    }

    @Test
    fun titikSamaMenghasilkanJarakNol() {
        val g = GraphBuilder().apply { way(0.0 to 0.0, 0.0 to 0.001) }.build()
        val a = node(g, 0.0, 0.0)
        val r = found(Router(g).route(a, a, TravelMode.CAR))
        assertEquals(0.0, r.distanceM, 0.0)
    }
}
