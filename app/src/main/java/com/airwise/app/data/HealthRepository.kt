package com.airwise.app.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.reflect.KClass

class HealthRepository(private val context: Context) {

    companion object {
        const val HC_PACKAGE = "com.google.android.apps.healthdata"

        private val readTypes: List<KClass<out Record>> = listOf(
            StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class,
            TotalCaloriesBurnedRecord::class, HeartRateRecord::class, RestingHeartRateRecord::class,
            HeartRateVariabilityRmssdRecord::class, OxygenSaturationRecord::class,
            RespiratoryRateRecord::class, SkinTemperatureRecord::class, SleepSessionRecord::class,
            ExerciseSessionRecord::class, Vo2MaxRecord::class,
        )

        val corePermissions: Set<String> = readTypes.map { HealthPermission.getReadPermission(it) }.toSet()

        fun sdkStatus(context: Context): Int = HealthConnectClient.getSdkStatus(context, HC_PACKAGE)

        private fun friendlySource(pkg: String): String = when (pkg) {
            "com.fitbit.FitbitMobile" -> "Fitbit"
            "com.google.android.apps.fitness" -> "Google Fit"
            "com.google.android.apps.health", "com.google.android.apps.healthdata" -> "Google Health"
            "com.google.android.apps.wear.companion" -> "Pixel Watch"
            "com.google.android.gms" -> "Phone (Google)"
            else -> pkg
        }
    }

    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun grantedPermissions(): Set<String> = client.permissionController.getGrantedPermissions()

    /** Core read permissions plus background read access when this device supports it. */
    suspend fun requestablePermissions(): Set<String> {
        val perms = corePermissions.toMutableSet()
        if (backgroundReadSupported()) perms += HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
        return perms
    }

