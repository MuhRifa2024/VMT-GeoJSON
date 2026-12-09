package com.muhrifa.vmt.routing

import android.util.JsonReader
import android.util.JsonToken
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Membaca `jalan.geojson` secara streaming dengan [JsonReader] (PRD R9): file tidak pernah
 * dibaca menjadi satu String, dan koordinat langsung masuk ke array primitif [GraphBuilder].
 */
object GraphLoader {

    fun load(input: InputStream): Graph {
        val builder = GraphBuilder()
        val buffer = CoordinateBuffer()
        JsonReader(BufferedReader(InputStreamReader(input, Charsets.UTF_8), 64 * 1024)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() == "features") readFeatures(reader, builder, buffer) else reader.skipValue()
            }
            reader.endObject()
        }
        return builder.build()
    }

    private fun readFeatures(reader: JsonReader, builder: GraphBuilder, buffer: CoordinateBuffer) {
        reader.beginArray()
        while (reader.hasNext()) {
            buffer.clear()
            var highway: String? = null
            var oneway: String? = null
            var access: String? = null
            var isLineString = false

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "properties" -> {
                        if (reader.peek() == JsonToken.NULL) {
                            reader.nextNull()
                        } else {
                            reader.beginObject()
                            while (reader.hasNext()) {
                                when (reader.nextName()) {
                                    "highway" -> highway = readString(reader)
                                    "oneway" -> oneway = readString(reader)
                                    "access" -> access = readString(reader)
                                    else -> reader.skipValue()
                                }
                            }
                            reader.endObject()
                        }
                    }
                    "geometry" -> isLineString = readGeometry(reader, buffer)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            if (isLineString && buffer.size >= 2) {
                builder.addWay(buffer.lats, buffer.lons, buffer.size, highway, oneway, access)
            }
        }
        reader.endArray()
    }

    /** Membaca objek geometri; mengembalikan true bila LineString. Koordinat masuk ke [buffer]. */
    private fun readGeometry(reader: JsonReader, buffer: CoordinateBuffer): Boolean {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return false
        }
        var type: String? = null
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "type" -> type = readString(reader)
                "coordinates" -> readPositions(reader, buffer)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return type == "LineString"
    }

    /** Membaca larik posisi [[lon, lat], ...]. Bentuk lain (mis. MultiLineString) diabaikan. */
    private fun readPositions(reader: JsonReader, buffer: CoordinateBuffer) {
        reader.beginArray()
        while (reader.hasNext()) {
            reader.beginArray()
            if (reader.peek() != JsonToken.NUMBER) {
                // Bukan LineString: lewati sisa larik ini.
                while (reader.hasNext()) reader.skipValue()
                reader.endArray()
                buffer.clear()
                continue
            }
            val lon = reader.nextDouble()
            val lat = reader.nextDouble()
            while (reader.hasNext()) reader.skipValue() // ketinggian, bila ada
            reader.endArray()
            buffer.add(lat, lon)
        }
        reader.endArray()
    }

    private fun readString(reader: JsonReader): String? = when (reader.peek()) {
        JsonToken.STRING, JsonToken.NUMBER -> reader.nextString()
        JsonToken.BOOLEAN -> reader.nextBoolean().toString()
        JsonToken.NULL -> { reader.nextNull(); null }
        else -> { reader.skipValue(); null }
    }

    /** Penampung koordinat satu fitur, dipakai ulang antar fitur. */
    private class CoordinateBuffer {
        var lats = DoubleArray(256)
        var lons = DoubleArray(256)
        var size = 0

        fun clear() { size = 0 }

        fun add(lat: Double, lon: Double) {
            if (size == lats.size) {
                lats = lats.copyOf(size * 2)
                lons = lons.copyOf(size * 2)
            }
            lats[size] = lat
            lons[size] = lon
            size++
        }
    }
}
