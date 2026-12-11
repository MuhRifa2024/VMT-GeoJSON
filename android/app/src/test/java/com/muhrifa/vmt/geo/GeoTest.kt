package com.muhrifa.vmt.geo

import com.muhrifa.vmt.routing.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Nilai uji PRD bagian 8, dihitung dengan PROJ (pyproj). Jangan mengubah angka agar tes lolos. */
class GeoTest {
    private val latA = -6.8735
    private val lonA = 107.5762
    private val latB = -6.9147
    private val lonB = 107.6098
    private val latMonas = -6.1754
    private val lonMonas = 106.8272

    @Test fun webMercator() {
        assertEquals(11975327.81, WebMercator.x(lonA), 0.01)
        assertEquals(-766996.46, WebMercator.y(latA), 0.01)
    }

    @Test fun utm() {
        val u = Utm.fromLatLon(latA, lonA)!!
        assertEquals(48, u.zone)
        assertEquals(true, u.south)
        assertEquals(784713.70, u.easting, 0.05)
        assertEquals(9239468.81, u.northing, 0.05)
    }

    @Test fun zoneAndCentralMeridian() {
        assertEquals(48, Utm.zone(lonA))
        assertEquals(105.0, Utm.centralMeridian(48), 0.0)
    }

    @Test fun utmUnavailableOutsideRange() {
        assertNull(Utm.fromLatLon(-80.5, lonA))
        assertNull(Utm.fromLatLon(84.5, lonA))
        assertNull(CoordFormat.utm(85.0, lonA))
    }

    @Test fun dms() {
        assertEquals("6°52'24.6\" LS, 107°34'34.3\" BT", CoordFormat.dms(latA, lonA))
    }

    @Test fun dmsCarriesSixtySeconds() {
        // 59,96 detik dibulatkan ke 60,0 sehingga menit naik: 1°00'00.0".
        assertEquals("1°0'0.0\" LU, 1°0'0.0\" BT", CoordFormat.dms(0.99999, 0.99999))
    }

    @Test fun distanceAtoB() {
        assertEquals(5877.92, Geodesic.vincenty(latA, lonA, latB, lonB)!!, 0.05)
        assertEquals(5894.52, Geo.haversine(latA, lonA, latB, lonB), 0.05)
        assertEquals(5944.10, WebMercator.rawDistance(latA, lonA, latB, lonB), 0.05)
    }

    @Test fun distanceBandungToMonas() {
        assertEquals(113237.91, Geodesic.vincenty(latA, lonA, latMonas, lonMonas)!!, 0.1)
        assertEquals(113456.66, Geo.haversine(latA, lonA, latMonas, lonMonas), 0.1)
    }

    @Test fun haversineSymmetric() {
        assertEquals(Geo.haversine(latA, lonA, latB, lonB), Geo.haversine(latB, lonB, latA, lonA), 1e-9)
    }

    @Test fun distanceToSelfIsZero() {
        assertEquals(0.0, Geo.haversine(latA, lonA, latA, lonA), 0.0)
        assertEquals(0.0, Geodesic.vincenty(latA, lonA, latA, lonA)!!, 0.0)
    }

    @Test fun vincentyAntipodalFailsGracefully() {
        // Titik hampir berseberangan: Vincenty tidak konvergen dan mengembalikan null.
        assertNull(Geodesic.vincenty(0.0, 0.0, 0.5, 179.7))
    }

    @Test fun lonLatOrderToLatLng() {
        val p = CoordFormat.toLatLng(listOf(lonA, latA))
        assertEquals(latA, p.latitude, 0.0)
        assertEquals(lonA, p.longitude, 0.0)
    }
}