    fun backgroundReadSupported(): Boolean = runCatching {
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    private suspend fun <T : Record> readAll(
        type: KClass<T>, start: Instant, end: Instant, pageSize: Int = 1000, maxRecords: Int = 30_000,
    ): List<T> {
        val out = ArrayList<T>()
        var token: String? = null
        do {
            val resp = client.readRecords(
                ReadRecordsRequest(type, TimeRangeFilter.between(start, end), pageSize = pageSize, pageToken = token),
            )
            out += resp.records
            token = resp.pageToken
        } while (token != null && out.size < maxRecords)
        return out
    }

    private suspend fun <T : Record> safeReadAll(
        type: KClass<T>, granted: Set<String>, start: Instant, end: Instant, pageSize: Int = 1000,
    ): List<T> {
        if (HealthPermission.getReadPermission(type) !in granted) return emptyList()
        return runCatching { readAll(type, start, end, pageSize) }.getOrDefault(emptyList())
    }

    suspend fun load(days: Int = 30): Snapshot {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val firstDay = today.minusDays(days - 1L)
        val now = Instant.now()
        val rangeStart = firstDay.atStartOfDay(zone).toInstant()
        val sleepStart = firstDay.minusDays(1).atStartOfDay(zone).toInstant()
        val granted = grantedPermissions()
        fun can(t: KClass<out Record>) = HealthPermission.getReadPermission(t) in granted

        val byDay = linkedMapOf<LocalDate, DaySummary>()
        for (i in 0 until days) {
            val d = firstDay.plusDays(i.toLong())
            byDay[d] = DaySummary(d.toString())
        }

        // Daily totals (Health Connect de-duplicates overlapping sources for us)
        val activityMetrics = buildSet {
            if (can(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
            if (can(DistanceRecord::class)) add(DistanceRecord.DISTANCE_TOTAL)
            if (can(ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (can(TotalCaloriesBurnedRecord::class)) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
        }
        if (activityMetrics.isNotEmpty()) {
            runCatching {
                client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = activityMetrics,
                        timeRangeFilter = TimeRangeFilter.between(
                            firstDay.atStartOfDay(), today.plusDays(1).atStartOfDay(),
                        ),
                        timeRangeSlicer = Period.ofDays(1),
                    ),
                )
            }.getOrDefault(emptyList()).forEach { g ->
                val d = g.startTime.toLocalDate()
                val cur = byDay[d] ?: return@forEach
                byDay[d] = cur.copy(
                    steps = g.result[StepsRecord.COUNT_TOTAL] ?: 0L,
                    distanceM = g.result[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: 0.0,
                    activeKcal = g.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0,
                    totalKcal = g.result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories ?: 0.0,
                )
            }
        }

        if (can(HeartRateRecord::class)) {
            runCatching {
                client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_MAX),
                        timeRangeFilter = TimeRangeFilter.between(
                            firstDay.atStartOfDay(), today.plusDays(1).atStartOfDay(),
                        ),
                        timeRangeSlicer = Period.ofDays(1),
                    ),
                )
            }.getOrDefault(emptyList()).forEach { g ->
                val d = g.startTime.toLocalDate()
                val cur = byDay[d] ?: return@forEach
                byDay[d] = cur.copy(
                    avgHr = g.result[HeartRateRecord.BPM_AVG]?.toInt(),
                    minHr = g.result[HeartRateRecord.BPM_MIN]?.toInt(),
                    maxHr = g.result[HeartRateRecord.BPM_MAX]?.toInt(),
                )
            }
        }

        fun Instant.day(): LocalDate = atZone(zone).toLocalDate()

        safeReadAll(RestingHeartRateRecord::class, granted, rangeStart, now).groupBy { it.time.day() }.forEach { (d, r) ->
            byDay[d]?.let { byDay[d] = it.copy(restingHr = r.map { x -> x.beatsPerMinute }.average().toInt()) }
        }
        safeReadAll(HeartRateVariabilityRmssdRecord::class, granted, rangeStart, now).groupBy { it.time.day() }.forEach { (d, r) ->
            byDay[d]?.let { byDay[d] = it.copy(hrvMs = r.map { x -> x.heartRateVariabilityMillis }.average()) }
        }
        safeReadAll(OxygenSaturationRecord::class, granted, rangeStart, now).groupBy { it.time.day() }.forEach { (d, r) ->
            val v = r.map { x -> x.percentage.value }
            byDay[d]?.let { byDay[d] = it.copy(spo2Avg = v.average(), spo2Min = v.min()) }
        }
        safeReadAll(RespiratoryRateRecord::class, granted, rangeStart, now).groupBy { it.time.day() }.forEach { (d, r) ->
            byDay[d]?.let { byDay[d] = it.copy(respRate = r.map { x -> x.rate }.average()) }
        }
        safeReadAll(SkinTemperatureRecord::class, granted, rangeStart, now)
            .flatMap { rec -> rec.deltas.map { it.time.day() to it.delta.inCelsius } }
            .groupBy({ it.first }, { it.second })
            .forEach { (d, v) -> byDay[d]?.let { byDay[d] = it.copy(skinTempDelta = v.average()) } }

        val sources = linkedSetOf<String>()

        // Sleep: pick the longest session per wake-up date as the main sleep
        val sleepRecords = safeReadAll(SleepSessionRecord::class, granted, sleepStart, now)
        sleepRecords.forEach { sources += friendlySource(it.metadata.dataOrigin.packageName) }
        val sleeps = sleepRecords.groupBy { it.endTime.day() }.mapNotNull { (d, list) ->
            val main = list.maxByOrNull { it.endTime.toEpochMilli() - it.startTime.toEpochMilli() } ?: return@mapNotNull null
            toSleepNight(d, main)
        }.filter { it.inBedMin >= 30 }.sortedBy { it.endMs }

        // Workouts
        val sessions = safeReadAll(ExerciseSessionRecord::class, granted, rangeStart, now)
        val workouts = sessions.map { s ->
            sources += friendlySource(s.metadata.dataOrigin.packageName)
            val metrics = buildSet {
                if (can(DistanceRecord::class)) add(DistanceRecord.DISTANCE_TOTAL)
                if (can(ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                if (can(TotalCaloriesBurnedRecord::class)) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
                if (can(HeartRateRecord::class)) { add(HeartRateRecord.BPM_AVG); add(HeartRateRecord.BPM_MAX) }
                if (can(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
            }
            val agg = if (metrics.isEmpty()) null else runCatching {
                client.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(s.startTime, s.endTime)))
            }.getOrNull()
            val kind = WorkoutMapper.kindOf(s.exerciseType)
            Workout(
                id = s.metadata.id,
                kind = kind.name,
                name = s.title?.takeIf { it.isNotBlank() } ?: WorkoutMapper.nameOf(s.exerciseType, kind),
                startMs = s.startTime.toEpochMilli(),
                endMs = s.endTime.toEpochMilli(),
                distanceM = agg?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters,
                kcal = agg?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories
                    ?: agg?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories,
                avgHr = agg?.get(HeartRateRecord.BPM_AVG)?.toInt(),
                maxHr = agg?.get(HeartRateRecord.BPM_MAX)?.toInt(),
                steps = agg?.get(StepsRecord.COUNT_TOTAL),
            )
        }.sortedByDescending { it.startMs }

        // Today's heart-rate curve in 15 minute buckets
        val dayStart = today.atStartOfDay(zone).toInstant()
        val hrRecords = safeReadAll(HeartRateRecord::class, granted, dayStart, now, pageSize = 5000)
        val hrSamples = hrRecords.flatMap { it.samples }
        val todayHr = hrSamples
            .groupBy { (it.time.atZone(zone).let { t -> t.hour * 60 + t.minute }) / 15 }
            .map { (bucket, v) -> HrPoint(bucket * 15, v.map { it.beatsPerMinute }.average().toInt()) }
            .sortedBy { it.minuteOfDay }

        var latest = hrSamples.maxOfOrNull { it.time.toEpochMilli() }

        if (can(StepsRecord::class)) {
            runCatching {
                val steps = readAll(StepsRecord::class, now.minusSeconds(3 * 24 * 3600L), now, pageSize = 500, maxRecords = 500)
                steps.forEach { sources += friendlySource(it.metadata.dataOrigin.packageName) }
                steps.maxOfOrNull { it.endTime.toEpochMilli() }?.let { latest = maxOf(latest ?: 0L, it) }
            }
        }

        val vo2 = safeReadAll(Vo2MaxRecord::class, granted, rangeStart, now).maxByOrNull { it.time }
            ?.vo2MillilitersPerMinuteKilogram

        return Snapshot(
            days = byDay.values.toList(),
            sleeps = sleeps,
            workouts = workouts,
            todayHr = todayHr,
            vo2Max = vo2,
            sources = sources.toList(),
            latestDataMs = latest,
            syncedAt = System.currentTimeMillis(),
        )
    }

    private fun toSleepNight(date: LocalDate, rec: SleepSessionRecord): SleepNight {
        val segments = rec.stages.map {
            val stage = when (it.stage) {
                SleepSessionRecord.STAGE_TYPE_DEEP -> SleepSegment.DEEP
                SleepSessionRecord.STAGE_TYPE_REM -> SleepSegment.REM
                SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
                SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> SleepSegment.AWAKE
                else -> SleepSegment.LIGHT
            }
            SleepSegment(it.startTime.toEpochMilli(), it.endTime.toEpochMilli(), stage)
        }
        fun minutes(stage: Int) = (segments.filter { it.stage == stage }.sumOf { it.endMs - it.startMs } / 60_000).toInt()
        val total = ((rec.endTime.toEpochMilli() - rec.startTime.toEpochMilli()) / 60_000).toInt()
        val hasStages = segments.any { it.stage == SleepSegment.DEEP || it.stage == SleepSegment.REM }
        return if (segments.isEmpty()) {
            SleepNight(date.toString(), rec.startTime.toEpochMilli(), rec.endTime.toEpochMilli(), total, 0, total, 0, 0, false)
        } else {
            val awake = minutes(SleepSegment.AWAKE)
            SleepNight(
                date = date.toString(),
                startMs = rec.startTime.toEpochMilli(),
                endMs = rec.endTime.toEpochMilli(),
                asleepMin = minutes(SleepSegment.LIGHT) + minutes(SleepSegment.DEEP) + minutes(SleepSegment.REM),
                awakeMin = awake,
                lightMin = minutes(SleepSegment.LIGHT),
                deepMin = minutes(SleepSegment.DEEP),
                remMin = minutes(SleepSegment.REM),
                hasStages = hasStages,
                segments = segments,
            )
        }
    }
}

object WorkoutMapper {
    fun kindOf(type: Int): WorkoutKind = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> WorkoutKind.WALK
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> WorkoutKind.RUN
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> WorkoutKind.BIKE
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> WorkoutKind.SWIM
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> WorkoutKind.STRENGTH
        else -> WorkoutKind.OTHER
    }

    fun nameOf(type: Int, kind: WorkoutKind): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Treadmill run"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Indoor cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> "Pool swim"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Open-water swim"
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Weightlifting"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hike"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Rowing"
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Pilates"
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Dance"
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING -> "Stair climbing"
        else -> kind.label
    }
}
