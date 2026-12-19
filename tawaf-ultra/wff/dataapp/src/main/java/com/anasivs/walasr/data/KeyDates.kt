package com.anasivs.walasr.data

import android.content.Context
import android.icu.util.IslamicCalendar
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Key Islamic dates for the countdown pill (Umm al-Qura calendar). Months are ICU's 0-based Hijri months. */
object KeyDates {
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

    private fun prefs(c: Context) = c.getSharedPreferences("walasr", Context.MODE_PRIVATE)

    /** Selected dates in list order; never empty (falls back to Arafah). */
    fun selected(c: Context): List<KeyDate> {
        val ids = prefs(c).getStringSet("countdowns", DEFAULT) ?: DEFAULT
        return ALL.filter { it.id in ids }.ifEmpty { ALL.filter { it.id == "arafah" } }
    }

    fun isSelected(c: Context, k: KeyDate) = selected(c).any { it.id == k.id }

    fun toggle(c: Context, k: KeyDate) {
        val ids = (prefs(c).getStringSet("countdowns", DEFAULT) ?: DEFAULT).toMutableSet()
        if (!ids.add(k.id)) ids.remove(k.id)
        prefs(c).edit().putStringSet("countdowns", ids).apply()
        WalAsrData.refreshComplications(c)
    }

    /** Days from [from] until the next occurrence of [k]; 0 on the day itself. */
    fun daysTo(k: KeyDate, from: LocalDate = WalAsrData.today()): Int {
        var d = from
        repeat(400) {
            val h = WalAsrData.hijriOf(d)
            if (h.get(IslamicCalendar.MONTH) == k.month && h.get(IslamicCalendar.DAY_OF_MONTH) == k.day)
                return ChronoUnit.DAYS.between(from, d).toInt()
            d = d.plusDays(1)
        }
        return -1
    }
}
