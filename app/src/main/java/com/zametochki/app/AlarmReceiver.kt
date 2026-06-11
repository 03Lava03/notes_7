package com.zametochki.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // keep CPU awake long enough to launch the alarm screen even from deep sleep
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "zametochki:fire").acquire(10_000L)
        }
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: "Напоминание"
        val emoji = intent.getStringExtra(AlarmScheduler.EXTRA_EMOJI) ?: "🔔"
        val time = intent.getStringExtra(AlarmScheduler.EXTRA_TIME) ?: ""

        val o = Store.reminderById(context, id)
        val doneToday = o?.optString("doneDate", "") == Store.todayKey()

        if (o != null && !doneToday) {
            ensureChannel(context)
            showAlarm(context, id, title, emoji, time)
        }
        // reschedule the next occurrence (daily/weekly)
        AlarmScheduler.rescheduleNext(context, id)
    }

    private fun showAlarm(context: Context, id: Int, title: String, emoji: String, time: String) {
        val full = Intent(context, AlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra(AlarmScheduler.EXTRA_ID, id)
            putExtra(AlarmScheduler.EXTRA_TITLE, title)
            putExtra(AlarmScheduler.EXTRA_EMOJI, emoji)
            putExtra(AlarmScheduler.EXTRA_TIME, time)
        }
        val pi = PendingIntent.getActivity(
            context, id, full,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = androidx_notification(context, title, time, pi)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(id, n)
        try { context.startActivity(full) } catch (_: Exception) { }
    }

    private fun androidx_notification(
        context: Context, title: String, time: String, fsPi: PendingIntent
    ): android.app.Notification {
        val b = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(title)
            .setContentText("Пора! ($time)")
            .setAutoCancel(true)
            .setOngoing(true)
            .setCategory(android.app.Notification.CATEGORY_ALARM)
            .setFullScreenIntent(fsPi, true)
        return b.build()
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL) == null) {
                val ch = NotificationChannel(CHANNEL, "Напоминания", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Будильники и напоминания"
                    setBypassDnd(true)
                    enableVibration(false)   // звук/вибро воспроизводит AlarmActivity
                    setSound(null, null)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    companion object { const val CHANNEL = "zametochki_alarms" }
}
