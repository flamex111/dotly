package com.flamex111.dotly

import android.os.SystemClock
import androidx.compose.runtime.*

/** Mutated on the main thread. A notification key owns exactly one entry. */
object IslandBus {
    private data class Slot(val item: ActivityItem, val until: Long, val flash: Long)
    private val slots = linkedMapOf<String, Slot>()
    private var selected: String? = null
    var items by mutableStateOf<List<ActivityItem>>(emptyList())
        private set
    val current get() = items.firstOrNull()
    var expanded by mutableStateOf(false)
        private set
    var lyricsOpen by mutableStateOf(false)
    var device by mutableStateOf<DeviceInfo?>(null)
    var running by mutableStateOf(false)
    var connected by mutableStateOf(false)
    var error by mutableStateOf("")
    var version by mutableIntStateOf(0)
    var calibrating by mutableStateOf(false)
    var foreground by mutableStateOf(false)
    var showUntil by mutableLongStateOf(0)
    var locked by mutableStateOf(false)
    val sources = mutableStateMapOf<String,String>()
    fun noteApp(pkg: String, label: String) {
        if (sources.size < 60 && !sources.containsKey(pkg)) sources[pkg] = label
    }
    fun mute(pkg: String) {
        slots.entries.removeAll { it.value.item.pkg == pkg }
        refresh()
    }
    var layoutChanged: (() -> Unit)? = null

    fun notifyChanged() { version++; layoutChanged?.invoke() }
    fun show(a: ActivityItem, alert: Boolean = false, ttl: Long = 4600L, flashMs: Long = 3600L) {
        if (!Prefs.enabled || !Prefs.feature(a.kind)) return
        val now = SystemClock.elapsedRealtime()
        val old = slots[a.id]
        if (old == null && slots.size >= 32) {
            slots.values.filter { it.item.kind != "music" && it.item.id != selected }
                .minByOrNull { it.item.priority }?.let { slots.remove(it.item.id) }
        }
        val until = if (ttl == 0L) 0L else now + ttl
        val flash = if (alert) now + flashMs else old?.flash ?: 0L
        if (old?.item == a && !alert && old.until == until) return
        slots[a.id] = Slot(a, until, flash)
        refresh()
    }

    fun remove(id: String) { if (slots.remove(id) != null) refresh() }
    fun clear(kind: String) {
        slots.entries.removeAll { it.value.item.kind == kind }
        refresh()
    }
    fun dropNotifications() {
        slots.keys.removeAll { it.startsWith("n:") }
        refresh()
    }
    fun refresh() {
        val now = SystemClock.elapsedRealtime()
        slots.entries.removeAll { (id, s) ->
            !Prefs.feature(s.item.kind) || !IslandPolicy.alive(now, s.until, expanded && selected == id)
        }
        if (selected !in slots) { selected = null; expanded = false }
        val next = slots.values.sortedWith(compareByDescending<Slot> {
            IslandPolicy.rank(it.item.kind, it.item.id == selected, it.flash > now, it.item.priority)
        }.thenByDescending { it.flash }).map { it.item }
        if (next.firstOrNull()?.id != selected && expanded) { expanded = false; selected = null }
        if (next.firstOrNull()?.kind != "music" || !expanded) lyricsOpen = false
        if (items != next) { items = next; layoutChanged?.invoke() }
    }
    fun focus(id: String? = current?.id) {
        if (id == null || !slots.containsKey(id)) return
        selected = id
        expanded = true
        lyricsOpen = false
        refresh()
        layoutChanged?.invoke()
    }
    fun collapse() {
        selected = null; expanded = false; lyricsOpen = false
        refresh()
        layoutChanged?.invoke()
    }
    fun toggleLyrics() { lyricsOpen = !lyricsOpen; layoutChanged?.invoke() }
    fun reset() {
        slots.clear()
        collapse()
    }
}
