package com.anasivs.walasr.data

import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.CountDownTimeReference
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import androidx.wear.watchface.complications.data.TimeDifferenceStyle
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.SuspendingTimelineComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.TimelineEntry
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

private fun text(s: String) = PlainComplicationText.Builder(s).build()

/** Tapping the qibla complication opens the Wal-Asr Data app (other complications ignore taps). */
private fun Context.openApp(): PendingIntent =
    PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

private fun Context.shortText(value: String, description: String): ShortTextComplicationData =
    ShortTextComplicationData.Builder(text(value), text(description)).build()

/** "9 RAJAB 1448" — refreshed hourly so it rolls over shortly after midnight. */
class HijriDateService : SuspendingComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? =
        if (request.complicationType == ComplicationType.SHORT_TEXT) shortText(WalAsrData.hijriShort(), "Hijri date") else null

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SHORT_TEXT) shortText("09 REJ 1448", "Hijri date") else null
}

/**
 * "ASR 15:35" — the next prayer. Sent as a timeline covering today and tomorrow, so the watch
 * switches to the following prayer at each prayer time without waking the app.
 */
class NextPrayerService : SuspendingTimelineComplicationDataSourceService() {
    private data class Event(val at: Instant, val label: String, val minuteOfDay: Int)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        val type = request.complicationType
        if (type != ComplicationType.SHORT_TEXT && type != ComplicationType.RANGED_VALUE) return null
        val zone = WalAsrData.zone(this)
        val today = WalAsrData.today()
        val prayers = listOf(PrayerCalc.Prayer.FAJR, PrayerCalc.Prayer.DHUHR, PrayerCalc.Prayer.ASR, PrayerCalc.Prayer.MAGHRIB, PrayerCalc.Prayer.ISHA)
        // yesterday .. day after tomorrow, so there is always a previous and a next prayer
        val events = (-1L..2L).flatMap { offset ->
            val day: LocalDate = today.plusDays(offset)
            val t = PrayerCalc.times(day, zone)
            prayers.map { p ->
                val m = t.getValue(p)
                Event(day.atStartOfDay(WalAsrData.MALAYSIA).toInstant().plusSeconds(m * 60L), "${p.short} ${WalAsrData.hhmm(m)}", m)
            }
        }
        val now = Instant.now()
        val cur = events.indexOfFirst { it.at.isAfter(now) }.coerceAtLeast(1)
        // interval k: from events[k-1] until events[k]
        fun data(k: Int): ComplicationData =
            if (type == ComplicationType.SHORT_TEXT) prayerText(events[k].label, events[k].at)
            else prayerRange(events[k - 1], events[k])
        val entries = (cur + 1 until events.size).map { k ->
            TimelineEntry(TimeInterval(events[k - 1].at, events[k].at), data(k))
        }
        return ComplicationDataTimeline(data(cur), entries)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val at = Instant.now().plusSeconds(4320)
        return when (type) {
            ComplicationType.SHORT_TEXT -> prayerText("ASR 16:36", at)
            ComplicationType.RANGED_VALUE -> prayerRange(Event(at.minusSeconds(12000), "ZOH 13:13", 793), Event(at, "ASR 16:36", 996))
            else -> null
        }
    }

    private fun countdown(at: Instant, template: String) =
        TimeDifferenceComplicationText.Builder(TimeDifferenceStyle.SHORT_DUAL_UNIT, CountDownTimeReference(at))
            .setText(template).setDisplayAsNow(true).build()

    // TEXT "ASR 16:36"; TITLE is a live countdown "IN 1h 12m"
    private fun prayerText(label: String, at: Instant): ShortTextComplicationData =
        ShortTextComplicationData.Builder(text(label), text("Next prayer $label"))
            .setTitle(countdown(at, "IN ^1")).build()

    // Prayer-timer dial: MIN/MAX = previous/next prayer as minutes after local midnight
    // (MAX gets +1440 when the interval crosses midnight); the watch face computes the needle live.
    private fun prayerRange(prev: Event, next: Event): RangedValueComplicationData {
        val min = prev.minuteOfDay.toFloat()
        val max = (if (next.minuteOfDay > prev.minuteOfDay) next.minuteOfDay else next.minuteOfDay + 1440).toFloat()
        return RangedValueComplicationData.Builder(min, min, max, text("Next prayer ${next.label}"))
            .setText(text(next.label)).setTitle(countdown(next.at, "^1")).build()
    }
}

