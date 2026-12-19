package com.anasivs.walasr.data

import android.content.Context
import android.icu.util.IslamicCalendar
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Countdowns for the watch face's pill: key Islamic dates (Umm al-Qura) plus one custom event.
 * Signed day counts: -N before the date, 0 on the day, +N after it.
 * Islamic dates count up for [COUNT_UP_DAYS] days after the date, then roll to next year's.
 */
object KeyDates {
    const val COUNT_UP_DAYS = 30
    const val CUSTOM_ID = "custom"

    /** month is ICU's 0-based Hijri month */
    data class KeyDate(val id: String, val name: String, val month: Int, val day: Int, val icon: Int)

    val ALL = listOf(
        KeyDate("muharram", "Awal Muharram", IslamicCalendar.MUHARRAM, 1, R.drawable.ic_crescent),
        KeyDate("maulid", "Maulidur Rasul", IslamicCalendar.RABI_1, 12, R.drawable.ic_dome),
        KeyDate("israk", "Israk Mikraj", IslamicCalendar.RAJAB, 27, R.drawable.ic_stars),
        KeyDate("nisfu", "Nisfu Syaaban", IslamicCalendar.SHABAN, 15, R.drawable.ic_halfmoon),
        KeyDate("ramadan", "1 Ramadan", IslamicCalendar.RAMADAN, 1, R.drawable.ic_bowl),
        KeyDate("nuzul", "Nuzul Quran", IslamicCalendar.RAMADAN, 17, R.drawable.ic_quran),
        KeyDate("syawal", "Hari Raya Aidilfitri", IslamicCalendar.SHAWWAL, 1, R.drawable.ic_ketupat),
        KeyDate("arafah", "Hari Arafah", IslamicCalendar.DHU_AL_HIJJAH, 9, R.drawable.ic_arafah),
        KeyDate("adha", "Hari Raya Aidiladha", IslamicCalendar.DHU_AL_HIJJAH, 10, R.drawable.ic_sheep),
    )
    private val DEFAULT = setOf("arafah", "ramadan")

    /** Icons offered for the custom event, in picker order. */
    val CUSTOM_ICONS = listOf(
        "flight" to R.drawable.ic_flight, "calendar" to R.drawable.ic_calendar, "star" to R.drawable.ic_star,
        "heart" to R.drawable.ic_heart, "home" to R.drawable.ic_home, "flag" to R.drawable.ic_flag,
    )

    /** One entry in the pill's rotation. */
    data class Countdown(val id: String, val name: String, val icon: Int, val days: (LocalDate) -> Int)

    private fun prefs(c: Context) = c.getSharedPreferences("walasr", Context.MODE_PRIVATE)
    private fun ids(c: Context) = prefs(c).getStringSet("countdowns", DEFAULT) ?: DEFAULT

    // ---------- custom event ----------
    data class Custom(val name: String, val date: LocalDate, val iconKey: String) {
        val icon: Int get() = CUSTOM_ICONS.firstOrNull { it.first == iconKey }?.second ?: R.drawable.ic_flight
    }

    fun custom(c: Context): Custom? {
        val p = prefs(c)
        if (!p.contains("custom_date")) return null
        return Custom(p.getString("custom_name", "Event") ?: "Event", LocalDate.ofEpochDay(p.getLong("custom_date", 0)),
            p.getString("custom_icon", "flight") ?: "flight")
    }

    fun setCustom(c: Context, e: Custom) {
        prefs(c).edit().putString("custom_name", e.name).putLong("custom_date", e.date.toEpochDay())
            .putString("custom_icon", e.iconKey).apply()
        if (!isSelected(c, CUSTOM_ID)) toggle(c, CUSTOM_ID) else WalAsrData.refreshComplications(c)
    }

    // ---------- selection ----------
    fun isSelected(c: Context, id: String) = id in ids(c) && (id != CUSTOM_ID || custom(c) != null)

    fun toggle(c: Context, id: String) {
        val s = ids(c).toMutableSet()
        if (!s.add(id)) s.remove(id)
        prefs(c).edit().putStringSet("countdowns", s).apply()
        WalAsrData.refreshComplications(c)
    }

    /** Selected countdowns in list order (custom event last); never empty (falls back to Arafah). */
    fun selected(c: Context): List<Countdown> {
        val s = ids(c)
        val list = ALL.filter { it.id in s }.map { k -> Countdown(k.id, k.name, k.icon) { d -> signedDays(k, d) } }.toMutableList()
        val e = custom(c)
        if (CUSTOM_ID in s && e != null) list += Countdown(CUSTOM_ID, e.name, e.icon) { d -> ChronoUnit.DAYS.between(e.date, d).toInt() }
        return list.ifEmpty { ALL.filter { it.id == "arafah" }.map { k -> Countdown(k.id, k.name, k.icon) { d -> signedDays(k, d) } } }
    }

    // ---------- day counts ----------
    private fun matches(k: KeyDate, d: LocalDate): Boolean {
        val h = WalAsrData.hijriOf(d)
        return h.get(IslamicCalendar.MONTH) == k.month && h.get(IslamicCalendar.DAY_OF_MONTH) == k.day
    }

    /** -N before the date, 0 on it, +N for up to COUNT_UP_DAYS after it; then next year's -N. */
    fun signedDays(k: KeyDate, from: LocalDate = WalAsrData.today()): Int {
        for (n in 0..COUNT_UP_DAYS) if (matches(k, from.minusDays(n.toLong()))) return n
        var d = from
        repeat(400) {
            if (matches(k, d)) return -ChronoUnit.DAYS.between(from, d).toInt()
            d = d.plusDays(1)
        }
        return 0
    }

    /** "-148D", "0D", "+3D" */
    fun label(days: Int): String = when {
        days < 0 -> "${days}D"
        days > 0 -> "+${days}D"
        else -> "0D"
    }
}
