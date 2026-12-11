package com.joy.tapcount

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CounterItem(
    val id: Long,
    var name: String,
    var count: Int = 0,
    var step: Int = 1,
    var target: Int = 100
)

data class AppSettings(
    var activeId: Long = 1L,
    var vibrate: Boolean = true,
    var sound: Boolean = false,
    var volumeKeys: Boolean = true,
    var keepScreenOn: Boolean = false,
    var todayDate: String = "",
    var todayTotal: Int = 0,
    var allTimeTotal: Int = 0
)

object CounterStore {
    private const val PREFS = "tapcount_prefs"
    private const val KEY_LIST = "counters_json"
    private const val KEY_SETTINGS = "settings_json"

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun loadCounters(ctx: Context): ArrayList<CounterItem> {
        val list = ArrayList<CounterItem>()
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LIST, null)
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        CounterItem(
                            id = o.getLong("id"),
                            name = o.getString("name"),
                            count = o.optInt("count", 0),
                            step = o.optInt("step", 1).coerceAtLeast(1),
                            target = o.optInt("target", 0).coerceAtLeast(0)
                        )
                    )
                }
            } catch (_: Exception) {
            }
        }
        if (list.isEmpty()) {
            list.add(CounterItem(1L, "সাধারণ কাউন্ট", 0, 1, 100))
        }
        return list
    }

    fun saveCounters(ctx: Context, list: List<CounterItem>) {
        val arr = JSONArray()
        for (c in list) {
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("count", c.count)
                    put("step", c.step)
                    put("target", c.target)
                }
            )
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }

    fun loadSettings(ctx: Context): AppSettings {
        val today = todayKey()
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SETTINGS, null)
        val s = AppSettings(todayDate = today)
        if (!raw.isNullOrBlank()) {
            try {
                val o = JSONObject(raw)
                s.activeId = o.optLong("activeId", 1L)
                s.vibrate = o.optBoolean("vibrate", true)
                s.sound = o.optBoolean("sound", false)
                s.volumeKeys = o.optBoolean("volumeKeys", true)
                s.keepScreenOn = o.optBoolean("keepScreenOn", false)
                val savedDate = o.optString("todayDate", today)
                s.todayTotal = if (savedDate == today) o.optInt("todayTotal", 0) else 0
                s.todayDate = today
                s.allTimeTotal = o.optInt("allTimeTotal", 0)
            } catch (_: Exception) {
            }
        }
        return s
    }

    fun saveSettings(ctx: Context, s: AppSettings) {
        val o = JSONObject().apply {
            put("activeId", s.activeId)
            put("vibrate", s.vibrate)
            put("sound", s.sound)
            put("volumeKeys", s.volumeKeys)
            put("keepScreenOn", s.keepScreenOn)
            put("todayDate", s.todayDate)
            put("todayTotal", s.todayTotal)
            put("allTimeTotal", s.allTimeTotal)
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, o.toString())
            .apply()
    }
}
