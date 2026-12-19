package com.anasivs.walasr.data

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * JAKIM-style prayer times, calculated offline.
 *
 * This is a port of the model in tools/jakim/fit_zones.py, which was calibrated per zone against
 * JAKIM e-Solat history: standard solar equations (Fajr and Isha at 18 degrees below the horizon,
 * Shafi'i Asr, sunrise/sunset at 0.833 degrees), the zone's fitted reference latitude and centroid
 * longitude, and a fitted per-prayer offset in minutes, rounded to the nearest minute.
 * Keep the two in step: the offsets only make sense with these exact equations.
 */
object PrayerCalc {
    enum class Prayer(val short: String) { FAJR("SUB"), SYURUK("SYU"), DHUHR("ZOH"), ASR("ASR"), MAGHRIB("MAG"), ISHA("ISY") }

    /** Minutes after local midnight (Malaysia, UTC+8) for each prayer on [date] in [zone]. */
    fun times(date: LocalDate, zone: Zones.Zone): Map<Prayer, Int> {
        val j = julianDay(date.year, date.monthValue, date.dayOfMonth) - 101.7 / 360 + 0.5
        val (decl, eqt) = sun(j)
        val phi = Math.toRadians(zone.lat)
        val dhuhr = (12 + 8 - zone.lon / 15 - eqt) * 60
        fun t(alt: Double): Double {
            val c = (-sin(Math.toRadians(alt)) - sin(decl) * sin(phi)) / (cos(decl) * cos(phi))
            return Math.toDegrees(acos(c.coerceIn(-1.0, 1.0))) / 15 * 60
        }
        val asrAlt = -Math.toDegrees(atan(1 / (1 + tan(abs(phi - decl)))))
        val raw = mapOf(
            Prayer.FAJR to dhuhr - t(18.0),
            Prayer.SYURUK to dhuhr - t(0.833),
            Prayer.DHUHR to dhuhr,
            Prayer.ASR to dhuhr + t(asrAlt),
            Prayer.MAGHRIB to dhuhr + t(0.833),
            Prayer.ISHA to dhuhr + t(18.0),
        )
        return raw.mapValues { (p, m) -> (m + zone.offset(p)).roundToInt() }
    }

    private fun julianDay(year: Int, month: Int, day: Int): Double {
        var y = year; var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = y / 100
        val b = 2 - a + a / 4
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /** Solar declination (radians) and equation of time (hours). */
    private fun sun(j: Double): Pair<Double, Double> {
        val d = j - 2451545.0
        val g = Math.toRadians(mod(357.529 + 0.98560028 * d, 360.0))
        val q = mod(280.459 + 0.98564736 * d, 360.0)
        val l = Math.toRadians(mod(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360.0))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val ra = mod(Math.toDegrees(atan2(cos(e) * sin(l), cos(l))) / 15, 24.0)
        val eqt = mod(q / 15 - ra + 12, 24.0) - 12
        return asin(sin(e) * sin(l)) to eqt
    }

    private fun mod(a: Double, n: Double) = ((a % n) + n) % n

    /** Initial great-circle bearing from (lat, lon) to the Kaaba, degrees clockwise from true north. */
    fun qiblaBearing(lat: Double, lon: Double): Double {
        val kLat = Math.toRadians(21.4225); val kLon = Math.toRadians(39.8262)
        val p = Math.toRadians(lat); val dl = kLon - Math.toRadians(lon)
        val b = atan2(sin(dl) * cos(kLat), cos(p) * sin(kLat) - sin(p) * cos(kLat) * cos(dl))
        return mod(b * 180 / PI, 360.0)
    }
}
