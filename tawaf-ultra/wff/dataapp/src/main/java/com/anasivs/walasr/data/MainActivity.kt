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

    /** Tick the key dates the watch face's pill rotates through (one per minute). */
    private fun chooseCountdowns() {
        body.removeAllViews()
        body.addView(label("Countdowns", 15f, bold = true))
        body.addView(label("The pill shows one per minute", 11f, Color.GRAY))
        for (k in KeyDates.ALL) {
            body.addView(CheckBox(this).apply {
                text = "${k.name} · ${KeyDates.daysTo(k)}d"; setTextColor(Color.WHITE)
                setCompoundDrawablesRelativeWithIntrinsicBounds(getDrawable(k.icon)?.mutate()?.apply { setTint(Color.rgb(217, 164, 65)) }, null, null, null)
                compoundDrawablePadding = 8
                isChecked = KeyDates.isSelected(this@MainActivity, k)
                setOnCheckedChangeListener { _, _ -> KeyDates.toggle(this@MainActivity, k) }
            })
        }
        body.addView(button("Done") { render() })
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
