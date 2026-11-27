package com.airwise.app.data

import android.content.Context
import kotlinx.serialization.json.Json
import java.io.File

class Store(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("airwise", Context.MODE_PRIVATE)
    private val cacheFile get() = File(ctx.filesDir, "snapshot.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    var autoSync: Boolean
        get() = prefs.getBoolean("autoSync", true)
        set(v) = prefs.edit().putBoolean("autoSync", v).apply()

    var deviceAddress: String?
        get() = prefs.getString("deviceAddress", null)
        set(v) = prefs.edit().putString("deviceAddress", v).apply()

    var deviceName: String?
        get() = prefs.getString("deviceName", null)
        set(v) = prefs.edit().putString("deviceName", v).apply()

    var stepGoal: Int
        get() = prefs.getInt("stepGoal", 8000)
        set(v) = prefs.edit().putInt("stepGoal", v).apply()

    var sleepGoalMin: Int
        get() = prefs.getInt("sleepGoalMin", 480)
        set(v) = prefs.edit().putInt("sleepGoalMin", v).apply()

    var lastSignature: String?
        get() = prefs.getString("lastSignature", null)
        set(v) = prefs.edit().putString("lastSignature", v).apply()

    var lastBluetoothSyncMs: Long
        get() = prefs.getLong("lastBtSync", 0)
        set(v) = prefs.edit().putLong("lastBtSync", v).apply()

    val goals: Goals get() = Goals(stepGoal, sleepGoalMin)

    fun loadSnapshot(): Snapshot? = runCatching {
        if (cacheFile.exists()) json.decodeFromString<Snapshot>(cacheFile.readText()) else null
    }.getOrNull()

    fun saveSnapshot(s: Snapshot) {
        runCatching { cacheFile.writeText(json.encodeToString(Snapshot.serializer(), s)) }
    }
}
