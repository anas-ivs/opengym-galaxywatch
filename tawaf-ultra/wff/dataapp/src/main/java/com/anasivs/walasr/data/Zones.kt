package com.anasivs.walasr.data

import android.content.Context
import org.json.JSONObject
import kotlin.math.hypot

/**
 * JAKIM prayer zones (assets/zones.json): fitted model parameters per zone and simplified zone
 * outlines, so the zone can be found from the watch's location without a network connection.
 */
object Zones {
    class Zone(
        val code: String,
        val name: String,
        val lat: Double,
        val lon: Double,
        private val offsets: Map<String, Double>,
        val maxErrorMinutes: Int,
        val rings: List<DoubleArray>,   // each ring: lon0, lat0, lon1, lat1, ...
    ) {
        fun offset(p: PrayerCalc.Prayer): Double = offsets[KEY.getValue(p)] ?: 0.0

        fun contains(lat: Double, lon: Double): Boolean = rings.any { inside(it, lon, lat) }

        private fun inside(r: DoubleArray, x: Double, y: Double): Boolean {
            var c = false
            var j = r.size - 2
            var i = 0
            while (i < r.size) {
                val xi = r[i]; val yi = r[i + 1]; val xj = r[j]; val yj = r[j + 1]
                if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c
                j = i; i += 2
            }
            return c
        }

        fun distanceTo(lat: Double, lon: Double): Double {
            var best = Double.MAX_VALUE
            for (r in rings) {
                var i = 0
                while (i < r.size) { best = minOf(best, hypot(r[i] - lon, r[i + 1] - lat)); i += 2 }
            }
            return if (best == Double.MAX_VALUE) hypot(this.lon - lon, this.lat - lat) else best
        }
    }

    private val KEY = mapOf(
        PrayerCalc.Prayer.FAJR to "fajr", PrayerCalc.Prayer.SYURUK to "syuruk", PrayerCalc.Prayer.DHUHR to "dhuhr",
        PrayerCalc.Prayer.ASR to "asr", PrayerCalc.Prayer.MAGHRIB to "maghrib", PrayerCalc.Prayer.ISHA to "isha",
    )

    @Volatile private var cache: List<Zone>? = null

    fun all(context: Context): List<Zone> = cache ?: load(context).also { cache = it }

    private fun load(context: Context): List<Zone> {
        val json = context.assets.open("zones.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(json).getJSONArray("zones")
        return (0 until arr.length()).map { i ->
            val z = arr.getJSONObject(i)
            val off = z.getJSONObject("offsets")
            val rings = z.getJSONArray("rings")
            Zone(
                code = z.getString("code"),
                name = z.getString("name"),
                lat = z.getDouble("lat"),
                lon = z.getDouble("lon"),
                offsets = off.keys().asSequence().associateWith { off.getDouble(it) },
                maxErrorMinutes = z.getInt("maxErr"),
                rings = (0 until rings.length()).map { r ->
                    val ring = rings.getJSONArray(r)
                    DoubleArray(ring.length() * 2) { k -> ring.getJSONArray(k / 2).getDouble(k % 2) }
                },
            )
        }
    }

    fun byCode(context: Context, code: String): Zone? = all(context).firstOrNull { it.code == code }

    /** Zone containing the point, or the nearest zone outline if the point is just outside all of them (e.g. at sea). */
    fun detect(context: Context, lat: Double, lon: Double): Zone {
        val zones = all(context)
        return zones.firstOrNull { it.contains(lat, lon) } ?: zones.filter { it.rings.isNotEmpty() }.minBy { it.distanceTo(lat, lon) }
    }
}
