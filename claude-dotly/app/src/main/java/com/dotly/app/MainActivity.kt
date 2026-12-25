package com.dotly.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("dotly", MODE_PRIVATE)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(16.dp)) {
                        Text("Dotly ✨", fontSize = 34.sp)
                        Button({ startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
                            Modifier.fillMaxWidth()) { Text("1. Overlay permission 🪟") }
                        Button({ startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                            Modifier.fillMaxWidth()) { Text("2. Notification access 🔔") }
                        for ((key, label) in listOf("x" to "Left / Right", "y" to "Up / Down")) {
                            var v by remember { mutableFloatStateOf(prefs.getFloat(key, 0f)) }
                            Text("$label: ${v.toInt()} px")
                            Slider(v, { v = it; prefs.edit().putFloat(key, it).apply() }, valueRange = -200f..200f)
                        }
                        Text("Permissions ke baad koi gaana chalao 🎵")
                    }
                }
            }
        }
    }
}
