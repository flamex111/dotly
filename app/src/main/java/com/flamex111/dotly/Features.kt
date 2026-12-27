package com.flamex111.dotly

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.provider.CalendarContract
import android.provider.Settings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Features {
    fun battery(c: Context): ActivityItem {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val saver = (c.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true
        return ActivityItem("battery", if (charging) "charging" else "battery",
            when { charging -> "Charging"; pct <= 15 -> "Battery low"; else -> "Battery" },
            if (saver) "Battery saver on" else "", "$pct%",
            0xFFB6FF39, 50, progress = pct / 100f)
    }

    private var torchOn = false
    private var flashId: String? = null
    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != flashId) return
            torchOn = enabled
            if (!enabled && IslandBus.items.any { it.id == "torch" && it.title == "Torch on" })
                IslandBus.remove("torch")
        }
    }
    fun observeTorch(c: Context, register: Boolean) {
        runCatching {
            val cm = c.getSystemService(CameraManager::class.java)
            if (register) {
                flashId = findFlash(cm)
                cm.registerTorchCallback(callback,android.os.Handler(android.os.Looper.getMainLooper()))
            } else cm.unregisterTorchCallback(callback)
        }
    }
    private fun findFlash(cm: CameraManager) = cm.cameraIdList.firstOrNull {
        cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }
    fun torch(c: Context, on: Boolean? = null): ActivityItem {
        val target = on ?: !torchOn
        try {
            val cm = c.getSystemService(CameraManager::class.java)
            val id = flashId ?: findFlash(cm) ?: return ActivityItem("torch","torch","No flash available")
            cm.setTorchMode(id, target)
            torchOn = target
        } catch (e: Exception) {
            return ActivityItem("torch","torch","Flashlight unavailable","Check camera access and close other camera apps.")
        }
        return ActivityItem("torch","torch",if (target) "Torch on" else "Torch off",priority=45,
            actions=listOf((if (target) "Turn off" else "Turn on") to {
                val change = torch(c,!target)
                IslandBus.show(change,ttl=if (change.title=="Torch on") 0L else 4000L)
            }))
    }

    fun dnd(c: Context): ActivityItem {
        val nm = c.getSystemService(NotificationManager::class.java)
        val on = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        val canToggle = nm.isNotificationPolicyAccessGranted
        return ActivityItem("dnd", "dnd", if (on) "DND on" else "DND off",
            if (canToggle) "" else "Policy access needed", "", 0xFFB6FF39, 45,
            actions = listOf((if (on) "Turn off" else "Turn on") to {
                if (canToggle) {
                    nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_ALL
                        else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    IslandBus.show(dnd(c))
                } else c.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }))
    }

    fun hotspot(c: Context): ActivityItem {
        val wm = c.applicationContext.getSystemService(WifiManager::class.java)
        val on = try { wm.javaClass.getMethod("isWifiApEnabled").invoke(wm) as Boolean } catch (e: Exception) { null }
        return ActivityItem("hotspot", "hotspot", "Hotspot", "Manage sharing in Android settings",
            when (on) { true -> "On"; false -> "Off"; null -> "" }, 0xFFB6FF39, 35,
            actions = listOf("Settings" to {
                val i = Intent("android.settings.TETHER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                c.startActivity(if (i.resolveActivity(c.packageManager) != null) i
                    else Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }))
    }

    fun nextCalendar(c: Context): ActivityItem? {
        if (c.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            val now = System.currentTimeMillis()
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(now.toString()).appendPath((now + 7 * 24 * 3600_000L).toString()).build()
            val cur = c.contentResolver.query(uri, arrayOf(
                CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.EVENT_LOCATION),
                null, null, CalendarContract.Instances.BEGIN + " ASC")
            cur?.use {
                if (it.moveToFirst()) {
                    val begin = it.getLong(1); val mins = ((begin - now) / 60000).toInt()
                    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                    return ActivityItem("calendar", "calendar", it.getString(0) ?: "Event",
                        listOfNotNull(it.getString(3)?.takeIf { s -> s.isNotBlank() },
                            "${fmt.format(Date(begin))} – ${fmt.format(Date(it.getLong(2)))}").joinToString(" · "),
                        if (mins < 0) "Now" else if (mins < 60) "in ${mins}m" else "in ${mins / 60}h", 0xFFB6FF39, 55)
                }
            }; null
        } catch (e: Exception) { null }
    }

    /** Real weather from Open-Meteo (no key). Null when no location — never faked. */
    fun weather(c: Context): ActivityItem? {
        if (c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        val loc = try {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .firstNotNullOfOrNull { p -> try { lm.getLastKnownLocation(p) } catch (e: Exception) { null } }
        } catch (e: Exception) { null } ?: return null
        return try {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                "&current=temperature_2m,weather_code&hourly=precipitation_probability&forecast_days=1&timezone=auto"
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "Dotly/0.2 (github.com/flamex111/dotly)")
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            if (conn.responseCode !in 200..299) return null
            val o = JSONObject(conn.inputStream.bufferedReader().readText())
            val cur = o.getJSONObject("current")
            val temp = cur.optDouble("temperature_2m", Double.NaN)
            val code = cur.optInt("weather_code", -1)
            val probs = o.optJSONObject("hourly")?.optJSONArray("precipitation_probability")
            var rainIn = -1
            if (probs != null) for (i in 0 until minOf(probs.length(), 6)) {
                if (probs.optInt(i, 0) >= 50) { rainIn = i; break }
            }
            val (icon, label) = weatherLabel(code)
            ActivityItem("weather", icon,
                if (rainIn == 0) "Rain likely now" else if (rainIn > 0) "Rain in ${rainIn}h" else label,
                "Open-Meteo · updated now", if (temp.isNaN()) "" else "${temp.toInt()}°", 0xFFB6FF39, 30)
        } catch (e: Exception) { null }
    }
    private fun weatherLabel(code: Int): Pair<String, String> = when (code) {
        0 -> "weather" to "Clear"; 1, 2 -> "weather" to "Partly cloudy"; 3 -> "weather" to "Overcast"
        45, 48 -> "weather" to "Fog"; 51, 53, 55, 56, 57 -> "weather" to "Drizzle"
        61, 63, 65, 66, 67, 80, 81, 82 -> "weather" to "Rain"
        71, 73, 75, 77, 85, 86 -> "weather" to "Snow"; 95, 96, 99 -> "weather" to "Thunderstorm"
        else -> "weather" to "Weather"
    }
}
