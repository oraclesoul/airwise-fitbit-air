package com.airwise.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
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
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Percentage
import androidx.health.connect.client.units.TemperatureDelta
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Debug-only: writes 30 days of realistic fake band data into Health Connect for testing. */
class SeedActivity : ComponentActivity() {
    private val types = listOf(
        StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class, TotalCaloriesBurnedRecord::class,
        HeartRateRecord::class, RestingHeartRateRecord::class, HeartRateVariabilityRmssdRecord::class,
        OxygenSaturationRecord::class, RespiratoryRateRecord::class, SkinTemperatureRecord::class,
        SleepSessionRecord::class, ExerciseSessionRecord::class, Vo2MaxRecord::class,
    )

    private val launcher = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        lifecycleScope.launch {
            runCatching { seed() }.onFailure { Log.e("Seed", "failed", it) }
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("sync", false)) {
            com.airwise.app.sync.SyncScheduler.onBluetoothConnected(this)
            finish()
            return
        }
        launcher.launch(types.map { HealthPermission.getWritePermission(it) }.toSet())
    }

    private suspend fun seed() {
        val client = HealthConnectClient.getOrCreate(this)
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val rnd = Random(7)
        val recs = mutableListOf<Record>()
        fun md() = Metadata.autoRecorded(Device(type = Device.TYPE_WATCH))
        fun off(i: Instant) = zone.rules.getOffset(i)
        types.forEach { client.deleteRecords(it, TimeRangeFilter.between(now.minus(Duration.ofDays(60)), now.plus(Duration.ofDays(2)))) }

        data class W(val type: Int, val start: Instant, val min: Long)
        val workouts = mutableListOf<W>()
        for (d in 29 downTo 0) {
            val ds = LocalDate.now(zone).minusDays(d.toLong()).atStartOfDay(zone).toInstant()
            when (d % 7) {
                1 -> workouts += W(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ds.plus(Duration.ofHours(18)), 38)
                3 -> workouts += W(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ds.plus(Duration.ofHours(7)), 50)
                5 -> workouts += W(ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ds.plus(Duration.ofHours(17)), 55)
                2 -> workouts += W(ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ds.plus(Duration.ofHours(19)), 40)
                4 -> workouts += W(ExerciseSessionRecord.EXERCISE_TYPE_WALKING, ds.plus(Duration.ofHours(8)), 45)
            }
            if (d == 0) workouts += W(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, now.minus(Duration.ofHours(3)), 32)
        }

        for (d in 29 downTo 0) {
            val ds = LocalDate.now(zone).minusDays(d.toLong()).atStartOfDay(zone).toInstant()

            for (h in 0 until 24) {
                val s = ds.plus(Duration.ofHours(h.toLong()))
                val e = s.plus(Duration.ofHours(1))
                if (e > now) break
                val awake = h in 7..22
                val steps = if (awake) rnd.nextLong(150, 900) else 0L
                if (steps > 0) {
                    recs += StepsRecord(s, off(s), e, off(e), steps, md())
                    recs += DistanceRecord(s, off(s), e, off(e), Length.meters(steps * 0.74), md())
                    recs += ActiveCaloriesBurnedRecord(s, off(s), e, off(e), Energy.kilocalories(steps * 0.045), md())
                }
                recs += TotalCaloriesBurnedRecord(s, off(s), e, off(e), Energy.kilocalories(70.0 + steps * 0.045), md())
                val samples = (0 until 12).map { i ->
                    val t = s.plus(Duration.ofMinutes(i * 5L))
                    val inWorkout = workouts.any { t >= it.start && t < it.start.plus(Duration.ofMinutes(it.min)) }
                    val base = if (awake) 74 else 56
                    HeartRateRecord.Sample(t, (base + (if (inWorkout) 70 else 0) + rnd.nextInt(-5, 8)).toLong())
                }
                recs += HeartRateRecord(s, off(s), e, off(e), samples, md())
            }

            // Sleep gets shorter and vitals drift over the last 3 days so the insights have something to flag
            val wake = ds.plus(Duration.ofMinutes(6 * 60L + 40 + rnd.nextLong(-20, 30)))
            if (wake < now) {
                val recent = d < 3
                val bed = wake.minus(Duration.ofMinutes((if (recent) 5 * 60L + 40 else 7 * 60L + 15) + rnd.nextLong(-15, 25)))
                var t = bed
                val stages = mutableListOf<SleepSessionRecord.Stage>()
                val plan = listOf(
                    SleepSessionRecord.STAGE_TYPE_LIGHT to 25L, SleepSessionRecord.STAGE_TYPE_DEEP to 45L,
                    SleepSessionRecord.STAGE_TYPE_LIGHT to 30L, SleepSessionRecord.STAGE_TYPE_REM to 20L,
                    SleepSessionRecord.STAGE_TYPE_AWAKE to 5L, SleepSessionRecord.STAGE_TYPE_LIGHT to 40L,
                    SleepSessionRecord.STAGE_TYPE_DEEP to 25L, SleepSessionRecord.STAGE_TYPE_REM to 30L,
                    SleepSessionRecord.STAGE_TYPE_LIGHT to 35L, SleepSessionRecord.STAGE_TYPE_REM to 35L,
                    SleepSessionRecord.STAGE_TYPE_AWAKE to 4L, SleepSessionRecord.STAGE_TYPE_LIGHT to 60L,
                )
                for ((stage, mins) in plan) {
                    if (t >= wake) break
                    val end = minOf(t.plus(Duration.ofMinutes(mins)), wake)
                    stages += SleepSessionRecord.Stage(t, end, stage)
                    t = end
                }
                if (t < wake) stages += SleepSessionRecord.Stage(t, wake, SleepSessionRecord.STAGE_TYPE_LIGHT)
                recs += SleepSessionRecord(
                    startTime = bed, startZoneOffset = off(bed), endTime = wake, endZoneOffset = off(wake),
                    metadata = md(), title = "Sleep", stages = stages,
                )

                val rt = wake.minus(Duration.ofHours(2))
                recs += RestingHeartRateRecord(rt, off(rt), (if (recent) 63 else 57 + rnd.nextInt(-1, 2)).toLong(), md())
                recs += HeartRateVariabilityRmssdRecord(rt, off(rt), if (recent) 34.0 else 48.0 + rnd.nextInt(-4, 5), md())
                recs += OxygenSaturationRecord(rt, off(rt), Percentage(95.5 + rnd.nextDouble(-1.0, 1.5)), md())
                recs += RespiratoryRateRecord(rt, off(rt), 14.5 + rnd.nextDouble(-0.6, 0.8), md())
                recs += SkinTemperatureRecord(
                    startTime = bed, startZoneOffset = off(bed), endTime = wake, endZoneOffset = off(wake),
                    metadata = md(), baseline = null,
                    deltas = listOf(SkinTemperatureRecord.Delta(rt, TemperatureDelta.celsius(rnd.nextDouble(-0.4, 0.5)))),
                    measurementLocation = SkinTemperatureRecord.MEASUREMENT_LOCATION_WRIST,
                )
            }
        }

        workouts.filter { it.start.plus(Duration.ofMinutes(it.min)) <= now }.forEach { w ->
            val e = w.start.plus(Duration.ofMinutes(w.min))
            recs += ExerciseSessionRecord(
                startTime = w.start, startZoneOffset = off(w.start), endTime = e, endZoneOffset = off(e),
                metadata = md(), exerciseType = w.type,
            )
            val perMin = when (w.type) {
                ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> 165.0
                ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> 330.0
                ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> 28.0
                else -> 0.0
            }
            if (perMin > 0) recs += DistanceRecord(w.start, off(w.start), e, off(e), Length.meters(w.min * perMin), md())
        }
        recs += Vo2MaxRecord(
            time = now.minus(Duration.ofDays(2)), zoneOffset = off(now), metadata = md(),
            vo2MillilitersPerMinuteKilogram = 44.0, measurementMethod = Vo2MaxRecord.MEASUREMENT_METHOD_OTHER,
        )

        recs.chunked(500).forEach { client.insertRecords(it) }
        Log.i("Seed", "Inserted ${recs.size} records")
    }
}