/** "148D" — days to the next Day of Arafah (9 Dhul Hijjah, Umm al-Qura). */
/**
 * Key-date countdown pill (class name kept so existing face assignments still point here).
 * SHORT_TEXT: "148D" with the date's icon; when several dates are selected in the app,
 * a timeline switches to the next one every minute. LONG_TEXT: the old Hajj marquee.
 */
class HajjCountdownService : SuspendingTimelineComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        if (request.complicationType == ComplicationType.LONG_TEXT)
            return ComplicationDataTimeline(ticker(WalAsrData.daysToHajj(), WalAsrData.hajjYear()), emptyList())
        if (request.complicationType != ComplicationType.SHORT_TEXT) return null
        val dates = KeyDates.selected(this)
        val now = Instant.now()
        val minute0 = now.epochSecond / 60
        fun entryFor(minute: Long): ComplicationData {
            val k = dates[(minute % dates.size).toInt()]
            val day = Instant.ofEpochSecond(minute * 60).atZone(WalAsrData.MALAYSIA).toLocalDate()
            return countdown(k.name, k.icon, k.days(day))
        }
        if (dates.size == 1) return ComplicationDataTimeline(entryFor(minute0), emptyList())
        // next 90 minutes, one entry per minute (the service is asked again every hour)
        val entries = (1L..90L).map { m ->
            val start = (minute0 + m) * 60
            TimelineEntry(TimeInterval(Instant.ofEpochSecond(start), Instant.ofEpochSecond(start + 60)), entryFor(minute0 + m))
        }
        return ComplicationDataTimeline(entryFor(minute0), entries)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        when (type) {
            ComplicationType.SHORT_TEXT -> countdown("Hari Arafah", R.drawable.ic_arafah, -148)
            ComplicationType.LONG_TEXT -> ticker(148, 1448)
            else -> null
        }

    // "-148D" / "0D" / "+3D" with the countdown's icon (monochrome; the watch face tints it)
    private fun countdown(name: String, icon: Int, days: Int): ShortTextComplicationData =
        ShortTextComplicationData.Builder(text(KeyDates.label(days)),
            text(if (days < 0) "${-days} days to $name" else if (days > 0) "$days days since $name" else "$name today"))
            .setMonochromaticImage(MonochromaticImage.Builder(Icon.createWithResource(this, icon)).build())
            .build()

    // Watch-face marquee: one looping string, e.g. "147 HARI LAGI  -  9 ZULHIJJAH 1448  -  "
    private fun ticker(days: Int, year: Int): LongTextComplicationData =
        LongTextComplicationData.Builder(text("$days HARI LAGI  -  9 ZULHIJJAH $year  -  "), text("$days days to Hajj"))
            .setTitle(text("9 ZULHIJJAH $year")).build()
}

/** "293°" — qibla bearing from the last detected position (true north). */
class QiblaService : SuspendingComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val (lat, lon) = WalAsrData.position(this)
        return qibla(request.complicationType, PrayerCalc.qiblaBearing(lat, lon).toFloat())
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = qibla(type, 293f)

    // SHORT_TEXT "293°"; RANGED_VALUE 0..360 drives the face's qibla marker (degrees clockwise from true north)
    private fun qibla(type: ComplicationType, bearing: Float): ComplicationData? {
        val label = "${bearing.roundToInt()}°"
        return when (type) {
            ComplicationType.SHORT_TEXT -> shortText(label, "Qibla bearing")
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(bearing, 0f, 360f, text("Qibla bearing $label"))
                .setText(text(label)).setTapAction(openApp()).build()
            else -> null
        }
    }
}
