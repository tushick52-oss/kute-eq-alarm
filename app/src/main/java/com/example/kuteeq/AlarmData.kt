package com.example.kuteeq

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class AlarmItem(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val enabled: Boolean = true,
    val vibrate: Boolean = true,
    val repeatDays: Set<Int> = emptySet(),
    val soundUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun timeText(): String = "%02d:%02d".format(hour, minute)

    fun repeatText(): String {
        if (repeatDays.isEmpty()) return "Once"
        val names = mapOf(1 to "Sun", 2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat")
        return listOf(2, 3, 4, 5, 6, 7, 1).filter { it in repeatDays }.joinToString(" ") { names.getValue(it) }
    }

    fun nextTrigger(from: Calendar = Calendar.getInstance()): Long {
        fun at(dayOffset: Int): Calendar {
            val cal = from.clone() as Calendar
            cal.add(Calendar.DAY_OF_YEAR, dayOffset)
            cal.set(Calendar.HOUR_OF_DAY, hour)
            cal.set(Calendar.MINUTE, minute)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal
        }
        if (repeatDays.isEmpty()) {
            val cal = at(0)
            if (cal.timeInMillis <= from.timeInMillis) cal.add(Calendar.DAY_OF_YEAR, 1)
            return cal.timeInMillis
        }
        for (offset in 0..7) {
            val cal = at(offset)
            if (cal.timeInMillis > from.timeInMillis && cal.get(Calendar.DAY_OF_WEEK) in repeatDays) {
                return cal.timeInMillis
            }
        }
        return at(1).timeInMillis
    }
}

object AlarmStore {
    private const val PREFS = "kute_eq_alarms"
    private const val KEY = "alarms_json_v1"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): List<AlarmItem> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val daysArr = o.optJSONArray("repeatDays") ?: JSONArray()
                val days = (0 until daysArr.length())
                    .map { daysArr.optInt(it) }
                    .filter { it in 1..7 }
                    .toSet()
                AlarmItem(
                    id = o.optLong("id", (i + 1).toLong()),
                    hour = o.optInt("hour", 7).coerceIn(0, 23),
                    minute = o.optInt("minute", 0).coerceIn(0, 59),
                    label = o.optString("label", ""),
                    enabled = o.optBoolean("enabled", true),
                    vibrate = o.optBoolean("vibrate", true),
                    repeatDays = days,
                    soundUri = o.optString("soundUri", "").ifBlank { null },
                    createdAt = o.optLong("createdAt", 0L)
                )
            }.sortedWith(compareBy<AlarmItem> { it.hour }.thenBy { it.minute }.thenBy { it.createdAt })
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, alarms: List<AlarmItem>) {
        val arr = JSONArray()
        alarms.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("hour", a.hour)
                put("minute", a.minute)
                put("label", a.label)
                put("enabled", a.enabled)
                put("vibrate", a.vibrate)
                put("repeatDays", JSONArray(a.repeatDays.sorted()))
                put("soundUri", a.soundUri ?: "")
                put("createdAt", a.createdAt)
            })
        }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
    }

    fun add(
        context: Context,
        hour: Int,
        minute: Int,
        label: String,
        repeatDays: Set<Int>,
        vibrate: Boolean,
        soundUri: String?
    ): AlarmItem {
        val item = AlarmItem(
            id = System.currentTimeMillis(),
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            label = label.trim(),
            enabled = true,
            vibrate = vibrate,
            repeatDays = repeatDays.filter { it in 1..7 }.toSet(),
            soundUri = soundUri
        )
        save(context, load(context) + item)
        return item
    }

    fun update(context: Context, alarm: AlarmItem) {
        save(context, load(context).map { if (it.id == alarm.id) alarm else it })
    }

    fun setEnabled(context: Context, alarm: AlarmItem) = update(context, alarm)

    fun delete(context: Context, id: Long) {
        save(context, load(context).filter { it.id != id })
    }

    fun find(context: Context, id: Long): AlarmItem? = load(context).firstOrNull { it.id == id }
}
