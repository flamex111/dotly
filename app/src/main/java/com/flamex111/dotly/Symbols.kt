package com.flamex111.dotly

// One optical grid for activities, transport controls and navigation.
internal fun symbol(name: String) = when (name) {
    "notification", "system" -> R.drawable.ic_bell
    "audio" -> R.drawable.ic_headphones
    "ready" -> R.drawable.ic_dotly
    "battery" -> R.drawable.ic_battery
    "charging" -> R.drawable.ic_charging
    "torch" -> R.drawable.ic_torch
    "dnd" -> R.drawable.ic_dnd
    "hotspot" -> R.drawable.ic_hotspot
    "calendar" -> R.drawable.ic_calendar
    "weather" -> R.drawable.ic_weather
    "timer" -> R.drawable.ic_timer
    "stopwatch" -> R.drawable.ic_stopwatch
    "music" -> R.drawable.ic_music
    "lyrics" -> R.drawable.ic_lyrics
    "navigation" -> R.drawable.ic_navigation
    "call" -> R.drawable.ic_call
    "bell" -> R.drawable.ic_bell
    "download" -> R.drawable.ic_download
    "ringer" -> R.drawable.ic_ringer
    "headphones" -> R.drawable.ic_headphones
    "waveform" -> R.drawable.ic_waveform
    "alarm" -> R.drawable.ic_alarm
    "bluetooth" -> R.drawable.ic_bluetooth
    "airplane" -> R.drawable.ic_airplane
    "dotly" -> R.drawable.ic_dotly
    "fit" -> R.drawable.ic_fit
    "settings" -> R.drawable.ic_settings
    "close" -> R.drawable.ic_close
    "down" -> R.drawable.ic_down
    "arrow" -> R.drawable.ic_arrow
    "up" -> R.drawable.ic_up
    "launch" -> R.drawable.ic_launch
    "check" -> R.drawable.ic_check
    "power" -> R.drawable.ic_power
    "reset" -> R.drawable.ic_reset
    "heart" -> R.drawable.ic_heart
    "sports" -> R.drawable.ic_sports
    "trip" -> R.drawable.ic_trip
    "hide" -> R.drawable.ic_hide
    "apps" -> R.drawable.ic_apps
    "queue" -> R.drawable.ic_queue
    "play" -> R.drawable.ic_play
    "pause" -> R.drawable.ic_pause
    "next" -> R.drawable.ic_next
    "prev" -> R.drawable.ic_prev
    else -> R.drawable.ic_dotly
}
