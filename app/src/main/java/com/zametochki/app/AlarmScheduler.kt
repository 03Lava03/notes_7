package com.zametochki.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONObject
import java.util.Calendar

object AlarmScheduler {
    const val EXTRA_ID = "id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_EMOJI = "emoji"
    const val EXTRA_TIME = "time"

    fun scheduleAll(c: Context) {
        // cancel previously scheduled
        Store.scheduledIds(c).forEach { cancel(c, it) }
        val arr = Store.reminders(c)
        val ids = ArrayList<Int>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (!o.optBoolean("sound", true)) continue           // silent task: no alarm
            val id = o.optInt("id", -1); if (id < 0) continue
            if (scheduleOne(c, o)) ids.add(id)
        }
        Store.setScheduledIds(c, ids)
    }

    private fun scheduleOne(c: Context, o: JSONObject): Boolean {
        val id = o.optInt("id", -1)
        val h = o.optInt("h", 0); val m = o.optInt("m", 0)
        val trigger = nextTrigger(o.optString("repeat", "daily"), h, m, o)
        if (trigger <= 0L) return false
        val pi = firePendingIntent(c, id, o.optString("title", "Напоминание"),
            o.optString("emoji", "🔔"), String.format("%02d:%02d", h, m))
        setExact(c, trigger, pi)
        return true
    }

    fun rescheduleNext(c: Context, id: Int) {
        val o = Store.reminderById(c, id) ?: return
        if (o.optString("repeat", "daily") == "once") return     // one-time: done
        scheduleOne(c, o)
    }

    fun snooze(c: Context, id: Int, title: String, emoji: String, time: String, minutes: Int = 5) {
        val trigger = System.currentTimeMillis() + minutes * 60_000L
        val pi = firePendingIntent(c, id, title, emoji, time)
        setExact(c, trigger, pi)
    }

    fun cancel(c: Context, id: Int) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(c, AlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            c, id, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) { am.cancel(pi); pi.cancel() }
    }

    private fun setExact(c: Context, triggerAt: Long, pi: PendingIntent) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            am.canScheduleExactAlarms() else true
        val show = PendingIntent.getActivity(
            c, 9000, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (canExact) am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, show), pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    }

    private fun firePendingIntent(c: Context, id: Int, title: String, emoji: String, time: String): PendingIntent {
        val intent = Intent(c, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_ID, id); putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_EMOJI, emoji); putExtra(EXTRA_TIME, time)
        }
        return PendingIntent.getBroadcast(
            c, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Returns next trigger millis, or -1 if none (e.g. one-time in the past). */
    private fun nextTrigger(repeat: String, h: Int, m: Int, o: JSONObject): Long {
        val now = Calendar.getInstance()
        when (repeat) {
            "once" -> {
                val date = o.optString("date", "")
                val parts = date.split("-")
                if (parts.size != 3) return -1
                val cal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, parts[0].toInt())
                    set(Calendar.MONTH, parts[1].toInt() - 1)
                    set(Calendar.DAY_OF_MONTH, parts[2].toInt())
                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                return if (cal.timeInMillis > now.timeInMillis) cal.timeInMillis else -1
            }
            "weekly" -> {
                val days = o.optJSONArray("weekdays") ?: return -1
                val set = HashSet<Int>()
                for (i in 0 until days.length()) set.add(days.optInt(i))
                if (set.isEmpty()) return -1
                for (offset in 0..7) {
                    val cal = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, offset)
                        set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }
                    val monIdx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7   // Mon=0..Sun=6
                    if (set.contains(monIdx) && cal.timeInMillis > now.timeInMillis) return cal.timeInMillis
                }
                return -1
            }
            else -> { // daily
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                if (cal.timeInMillis <= now.timeInMillis) cal.add(Calendar.DAY_OF_YEAR, 1)
                return cal.timeInMillis
            }
        }
    }
}
