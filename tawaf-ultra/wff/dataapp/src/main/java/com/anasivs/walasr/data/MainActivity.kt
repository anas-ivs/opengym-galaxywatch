package com.anasivs.walasr.data

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.location.LocationManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Setup screen: shows the zone and today's times, detects the zone from the watch's location,
 * or lets you pick a zone by hand. The complications read whatever is saved here.
 */
class MainActivity : Activity() {
    private lateinit var body: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (resources.displayMetrics.widthPixels * 0.14).roundToInt()
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad / 2, pad, pad)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(body) })
        render()
    }

    private fun label(s: String, size: Float = 14f, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; setOnClickListener { onClick() }
    }

    private fun render() {
        body.removeAllViews()
        val zone = WalAsrData.zone(this)
        val t = PrayerCalc.times(WalAsrData.today(), zone)
        body.addView(label("والعصر  Wal-Asr", 16f, Color.rgb(232, 51, 43), true))
        body.addView(label(WalAsrData.hijriText(), 13f, Color.LTGRAY))
        body.addView(label("${zone.code} · ${if (WalAsrData.isAuto(this)) "auto" else "manual"}", 15f, bold = true))
        body.addView(label(zone.name, 11f, Color.GRAY))
        val rows = listOf("Subuh" to PrayerCalc.Prayer.FAJR, "Syuruk" to PrayerCalc.Prayer.SYURUK, "Zohor" to PrayerCalc.Prayer.DHUHR,
            "Asar" to PrayerCalc.Prayer.ASR, "Maghrib" to PrayerCalc.Prayer.MAGHRIB, "Isyak" to PrayerCalc.Prayer.ISHA)
        for ((n, p) in rows) body.addView(label("$n  ${WalAsrData.hhmm(t.getValue(p))}", 15f))
        val (lat, lon) = WalAsrData.position(this)
        body.addView(label("Qibla ${PrayerCalc.qiblaBearing(lat, lon).roundToInt()}° · Hajj in ${WalAsrData.daysToHajj()} days", 12f, Color.LTGRAY))
        body.addView(label("Calculated offline, within ${zone.maxErrorMinutes} min of JAKIM e-Solat for this zone.", 10f, Color.GRAY))
        status = label("", 11f, Color.rgb(47, 224, 112))
        body.addView(status)
        body.addView(button("Detect my zone") { detect() })
        body.addView(button("Choose zone") { chooseZone() })
        body.addView(button("Countdowns") { chooseCountdowns() })
    }

    private fun tinted(res: Int) = getDrawable(res)?.mutate()?.apply { setTint(Color.rgb(217, 164, 65)) }

    /** Tick the countdowns the watch face's pill rotates through (one per minute). */
    private fun chooseCountdowns() {
        body.removeAllViews()
        body.addView(label("Countdowns", 15f, bold = true))
        body.addView(label("The pill shows one per minute. - before, + after.", 11f, Color.GRAY))
        for (k in KeyDates.ALL) {
            body.addView(CheckBox(this).apply {
                text = "${k.name}  ${KeyDates.label(KeyDates.signedDays(k))}"; setTextColor(Color.WHITE)
                setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(k.icon), null, null, null); compoundDrawablePadding = 8
                isChecked = KeyDates.isSelected(this@MainActivity, k.id)
                setOnCheckedChangeListener { _, _ -> KeyDates.toggle(this@MainActivity, k.id) }
            })
        }
        val e = KeyDates.custom(this)
        if (e != null) {
            val days = java.time.temporal.ChronoUnit.DAYS.between(e.date, WalAsrData.today()).toInt()
            body.addView(CheckBox(this).apply {
                text = "${e.name}  ${KeyDates.label(days)}"; setTextColor(Color.WHITE)
                setCompoundDrawablesRelativeWithIntrinsicBounds(tinted(e.icon), null, null, null); compoundDrawablePadding = 8
                isChecked = KeyDates.isSelected(this@MainActivity, KeyDates.CUSTOM_ID)
                setOnCheckedChangeListener { _, _ -> KeyDates.toggle(this@MainActivity, KeyDates.CUSTOM_ID) }
            })
        }
        body.addView(button(if (e == null) "Add custom event" else "Edit custom event") { editCustom() })
        body.addView(button("Done") { render() })
    }

    /** Custom event: name, date (day / month / year pickers) and one of six icons. */
    private fun editCustom() {
        body.removeAllViews()
        val cur = KeyDates.custom(this) ?: KeyDates.Custom("Flight", WalAsrData.today().plusDays(30), "flight")
        body.addView(label("Custom event", 15f, bold = true))
        val name = android.widget.EditText(this).apply {
            setText(cur.name); setTextColor(Color.WHITE); setSingleLine(); gravity = Gravity.CENTER
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }
        body.addView(name)
        fun picker(min: Int, max: Int, v: Int) = android.widget.NumberPicker(this).apply {
            minValue = min; maxValue = max; value = v; wrapSelectorWheel = true
        }
        val year0 = WalAsrData.today().year
        val d = picker(1, 31, cur.date.dayOfMonth)
        val m = picker(1, 12, cur.date.monthValue).apply {
            displayedValues = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        }
        val y = picker(year0 - 1, year0 + 5, cur.date.year.coerceIn(year0 - 1, year0 + 5)).apply { wrapSelectorWheel = false }
        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            addView(d); addView(m); addView(y)
        })
        var iconKey = cur.iconKey
        val icons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun drawIcons() {
            icons.removeAllViews()
            for ((key, res) in KeyDates.CUSTOM_ICONS) {
                icons.addView(android.widget.ImageView(this).apply {
                    setImageDrawable(getDrawable(res)?.mutate()?.apply {
                        setTint(if (key == iconKey) Color.rgb(217, 164, 65) else Color.rgb(90, 92, 96))
                    })
                    val sz = (resources.displayMetrics.density * 26).roundToInt()
                    layoutParams = LinearLayout.LayoutParams(sz, sz).apply { setMargins(4, 8, 4, 8) }
                    setOnClickListener { iconKey = key; drawIcons() }
                })
            }
        }
        drawIcons(); body.addView(icons)
        body.addView(button("Save") {
            val date = java.time.LocalDate.of(y.value, m.value, 1).let { it.withDayOfMonth(d.value.coerceAtMost(it.lengthOfMonth())) }
            KeyDates.setCustom(this, KeyDates.Custom(name.text.toString().ifBlank { "Event" }, date, iconKey))
            chooseCountdowns()
        })
        body.addView(button("Cancel") { chooseCountdowns() })
    }

    private fun detect() {
        val perms = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        if (perms.none { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            requestPermissions(perms, 1); return
        }
        status.text = "Finding location…"
        val lm = getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .firstOrNull { lm.allProviders.contains(it) && lm.isProviderEnabled(it) }
        if (provider == null) { status.text = "Location is off. Turn on location, or choose a zone."; return }
        try {
            lm.getCurrentLocation(provider, null, mainExecutor) { loc ->
                val l = loc ?: lm.getLastKnownLocation(provider)
                if (l == null) { status.text = "No location fix yet. Try again outdoors, or choose a zone."; return@getCurrentLocation }
                val z = Zones.detect(this, l.latitude, l.longitude)
                WalAsrData.setZone(this, z.code, l.latitude, l.longitude, auto = true)
                render(); status.text = "Zone set to ${z.code}"
            }
        } catch (e: SecurityException) {
            status.text = "Location permission needed."
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) detect()
        else status.text = "Without location, choose your zone by hand."
    }

    private fun chooseZone() {
        body.removeAllViews()
        body.addView(label("Choose zone", 15f, bold = true))
        for (z in Zones.all(this)) {
            body.addView(button("${z.code}  ${z.name}") {
                WalAsrData.setZone(this, z.code, auto = false); render(); status.text = "Zone set to ${z.code}"
            })
        }
        body.addView(View(this))
    }
}
