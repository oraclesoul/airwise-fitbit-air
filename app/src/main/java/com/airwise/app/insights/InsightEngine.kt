package com.airwise.app.insights

import com.airwise.app.data.DaySummary
import com.airwise.app.data.Fmt
import com.airwise.app.data.Goals
import com.airwise.app.data.Insight
import com.airwise.app.data.InsightCategory.ACTIVITY
import com.airwise.app.data.InsightCategory.HEART
import com.airwise.app.data.InsightCategory.RECOVERY
import com.airwise.app.data.InsightCategory.SLEEP
import com.airwise.app.data.InsightKind
import com.airwise.app.data.InsightKind.ATTENTION
import com.airwise.app.data.InsightKind.POSITIVE
import com.airwise.app.data.InsightKind.TIP
import com.airwise.app.data.Scores
import com.airwise.app.data.SleepNight
import com.airwise.app.data.Snapshot
import com.airwise.app.data.Workout
import com.airwise.app.data.WorkoutKind
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

object InsightEngine {

    private fun clamp(v: Double, lo: Double = 0.0, hi: Double = 1.0) = v.coerceIn(lo, hi)

    private fun median(v: List<Double>): Double? {
        if (v.isEmpty()) return null
        val s = v.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    private fun stdDev(v: List<Double>): Double {
        if (v.size < 2) return 0.0
        val m = v.average()
        return sqrt(v.sumOf { (it - m) * (it - m) } / v.size)
    }

    fun sleepScore(n: SleepNight, goalMin: Int): Int {
        val duration = clamp(n.asleepMin.toDouble() / goalMin) * 50
        val stages = if (n.hasStages && n.asleepMin > 0) {
            clamp(n.deepMin.toDouble() / n.asleepMin / 0.15) * 15 + clamp(n.remMin.toDouble() / n.asleepMin / 0.20) * 15
        } else 20.0
        val efficiency = clamp((n.efficiency - 70) / 20) * 20
        return (duration + stages + efficiency).roundToInt().coerceIn(0, 100)
    }

    fun scores(s: Snapshot, goals: Goals): Scores {
        val night = s.lastNight
        val sleep = night?.let { sleepScore(it, goals.sleepMin) }
        return Scores(sleep, readiness(s, goals, sleep), weeklyActivityScore(s, goals))
    }

    private fun recentDays(s: Snapshot, count: Int, includeToday: Boolean = false): List<DaySummary> {
        val days = if (includeToday) s.days else s.days.dropLast(1)
        return days.takeLast(count)
    }

    private fun weeklyActivityScore(s: Snapshot, goals: Goals): Int? {
        val days = recentDays(s, 7)
        if (days.none { it.steps > 0 }) return null
        val stepPart = days.map { clamp(it.steps.toDouble() / goals.steps) }.average() * 60
        val minutes = workoutsBetween(s, LocalDate.now().minusDays(6), LocalDate.now()).sumOf { it.durationMin }
        return (stepPart + clamp(minutes / 150.0) * 40).roundToInt()
    }

    private fun readiness(s: Snapshot, goals: Goals, sleepScore: Int?): Int? {
        val parts = mutableListOf<Pair<Double, Double>>()
        sleepScore?.let { parts += it.toDouble() to 0.4 }

        val hrvRecent = s.days.takeLast(2).mapNotNull { it.hrvMs }.lastOrNull()
        val hrvBase = median(s.days.dropLast(2).mapNotNull { it.hrvMs })
        if (hrvRecent != null && hrvBase != null && s.days.dropLast(2).count { it.hrvMs != null } >= 5) {
            parts += clamp(70 + (hrvRecent / hrvBase - 1) * 150, 0.0, 100.0) to 0.25
        }
        val rhrRecent = s.days.takeLast(2).mapNotNull { it.restingHr }.lastOrNull()
        val rhrBase = median(s.days.dropLast(2).mapNotNull { it.restingHr?.toDouble() })
        if (rhrRecent != null && rhrBase != null && s.days.dropLast(2).count { it.restingHr != null } >= 5) {
            parts += clamp(75 - (rhrRecent - rhrBase) * 12, 0.0, 100.0) to 0.25
        }
        if (parts.isEmpty()) return null
        val yesterday = LocalDate.now().minusDays(1)
        val load = s.workouts.filter { it.localDate == yesterday }.sumOf { it.durationMin }
        parts += (if (load > 90) 55.0 else 80.0) to 0.1
        val w = parts.sumOf { it.second }
        return (parts.sumOf { it.first * it.second } / w).roundToInt().coerceIn(0, 100)
    }

    private fun workoutsBetween(s: Snapshot, from: LocalDate, to: LocalDate): List<Workout> =
        s.workouts.filter { !it.localDate.isBefore(from) && !it.localDate.isAfter(to) }

    fun analyze(s: Snapshot, goals: Goals): List<Insight> {
        val out = mutableListOf<Insight>()
        fun add(kind: InsightKind, cat: com.airwise.app.data.InsightCategory, title: String, detail: String) {
            out += Insight(kind, cat, title, detail)
        }
        val today = LocalDate.now()

        // ---- Sleep ----
        val nights = s.sleeps.filter { !it.localDate.isBefore(today.minusDays(6)) }
        if (nights.size >= 3) {
            val avg = nights.map { it.asleepMin }.average()
            val goal = goals.sleepMin
            when {
                avg >= goal - 20 -> add(POSITIVE, SLEEP, "Sleep goal on track",
                    "You averaged ${Fmt.duration(avg.roundToInt())} over the last ${nights.size} nights, right around your ${Fmt.duration(goal)} goal.")
                avg < goal - 60 -> add(ATTENTION, SLEEP, "You're building a sleep debt",
                    "Averaging ${Fmt.duration(avg.roundToInt())} a night is about ${Fmt.duration(((goal - avg) * nights.size).roundToInt())} short of your goal this week. Try moving bedtime 30 minutes earlier.")
                else -> add(TIP, SLEEP, "Slightly under your sleep goal",
                    "You averaged ${Fmt.duration(avg.roundToInt())}. A little earlier bedtime would close the gap to ${Fmt.duration(goal)}.")
            }

            val bedtimes = nights.map { it.bedtimeMinutes().toDouble() }
            val sd = stdDev(bedtimes)
            if (nights.size >= 4) {
                if (sd <= 30) add(POSITIVE, SLEEP, "Consistent bedtime",
                    "Your bedtime stayed within about ±${sd.roundToInt()} min. A steady schedule is one of the best things for sleep quality.")
                else if (sd >= 60) add(ATTENTION, SLEEP, "Irregular sleep schedule",
                    "Your bedtime varied by about ±${sd.roundToInt()} min this week. Aim for the same bedtime and wake-up time, even on weekends.")
            }
            val meanBed = bedtimes.average()
            if (meanBed > 24 * 60 + 45) add(TIP, SLEEP, "Late average bedtime",
                "You typically fall asleep around ${Fmt.bedtime(meanBed)}. Going to bed earlier makes it easier to get full deep sleep.")

            val staged = nights.filter { it.hasStages && it.asleepMin > 0 }
            if (staged.size >= 3) {
                val deep = staged.sumOf { it.deepMin }.toDouble() / staged.sumOf { it.asleepMin } * 100
                val rem = staged.sumOf { it.remMin }.toDouble() / staged.sumOf { it.asleepMin } * 100
                if (deep >= 13) add(POSITIVE, SLEEP, "Healthy deep sleep",
                    "Deep sleep made up ${deep.roundToInt()}% of your night, within the typical 13–23% range.")
                else add(ATTENTION, SLEEP, "Low deep sleep",
                    "Only ${deep.roundToInt()}% of your sleep was deep (typical 13–23%). Cooler room, no late caffeine or alcohol, and earlier exercise can help.")
                if (rem >= 18) add(POSITIVE, SLEEP, "Good REM sleep",
                    "REM was ${rem.roundToInt()}% of your sleep, which supports memory and mood.")
                else add(TIP, SLEEP, "REM sleep is on the low side",
                    "REM was ${rem.roundToInt()}% (typical 20–25%). Consistent wake times and limiting alcohol tend to help.")
            }
            val eff = nights.map { it.efficiency }.average()
            if (eff < 85) add(ATTENTION, SLEEP, "Restless nights",
                "You were asleep for only ${eff.roundToInt()}% of the time in bed. Time awake adds up — keep the bedroom dark and quiet and avoid screens in bed.")
            else if (eff >= 92) add(POSITIVE, SLEEP, "Efficient sleeper",
                "You fell asleep quickly and stayed asleep — ${eff.roundToInt()}% sleep efficiency.")
        }
        s.lastNight?.takeIf { it.localDate >= today.minusDays(1) }?.let { n ->
            if (n.asleepMin < 360) add(ATTENTION, SLEEP, "Short night",
                "You slept ${Fmt.duration(n.asleepMin)} last night. Go easy on intense training today and aim for an early night.")
        }

        // ---- Activity ----
        val week = recentDays(s, 7)
        if (week.count { it.steps > 0 } >= 3) {
            val avg = week.map { it.steps }.average()
            val hit = week.count { it.steps >= goals.steps }
            when {
                avg >= goals.steps -> add(POSITIVE, ACTIVITY, "Step goal crushed",
                    "You averaged ${Fmt.number(avg.toLong())} steps a day and hit your ${Fmt.number(goals.steps.toLong())} goal on $hit of ${week.size} days.")
                avg < goals.steps * 0.6 -> add(ATTENTION, ACTIVITY, "Low daily movement",
                    "You averaged ${Fmt.number(avg.toLong())} steps a day. Short 10-minute walks after meals are an easy way to add 2,000+ steps.")
                else -> add(TIP, ACTIVITY, "Close to your step goal",
                    "You averaged ${Fmt.number(avg.toLong())} steps and hit the goal on $hit of ${week.size} days. A little extra walking will get you there.")
            }
            val sedentary = week.count { it.steps in 1..2999 }
            if (sedentary >= 2) add(ATTENTION, ACTIVITY, "Very quiet days",
                "$sedentary days this week had under 3,000 steps. Break up long sitting spells with a short walk each hour.")
        }

        val w1 = workoutsBetween(s, today.minusDays(6), today)
        val w0 = workoutsBetween(s, today.minusDays(13), today.minusDays(7))
        val minutes1 = w1.sumOf { it.durationMin }
        val minutes0 = w0.sumOf { it.durationMin }
        if (s.workouts.isNotEmpty() || s.days.any { it.steps > 0 }) {
            when {
                minutes1 >= 150 -> add(POSITIVE, ACTIVITY, "Hit the weekly exercise target",
                    "$minutes1 minutes of workouts in the last 7 days — above the 150 minutes recommended by the WHO.")
                minutes1 >= 75 -> add(TIP, ACTIVITY, "Halfway to the weekly target",
                    "$minutes1 minutes of workouts this week. ${150 - minutes1} more minutes reaches the recommended 150.")
                else -> add(ATTENTION, ACTIVITY, "Few workouts this week",
                    "Only $minutes1 minutes of recorded workouts in the last 7 days. Aim for 150 minutes of moderate activity.")
            }
            val strength = w1.count { it.workoutKind == WorkoutKind.STRENGTH }
            if (strength >= 2) add(POSITIVE, ACTIVITY, "Strength training on point",
                "$strength strength sessions this week meets the 2-per-week guideline for muscle health.")
            else add(TIP, ACTIVITY, "Add strength training",
                if (strength == 0) "No strength sessions this week. Two sessions a week protects muscle, bones and metabolism."
                else "1 strength session this week — one more would reach the 2-per-week guideline.")
            val kinds = w1.map { it.workoutKind }.toSet().size
            if (kinds >= 3) add(POSITIVE, ACTIVITY, "Great workout variety",
                "You mixed $kinds different activity types this week, which balances fitness and lowers injury risk.")
            if (minutes0 >= 60 && minutes1 > minutes0 * 1.4) add(ATTENTION, ACTIVITY, "Training load jumped",
                "Your workout time rose from $minutes0 to $minutes1 minutes week over week. Increase gradually (≤ 10–30%) and schedule a rest day.")
            if (minutes0 >= 60 && minutes1 > minutes0 * 1.05 && minutes1 <= minutes0 * 1.4) add(POSITIVE, ACTIVITY, "Steady progress",
                "Workout time grew from $minutes0 to $minutes1 minutes — a healthy, gradual build.")
        }
        if (s.workouts.isNotEmpty() && s.workouts.none { it.localDate >= today.minusDays(13) }) {
            add(TIP, ACTIVITY, "Time to get moving", "No workouts in the last two weeks. Start with a 20-minute brisk walk today.")
        }

        // ---- Heart & body ----
        val prior = s.days.dropLast(3)
        val last3 = s.days.takeLast(3)
        val rhrBase = median(prior.mapNotNull { it.restingHr?.toDouble() })
        val rhrNow = last3.mapNotNull { it.restingHr }.takeIf { it.isNotEmpty() }?.average()
        if (rhrBase != null && rhrNow != null && prior.count { it.restingHr != null } >= 5) {
            val d = rhrNow - rhrBase
            if (d >= 4) add(ATTENTION, HEART, "Resting heart rate is up",
                "${rhrNow.roundToInt()} bpm vs your usual ${rhrBase.roundToInt()} bpm. Poor sleep, stress, alcohol, dehydration or an oncoming illness can raise it — take it easy.")
            else if (d <= -1.5) add(POSITIVE, HEART, "Resting heart rate improving",
                "${rhrNow.roundToInt()} bpm, down ${abs(d).roundToInt()} from your usual ${rhrBase.roundToInt()} — a sign of improving fitness and recovery.")
            else add(POSITIVE, HEART, "Resting heart rate is steady",
                "Holding at ${rhrNow.roundToInt()} bpm, in line with your ${rhrBase.roundToInt()} bpm baseline.")
        }
        val hrvBase = median(prior.mapNotNull { it.hrvMs })
        val hrvNow = last3.mapNotNull { it.hrvMs }.takeIf { it.isNotEmpty() }?.average()
        if (hrvBase != null && hrvNow != null && prior.count { it.hrvMs != null } >= 5) {
            val r = hrvNow / hrvBase
            if (r <= 0.88) add(ATTENTION, HEART, "HRV is below your baseline",
                "${hrvNow.roundToInt()} ms vs ${hrvBase.roundToInt()} ms usual. Lower HRV signals stress or incomplete recovery — prioritise rest and sleep.")
            else if (r >= 1.08) add(POSITIVE, HEART, "HRV is trending up",
                "${hrvNow.roundToInt()} ms vs ${hrvBase.roundToInt()} ms usual — your body is recovering well.")
        }
        val spo2 = s.days.takeLast(7).mapNotNull { it.spo2Avg }
        if (spo2.isNotEmpty()) {
            val avg = spo2.average()
            val dip = s.days.takeLast(7).mapNotNull { it.spo2Min }.minOrNull()
            if (avg < 94 || (dip != null && dip < 90)) add(ATTENTION, HEART, "Blood oxygen dips",
                "Average SpO₂ ${"%.1f".format(avg)}%${dip?.let { ", lowest ${"%.0f".format(it)}%" } ?: ""}. Occasional dips can be sensor noise, but if this persists talk to a doctor.")
            else add(POSITIVE, HEART, "Blood oxygen looks healthy", "Average SpO₂ was ${"%.1f".format(avg)}% over the last week.")
        }
        val rrBase = median(prior.mapNotNull { it.respRate })
        val rrNow = last3.mapNotNull { it.respRate }.takeIf { it.isNotEmpty() }?.average()
        if (rrNow != null) {
            if (rrBase != null && rrNow - rrBase >= 1.5) add(ATTENTION, HEART, "Breathing rate elevated",
                "${"%.1f".format(rrNow)} breaths/min vs ${"%.1f".format(rrBase)} usual. A raised sleeping rate can be an early sign of illness.")
            else if (rrNow in 12.0..20.0) add(POSITIVE, HEART, "Breathing rate normal",
                "${"%.1f".format(rrNow)} breaths/min while asleep, within the normal 12–20 range.")
        }
        val skin = last3.mapNotNull { it.skinTempDelta }.takeIf { it.isNotEmpty() }?.average()
        if (skin != null) {
            if (abs(skin) >= 1.0) add(ATTENTION, HEART, "Skin temperature shift",
                "Your skin temperature is ${Fmt.signed(skin, 1)} °C from your baseline. Fever, illness or a warm room can cause this.")
            else add(POSITIVE, HEART, "Skin temperature stable", "Within ${"%.1f".format(abs(skin))} °C of your baseline.")
        }
        s.vo2Max?.let {
            add(POSITIVE, HEART, "Cardio fitness: VO₂ max ${"%.0f".format(it)}", "Higher VO₂ max is linked with longer life. Regular zone-2 cardio and intervals raise it.")
        }

        // ---- Recovery ----
        val sc = scores(s, goals)
        sc.readiness?.let { r ->
            if (r >= 75) add(POSITIVE, RECOVERY, "Ready to train", "Readiness $r/100 — your sleep and vitals look strong. Good day for a harder session.")
            else if (r < 50) add(ATTENTION, RECOVERY, "Recovery is low", "Readiness $r/100. Choose an easy walk, mobility or rest today.")
            else add(TIP, RECOVERY, "Moderate readiness", "Readiness $r/100. Stick to moderate effort and keep hydrated.")
        }
        val yesterdayLoad = s.workouts.filter { it.localDate == today.minusDays(1) }.sumOf { it.durationMin }
        val sleepNow = s.lastNight
        if (yesterdayLoad >= 60 && sleepNow != null && sleepNow.asleepMin < 390) {
            add(ATTENTION, RECOVERY, "Hard day, short night",
                "After $yesterdayLoad minutes of training you slept only ${Fmt.duration(sleepNow.asleepMin)}. Recovery happens in sleep — protect tonight.")
        }

        if (out.isEmpty()) {
            add(TIP, RECOVERY, "Insights are warming up",
                "Wear your Fitbit Air day and night. Airwise needs a few nights of data to find your baselines.")
        }
        return out
    }
}
