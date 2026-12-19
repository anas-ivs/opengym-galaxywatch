package com.anasivs.walasr.data

import android.content.ComponentName
import android.content.Context
import android.icu.util.IslamicCalendar
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Shared state and helpers for the setup screen and the complication data sources. */
object WalAsrData {
    val MALAYSIA: ZoneId = ZoneId.of("Asia/Kuala_Lumpur")
    private const val PREFS = "walasr"
    private const val DEFAULT_ZONE = "SGR01"   // Gombak, Hulu Langat (Bangi), Hulu Selangor, Petaling, Sepang

    fun zone(context: Context): Zones.Zone {
        val code = prefs(context).getString("zone", DEFAULT_ZONE) ?: DEFAULT_ZONE
        return Zones.byCode(context, code) ?: Zones.byCode(context, DEFAULT_ZONE)!!
    }

    fun setZone(context: Context, code: String, lat: Double? = null, lon: Double? = null, auto: Boolean) {
        prefs(context).edit().apply {
            putString("zone", code)
            putBoolean("auto", auto)
            if (lat != null && lon != null) { putFloat("lat", lat.toFloat()); putFloat("lon", lon.toFloat()) }
        }.apply()
        refreshComplications(context)
    }

    fun isAuto(context: Context) = prefs(context).getBoolean("auto", false)

    /** Last detected position, or the zone's reference point if the location was never read. */
    fun position(context: Context): Pair<Double, Double> {
        val p = prefs(context)
        if (p.contains("lat")) return p.getFloat("lat", 0f).toDouble() to p.getFloat("lon", 0f).toDouble()
        val z = zone(context); return z.lat to z.lon
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun today(): LocalDate = LocalDate.now(MALAYSIA)

    // ---------- Hijri (Umm al-Qura) ----------
    private val MONTHS = arrayOf("MUHARRAM", "SAFAR", "RABI I", "RABI II", "JUMADA I", "JUMADA II",
        "RAJAB", "SHABAN", "RAMADAN", "SHAWWAL", "DHUL QADA", "DHUL HIJJA")

    private fun hijri(date: LocalDate): IslamicCalendar {
        val cal = IslamicCalendar(android.icu.util.TimeZone.getTimeZone(MALAYSIA.id))
        cal.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        cal.timeInMillis = date.atTime(12, 0).atZone(MALAYSIA).toInstant().toEpochMilli()
        return cal
    }

    // Short Malay month codes so the watch-face slot fits (max "29 ZHJ 1448" = 11 chars)
    private val SHORT = arrayOf("MUH", "SAF", "RAW", "RAK", "JAW", "JAK", "REJ", "SYA", "RAM", "SYW", "ZKE", "ZHJ")

    /** Full form for the app screen, e.g. "9 RAJAB 1448" */
    fun hijriText(date: LocalDate = today()): String {
        val c = hijri(date)
        return "${c.get(IslamicCalendar.DAY_OF_MONTH)} ${MONTHS[c.get(IslamicCalendar.MONTH)]} ${c.get(IslamicCalendar.YEAR)}"
    }

    /** Compact form for the complication, fixed width so it sits on the LCD's unlit "88 888 8888", e.g. "09 REJ 1448" */
    fun hijriShort(date: LocalDate = today()): String {
        val c = hijri(date)
        return "%02d %s %d".format(c.get(IslamicCalendar.DAY_OF_MONTH), SHORT[c.get(IslamicCalendar.MONTH)], c.get(IslamicCalendar.YEAR))
    }

    /** Days until the next 9 Dhul Hijjah (Day of Arafah), Umm al-Qura; 0 on the day itself. */
    fun daysToHajj(from: LocalDate = today()): Int {
        var d = from
        repeat(400) {
            val c = hijri(d)
            if (c.get(IslamicCalendar.MONTH) == IslamicCalendar.DHU_AL_HIJJAH && c.get(IslamicCalendar.DAY_OF_MONTH) == 9) {
                return ChronoUnit.DAYS.between(from, d).toInt()
            }
            d = d.plusDays(1)
        }
        return -1
    }

    /** Hijri year of the next 9 Dhul Hijjah, e.g. 1448 */
    fun hajjYear(from: LocalDate = today()): Int {
        val d = daysToHajj(from)
        return hijri(from.plusDays(maxOf(d, 0).toLong())).get(IslamicCalendar.YEAR)
    }

    fun hijriOf(date: LocalDate): IslamicCalendar = hijri(date)

    fun hhmm(minutes: Int): String = "%02d:%02d".format((minutes / 60) % 24, minutes % 60)

    /** Ask the system to re-read every Wal-Asr complication (after the zone or location changes). */
    fun refreshComplications(context: Context) {
        for (cls in listOf(HijriDateService::class.java, NextPrayerService::class.java, HajjCountdownService::class.java, QiblaService::class.java)) {
            ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, cls)).requestUpdateAll()
        }
    }

}
