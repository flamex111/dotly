package com.flamex111.dotly

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class DotlyNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() { Prefs.init(this); Music.poll(this) }
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Prefs.init(this)
        if (sbn.packageName == packageName) return
        val n = sbn.notification; val e = n.extras
        val title = e.getString(Notification.EXTRA_TITLE)?.trim().orEmpty()
        val text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val sub = e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val pkg = sbn.packageName.lowercase()
        if (!Prefs.bool("app_${sbn.packageName}", true)) return
        val openAction: Pair<String, () -> Unit>? = n.contentIntent?.let { pi ->
            "Open" to { runCatching { pi.send() } }
        }
        val notifActions: List<Pair<String, () -> Unit>> = (n.actions ?: emptyArray()).take(3).mapNotNull { a ->
            val label = a.title?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            label to { runCatching { a.actionIntent.send() } }
        }
        val item = when {
            n.category == Notification.CATEGORY_CALL -> ActivityItem(
                "call", "call", title.ifBlank { "Call" }, text, "", 0xFF34C759, 100,
                pkg = sbn.packageName, actions = notifActions.ifEmpty { listOfNotNull(openAction) })
            pkg.contains("maps") || pkg.contains("waze") || n.category == Notification.CATEGORY_NAVIGATION ->
                ActivityItem("navigation", "navigation", title, listOf(text, sub).filter { it.isNotBlank() }.joinToString(" · "),
                    "", 0xFF0A84FF, 80, pkg = sbn.packageName,
                    actions = listOfNotNull(openAction))
            pkg.contains("clock") || title.contains("timer", true) -> ActivityItem(
                "timer", "timer", title, text, "", 0xFFFF9F0A, 70, pkg = sbn.packageName)
            n.category == Notification.CATEGORY_ALARM -> ActivityItem(
                "alarm", "alarm", title.ifBlank { "Alarm" }, text, "", 0xFFFF9F0A, 90,
                pkg = sbn.packageName, actions = notifActions)
            n.category == Notification.CATEGORY_TRANSPORT || pkg.contains("spotify") ||
                pkg.contains("music") || pkg.contains("wavr") || pkg.contains("saavn") || pkg.contains("wynk") -> {
                Music.poll(this); null // MediaSession drives music, no duplicate pill
            }
            e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE) ||
                e.getInt(Notification.EXTRA_PROGRESS_MAX) > 0 -> {
                val max = e.getInt(Notification.EXTRA_PROGRESS_MAX); val prog = e.getInt(Notification.EXTRA_PROGRESS)
                ActivityItem("download", "download", title.ifBlank { "Downloading" }, text,
                    if (max > 0) "${prog * 100 / max}%" else "", 0xFF0A84FF, 60,
                    pkg = sbn.packageName, progress = if (max > 0) prog.toFloat() / max else null)
            }
            title.isNotBlank() -> ActivityItem("notification", "bell", title, text, "",
                0xFFFFFFFF, 65, pkg = sbn.packageName,
                actions = notifActions.ifEmpty { listOfNotNull(openAction) })
            else -> null
        }
        if (item != null) IslandBus.show(item, alert = item.kind in setOf("call", "alarm", "notification"))
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val cur = IslandBus.current ?: return
        if (cur.pkg == sbn.packageName && cur.kind in setOf("call", "navigation", "notification", "download", "alarm")) {
            IslandBus.clear(cur.kind)
        }
        Music.poll(this)
    }
}
