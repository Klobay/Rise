package com.merqace.rise

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class CustomSound(val id: String, val name: String)

data class AppState(
    val alarms: List<Alarm> = emptyList(),
    val sounds: List<CustomSound> = emptyList(),
    val twelve: Boolean = false,
    val vibrate: Boolean = true,
    val defaultSound: String = Sounds.builtIn.first().id,
)

object Store {
    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val flow = MutableStateFlow(AppState())
    val state: StateFlow<AppState> get() = flow

    fun open(context: Context) {
        app = context.createDeviceProtectedStorageContext()
        prefs = app.getSharedPreferences("rise", Context.MODE_PRIVATE)
        val saved = prefs.getString("state", null)
        flow.value = saved?.let { runCatching { read(JSONObject(it)) }.getOrNull() } ?: AppState(twelve = !DateFormat.is24HourFormat(context))
    }

    @Synchronized
    fun update(change: (AppState) -> AppState) {
        val before = flow.value
        val after = change(before)
        if (after == before) return
        flow.value = after
        prefs.edit().putString("state", write(after).toString()).commit()
        if (after.alarms != before.alarms) {
            before.alarms.filter { old -> after.alarms.none { it.id == old.id } }.forEach { Scheduler.cancel(app, it.id) }
            Scheduler.sync(app)
        }
    }

    fun alarm(id: Int) = flow.value.alarms.find { it.id == id }

    fun change(id: Int, edit: (Alarm) -> Alarm) = update { s -> s.copy(alarms = s.alarms.map { if (it.id == id) edit(it) else it }) }

    fun put(alarm: Alarm) = update { s ->
        val known = s.alarms.any { it.id == alarm.id }
        s.copy(alarms = (if (known) s.alarms.map { if (it.id == alarm.id) alarm else it } else s.alarms + alarm).sortedWith(compareBy({ it.hour }, { it.minute }, { it.id })))
    }

    fun remove(id: Int) = update { s -> s.copy(alarms = s.alarms.filter { it.id != id }) }

    fun nextId() = (flow.value.alarms.maxOfOrNull { it.id } ?: 0) + 1

    private fun write(s: AppState) = JSONObject()
        .put("twelve", s.twelve)
        .put("vibrate", s.vibrate)
        .put("defaultSound", s.defaultSound)
        .put("sounds", JSONArray(s.sounds.map { JSONObject().put("id", it.id).put("name", it.name) }))
        .put("alarms", JSONArray(s.alarms.map {
            JSONObject().put("id", it.id).put("hour", it.hour).put("minute", it.minute).put("days", JSONArray(it.days.sorted()))
                .put("name", it.name).put("sound", it.sound).put("snooze", it.snooze).put("on", it.on).put("snoozedUntil", it.snoozedUntil)
        }))

    private fun read(o: JSONObject) = AppState(
        alarms = o.getJSONArray("alarms").objects().map {
            val days = it.getJSONArray("days")
            Alarm(it.getInt("id"), it.getInt("hour"), it.getInt("minute"), List(days.length(), days::getInt).toSet(), it.getString("name"), it.getString("sound"), it.getInt("snooze"), it.getBoolean("on"), it.optLong("snoozedUntil"))
        },
        sounds = o.getJSONArray("sounds").objects().map { CustomSound(it.getString("id"), it.getString("name")) },
        twelve = o.getBoolean("twelve"),
        vibrate = o.getBoolean("vibrate"),
        defaultSound = o.getString("defaultSound"),
    )

    private fun JSONArray.objects() = List(length(), ::getJSONObject)
}
