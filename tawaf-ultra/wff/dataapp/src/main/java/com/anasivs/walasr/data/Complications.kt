package com.anasivs.walasr.data

import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.CountDownTimeReference
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import androidx.wear.watchface.complications.data.TimeDifferenceStyle
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.SuspendingTimelineComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.TimelineEntry
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

private fun text(s: String) = PlainComplicationText.Builder(s).build()

private fun shortText(value: String, description: String): ShortTextComplicationData =
    ShortTextComplicationData.Builder(text(value), text(description)).build()

/** "9 RAJAB 1448" — refreshed hourly so it rolls over shortly after midnight. */
class HijriDateService : SuspendingComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? =
        if (request.complicationType == ComplicationType.SHORT_TEXT) shortText(WalAsrData.hijriShort(), "Hijri date") else null

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SHORT_TEXT) shortText("9 REJ 1448", "Hijri date") else null
}

/**
 * "ASR 15:35" — the next prayer. Sent as a timeline covering today and tomorrow, so the watch
 * switches to the following prayer at each prayer time without waking the app.
 */
class NextPrayerService : SuspendingTimelineComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        if (request.complicationType != ComplicationType.SHORT_TEXT) return null
        val zone = WalAsrData.zone(this)
        val today = WalAsrData.today()
        val prayers = listOf(PrayerCalc.Prayer.FAJR, PrayerCalc.Prayer.DHUHR, PrayerCalc.Prayer.ASR, PrayerCalc.Prayer.MAGHRIB, PrayerCalc.Prayer.ISHA)
        // (instant of the prayer, label) for today, tomorrow and the day after
        val events = (0L..2L).flatMap { offset ->
            val day: LocalDate = today.plusDays(offset)
            val t = PrayerCalc.times(day, zone)
            prayers.map { p ->
                val at = day.atStartOfDay(WalAsrData.MALAYSIA).toInstant().plusSeconds(t.getValue(p) * 60L)
                at to "${p.short} ${WalAsrData.hhmm(t.getValue(p))}"
            }
        }
        val now = Instant.now()
        val upcoming = events.filter { it.first.isAfter(now) }
        val default = prayerText(upcoming.first().second, upcoming.first().first)
        // entry i is shown from the previous prayer until prayer i
        val entries = upcoming.zipWithNext().map { (prev, next) ->
            TimelineEntry(TimeInterval(prev.first, next.first), prayerText(next.second, next.first))
        }
        return ComplicationDataTimeline(default, entries)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SHORT_TEXT) prayerText("ASR 16:36", Instant.now().plusSeconds(4320)) else null

    // TEXT "ASR 16:36"; TITLE is a live countdown "IN 1h 12m" (the watch face alternates the two)
    private fun prayerText(label: String, at: Instant): ShortTextComplicationData =
        ShortTextComplicationData.Builder(text(label), text("Next prayer $label"))
            .setTitle(
                TimeDifferenceComplicationText.Builder(TimeDifferenceStyle.SHORT_DUAL_UNIT, CountDownTimeReference(at))
                    .setText("IN ^1").setDisplayAsNow(true).build()
            ).build()
}

/** "148D" — days to the next Day of Arafah (9 Dhul Hijjah, Umm al-Qura). */
class HajjCountdownService : SuspendingComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? =
        when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> shortText("${WalAsrData.daysToHajj()}D", "Days to Hajj")
            ComplicationType.LONG_TEXT -> ticker(WalAsrData.daysToHajj(), WalAsrData.hajjYear())
            else -> null
        }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        when (type) {
            ComplicationType.SHORT_TEXT -> shortText("148D", "Days to Hajj")
            ComplicationType.LONG_TEXT -> ticker(148, 1448)
            else -> null
        }

    // Watch-face marquee: one looping string, e.g. "147 HARI LAGI  -  9 ZULHIJJAH 1448  -  "
    private fun ticker(days: Int, year: Int): LongTextComplicationData =
        LongTextComplicationData.Builder(text("$days HARI LAGI  -  9 ZULHIJJAH $year  -  "), text("$days days to Hajj"))
            .setTitle(text("9 ZULHIJJAH $year")).build()
}

/** "293°" — qibla bearing from the last detected position (true north). */
class QiblaService : SuspendingComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        if (request.complicationType != ComplicationType.SHORT_TEXT) return null
        val (lat, lon) = WalAsrData.position(this)
        return shortText("${PrayerCalc.qiblaBearing(lat, lon).roundToInt()}°", "Qibla bearing")
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SHORT_TEXT) shortText("293°", "Qibla bearing") else null
}
