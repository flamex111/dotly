package com.flamex111.dotly

import android.app.*
import android.content.*
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap

fun notificationAccessGranted(c: Context) =
    c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(
        ComponentName(c, DotlyNotificationListener::class.java)
    )

class DotlyNotificationListener : NotificationListenerService() {
    companion object {
        private var bound: DotlyNotificationListener? = null
        const val TEST = 5843
        fun sync(c: Context) {
            if (!notificationAccessGranted(c)) return
            val listener = bound
            if (listener != null) listener.restore()
            else runCatching { requestRebind(ComponentName(c, DotlyNotificationListener::class.java)) }
        }
    }

    override fun onListenerConnected() {
        Prefs.init(this)
        bound = this
        IslandBus.connected = true
        restore()
    }
    private fun restore() {
        if (!Prefs.enabled || !IslandBus.running) return
        runCatching { activeNotifications }.getOrNull()?.forEach { accept(it, true) }
        Music.poll(this)
    }
    override fun onListenerDisconnected() {
        bound = null
        IslandBus.connected = false
        IslandBus.dropNotifications()
        Music.stop()
        if (Prefs.enabled && IslandBus.running) sync(this)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        IslandBus.remove("n:" + sbn.key)
    }
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (bound === this) accept(sbn, false)
    }
    private fun accept(sbn: StatusBarNotification, restoring: Boolean) {
        val pkg = sbn.packageName
        if (!IslandBus.running || !Prefs.enabled || (pkg == packageName && sbn.id != TEST) || !Prefs.bool("app_$pkg")) return
        val n = sbn.notification
        val id = "n:" + sbn.key
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val e = n.extras
        if (n.category == Notification.CATEGORY_TRANSPORT || e.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
            Music.poll(this)
            return
        }
        fun field(key: String) = e.getCharSequence(key)?.toString()?.trim().orEmpty()
        val title = field(Notification.EXTRA_TITLE)
        val text = field(Notification.EXTRA_TEXT)
        val lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.takeLast(6)?.joinToString("\n").orEmpty()
        val more = field(Notification.EXTRA_BIG_TEXT).ifBlank { lines }.take(650)
        val body = text.ifBlank { more }.ifBlank { field(Notification.EXTRA_SUB_TEXT) }
        val lower = pkg.lowercase()
        val max = e.getInt(Notification.EXTRA_PROGRESS_MAX)
        val fraction = if (max > 0) (e.getInt(Notification.EXTRA_PROGRESS).toFloat()/max).coerceIn(0f,1f) else null
        val score = Regex("""\b\d{1,3}[/\-]\d{1,2}\b""").find("$title $body $more")?.value
        val kind = when {
            n.category == Notification.CATEGORY_CALL -> "call"
            n.category == Notification.CATEGORY_ALARM -> "alarm"
            n.category == Notification.CATEGORY_NAVIGATION || (sbn.isOngoing && ("maps" in lower || "waze" in lower)) -> "navigation"
            sbn.isOngoing && (n.category == "stopwatch" || ("clock" in lower && title.contains("stopwatch",true))) -> "stopwatch"
            sbn.isOngoing && "clock" in lower -> "timer"
            fraction != null || e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE) -> "download"
            n.category == "sports" || (score != null &&
                (listOf("cricket","cricbuzz","espn","sports","score","cricinfo","cricheroes").any { it in lower } ||
                 Regex("""(?i)\b(overs?|cricket|innings|wickets?|target|vs)\b""").containsMatchIn("$title $body"))) -> "sports"
            listOf("swiggy","zomato","uber","rapido","doordash","ola.cabs").any { it in lower } -> "trip"
            pkg == "android" || pkg == "com.android.systemui" || n.category == Notification.CATEGORY_SERVICE ||
                (sbn.isOngoing && ("record" in lower || title.contains("recording",true))) -> "system"
            else -> "notification"
        }
        if (kind == "system" && !Prefs.bool("showSystem",false)) {
            IslandBus.remove(id)
            return
        }
        val temporary = kind == "notification" || kind == "system"
        if (temporary && (restoring || (title.isEmpty() && body.isEmpty()))) return
        if (!Prefs.feature(kind)) return
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg,0)).toString() }
            .getOrDefault(pkg.substringAfterLast('.'))
        val hidden = Prefs.bool("private", false) && kind == "notification"
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        n.contentIntent?.let { intent -> actions.add("Open" to { sendAction(intent) }) }
        if (!hidden) n.actions.orEmpty().forEach { action ->
            val intent = action.actionIntent ?: return@forEach
            val name = action.title?.toString()?.trim()?.take(24) ?: return@forEach
            if (name.isNotEmpty() && action.remoteInputs.isNullOrEmpty() && actions.none { it.first == name })
                actions.add(name to { sendAction(intent) })
        }
        val priority = when (kind) {
            "call" -> 100
            "alarm" -> 95
            "navigation" -> 85
            "timer","stopwatch" -> 68
            "system" -> 5
            "sports","trip" -> 55
            else -> 48
        }
        val art = runCatching {
            val drawable = if (hidden) null else n.getLargeIcon()?.loadDrawable(this)
            (drawable ?: packageManager.getApplicationIcon(pkg)).toBitmap(88,88)
        }.getOrNull()
        val value = when(kind) {
            "download" -> fraction?.let { "${(it*100).toInt()}%" }.orEmpty()
            "sports" -> score.orEmpty()
            else -> ""
        }
        val a = ActivityItem(kind,kind,if (hidden) label else title.ifBlank { label }.take(160),
            if (hidden) "New notification" else body.take(300),value,priority=priority,pkg=pkg,
            art=art,progress=fraction,actions=actions.take(4),id=id,source=label,
            detail=if (hidden || more==body) "" else more)
        val last = IslandBus.items.firstOrNull { it.id == id }
        val fresh = !restoring && (last == null || (kind == "notification" &&
            (a.title != last.title || a.subtitle != last.subtitle)))
        if (pkg!=packageName) IslandBus.noteApp(pkg,label)
        IslandBus.show(a,alert=fresh && kind!="system",ttl=when (kind) {
            "notification" -> 4800L
            "system" -> 3000L
            "sports","trip" -> if (sbn.isOngoing) 0L else 90000L
            else -> 0L
        })
    }
    private fun sendAction(intent: PendingIntent) {
        runCatching { intent.send() }.onSuccess { IslandBus.collapse() }
            .onFailure { IslandBus.error = "This action has expired. Open the original app." }
    }
}
