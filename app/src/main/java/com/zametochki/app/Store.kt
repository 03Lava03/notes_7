package com.zametochki.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object Store {
    private const val P = "zametochki"
    private fun sp(c: Context) = c.getSharedPreferences(P, Context.MODE_PRIVATE)

    // ---- reminders synced from the web UI ----
    fun saveReminders(c: Context, json: String) = sp(c).edit().putString("reminders", json).apply()
    fun reminders(c: Context): JSONArray =
        try { JSONArray(sp(c).getString("reminders", "[]")) } catch (e: Exception) { JSONArray() }

    fun reminderById(c: Context, id: Int): JSONObject? {
        val arr = reminders(c)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optInt("id", -1) == id) return o
        }
        return null
    }

    // ---- alert settings ----
    fun mode(c: Context): String = sp(c).getString("mode", "BOTH") ?: "BOTH"
    fun volume(c: Context): Int = sp(c).getInt("volume", 80)
    fun useCustom(c: Context): Boolean = sp(c).getBoolean("useCustom", false)
    fun setSettings(c: Context, mode: String, volume: Int, useCustom: Boolean) =
        sp(c).edit().putString("mode", mode).putInt("volume", volume)
            .putBoolean("useCustom", useCustom).apply()

    fun soundUri(c: Context): String? = sp(c).getString("soundUri", null)
    fun soundTitle(c: Context): String? = sp(c).getString("soundTitle", null)
    fun setSound(c: Context, uri: String?, title: String?) =
        sp(c).edit().putString("soundUri", uri).putString("soundTitle", title).apply()

    fun playSound(c: Context) = mode(c) != "VIBE"
    fun playVibe(c: Context) = mode(c) != "SOUND"

    // ---- alarm screen palette (synced from web theme) ----
    fun setAlarmColors(c: Context, c1: String, c2: String, c3: String, ink: String) =
        sp(c).edit().putString("ac1", c1).putString("ac2", c2).putString("ac3", c3)
            .putString("aink", ink).apply()
    private fun parse(s: String?, def: Int): Int =
        try { android.graphics.Color.parseColor(s) } catch (e: Exception) { def }
    fun alarmColors(c: Context): IntArray = intArrayOf(
        parse(sp(c).getString("ac1", null), 0xFFD6C2FF.toInt()),
        parse(sp(c).getString("ac2", null), 0xFFFFC6E4.toInt()),
        parse(sp(c).getString("ac3", null), 0xFFFFDCC0.toInt())
    )
    fun alarmInk(c: Context): Int = parse(sp(c).getString("aink", null), 0xFF5B4A78.toInt())

    // ---- ids we scheduled (to cancel stale ones) ----
    fun scheduledIds(c: Context): List<Int> =
        (sp(c).getString("schedIds", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
    fun setScheduledIds(c: Context, ids: List<Int>) =
        sp(c).edit().putString("schedIds", ids.joinToString(",")).apply()

    // ---- completions done from the native alarm while app was away ----
    fun appendDone(c: Context, id: Int, date: String) {
        val arr = try { JSONArray(sp(c).getString("doneLog", "[]")) } catch (e: Exception) { JSONArray() }
        arr.put(JSONObject().put("id", id).put("date", date))
        sp(c).edit().putString("doneLog", arr.toString()).apply()
    }
    fun consumeDone(c: Context): String {
        val v = sp(c).getString("doneLog", "[]") ?: "[]"
        sp(c).edit().remove("doneLog").apply()
        return v
    }

    fun todayKey(): String {
        val cal = Calendar.getInstance()
        return String.format(
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}
