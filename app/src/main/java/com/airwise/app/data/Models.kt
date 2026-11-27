package com.airwise.app.data

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class WorkoutKind(val label: String) {
    WALK("Walk"), RUN("Run"), BIKE("Cycling"), SWIM("Swim"), STRENGTH("Strength"), OTHER("Workout")
}

@Serializable
data class DaySummary(
    val date: String,
    val steps: Long = 0,
    val distanceM: Double = 0.0,
    val activeKcal: Double = 0.0,
    val totalKcal: Double = 0.0,
    val avgHr: Int? = null,
    val minHr: Int? = null,
    val maxHr: Int? = null,
    val restingHr: Int? = null,
    val hrvMs: Double? = null,
    val spo2Avg: Double? = null,
    val spo2Min: Double? = null,
    val respRate: Double? = null,
    val skinTempDelta: Double? = null,
) {
    val localDate: LocalDate get() = LocalDate.parse(date)
}

@Serializable
data class SleepSegment(val startMs: Long, val endMs: Long, val stage: Int) {
    companion object {
        const val AWAKE = 0
        const val LIGHT = 1
        const val DEEP = 2
        const val REM = 3
    }
}

@Serializable
data class SleepNight(
    val date: String,
    val startMs: Long,
    val endMs: Long,
    val asleepMin: Int,
    val awakeMin: Int,
    val lightMin: Int,
    val deepMin: Int,
    val remMin: Int,
    val hasStages: Boolean,
    val segments: List<SleepSegment> = emptyList(),
) {
    val localDate: LocalDate get() = LocalDate.parse(date)
    val inBedMin: Int get() = ((endMs - startMs) / 60_000).toInt()
    val efficiency: Double get() = if (inBedMin > 0) asleepMin * 100.0 / inBedMin else 0.0

    /** Minutes after midnight of the bedtime, shifted so that 23:00 -> 1380 and 01:00 -> 1500. */
    fun bedtimeMinutes(zone: ZoneId = ZoneId.systemDefault()): Int {
        val t = Instant.ofEpochMilli(startMs).atZone(zone)
        val m = t.hour * 60 + t.minute
        return if (m < 12 * 60) m + 24 * 60 else m
    }
}

@Serializable
data class Workout(
    val id: String,
    val kind: String,
    val name: String,
    val startMs: Long,
    val endMs: Long,
    val distanceM: Double? = null,
    val kcal: Double? = null,
    val avgHr: Int? = null,
    val maxHr: Int? = null,
    val steps: Long? = null,
) {
    val workoutKind: WorkoutKind get() = runCatching { WorkoutKind.valueOf(kind) }.getOrDefault(WorkoutKind.OTHER)
    val durationMin: Int get() = ((endMs - startMs) / 60_000).toInt()
    val localDate: LocalDate get() = Instant.ofEpochMilli(startMs).atZone(ZoneId.systemDefault()).toLocalDate()
}

@Serializable
data class HrPoint(val minuteOfDay: Int, val bpm: Int)

@Serializable
data class Snapshot(
    val days: List<DaySummary> = emptyList(),
    val sleeps: List<SleepNight> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val todayHr: List<HrPoint> = emptyList(),
    val vo2Max: Double? = null,
    val sources: List<String> = emptyList(),
    val latestDataMs: Long? = null,
    val syncedAt: Long = 0,
) {
    val today: DaySummary? get() = days.lastOrNull()
    val lastNight: SleepNight? get() = sleeps.maxByOrNull { it.endMs }
    val hasAnyData: Boolean
        get() = sleeps.isNotEmpty() || workouts.isNotEmpty() || days.any { it.steps > 0 || it.avgHr != null }

    /** Cheap fingerprint used to detect new data between syncs. */
    fun signature(): String =
        "${today?.steps}|${today?.maxHr}|${sleeps.size}|${lastNight?.endMs}|${workouts.size}|${workouts.maxOfOrNull { it.endMs }}"
}

enum class InsightKind { POSITIVE, ATTENTION, TIP }
enum class InsightCategory(val label: String) {
    SLEEP("Sleep"), ACTIVITY("Activity"), HEART("Heart"), RECOVERY("Recovery")
}

data class Insight(
    val kind: InsightKind,
    val category: InsightCategory,
    val title: String,
    val detail: String,
)

data class Goals(val steps: Int = 8000, val sleepMin: Int = 480)

data class Scores(val sleep: Int?, val readiness: Int?, val activity: Int?)
