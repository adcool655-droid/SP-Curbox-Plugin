package dev.adcoller.spgoal

import android.content.Context
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.time.LocalDate

/** Counts how long SP's tracking notification is on screen. */
class TrackListener : NotificationListenerService() {
    private val prefs by lazy { getSharedPreferences("config", MODE_PRIVATE) }

    private fun isTracking(n: StatusBarNotification) =
        n.packageName.startsWith("com.superproductivity.superproductivity") &&
            n.notification.channelId == "sp_time_tracking_channel"

    private var mirror: FocusMirror? = null

    override fun onListenerDisconnected() {
        mirror?.close()
        mirror = null
    }

    override fun onListenerConnected() {
        mirror = FocusMirror(this) { activeNotifications.any(::isTracking) }
        mirror?.sync()
        if (activeNotifications.any(::isTracking)) start()
        // Stopped while we weren't watching: the end time is unknown, so drop it.
        else prefs.edit().remove("start").apply()
    }

    override fun onNotificationPosted(n: StatusBarNotification) {
        if (!isTracking(n)) return
        start()
        mirror?.sync()
    }

    override fun onNotificationRemoved(n: StatusBarNotification) {
        if (!isTracking(n)) return
        val total = Credit.trackedMs(this)
        prefs.edit().putString("day", LocalDate.now().toString())
            .putLong("trackedMs", total).remove("start").apply()
        mirror?.sync()
    }

    private fun start() {
        val now = SystemClock.elapsedRealtime()
        // A start later than now is left over from before a reboot.
        if (prefs.getLong("start", Long.MAX_VALUE) > now) prefs.edit().putLong("start", now).apply()
    }
}

object Credit {
    /** Today's tracked time, including a session that is still running. */
    fun trackedMs(context: Context): Long {
        val prefs = context.getSharedPreferences("config", Context.MODE_PRIVATE)
        val done = if (prefs.getString("day", null) == LocalDate.now().toString())
            prefs.getLong("trackedMs", 0) else 0L
        val start = prefs.getLong("start", -1)
        val now = SystemClock.elapsedRealtime()
        return done + if (start in 0..now) now - start else 0L
    }
}
