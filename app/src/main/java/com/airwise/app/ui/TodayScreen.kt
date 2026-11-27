package com.airwise.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.airwise.app.UiState
import com.airwise.app.data.Fmt
import com.airwise.app.data.InsightKind
import com.airwise.app.insights.InsightEngine
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun TodayScreen(s: UiState, actions: Actions, onOpen: (Tab) -> Unit) {
    val snap = s.snapshot
    val today = snap?.today
    val hour = LocalTime.now().hour
    val greeting = when { hour < 12 -> "Good morning"; hour < 18 -> "Good afternoon"; else -> "Good evening" }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(greeting, style = MaterialTheme.typography.headlineMedium)
            Text(
                LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SyncStatusCard(s, actions)

        if (snap == null || !snap.hasAnyData) {
            EmptyDataCard(actions)
            return@Column
        }

        AppCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ScoreRing("Readiness", s.scores.readiness, Brand.Blue)
                ScoreRing("Sleep", s.scores.sleep, Brand.Sleep)
                ScoreRing("Weekly activity", s.scores.activity, Brand.Green)
            }
        }

        // Steps
        val steps = today?.steps ?: 0L
        AppCard(onClick = { onOpen(Tab.ACTIVITY) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RingGauge(steps.toFloat() / s.goals.steps, Brand.Steps, Modifier.size(124.dp), stroke = 13.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Fmt.number(steps), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                        Text("of ${Fmt.number(s.goals.steps.toLong())}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniStat(Icons.Rounded.Route, Brand.Blue, Fmt.km(today?.distanceM ?: 0.0), "distance")
                    val kcal = today?.totalKcal?.takeIf { it > 0 } ?: today?.activeKcal ?: 0.0
                    MiniStat(Icons.Rounded.LocalFireDepartment, Brand.Energy, "${kcal.toInt()} kcal", "burned")
                    val activeMin = snap.workouts.filter { it.localDate == LocalDate.now() }.sumOf { it.durationMin }
                    MiniStat(Icons.Rounded.Timer, Brand.Green, "$activeMin min", "workouts")
                }
            }
        }

        // Last night
        snap.lastNight?.let { n ->
            AppCard(onClick = { onOpen(Tab.SLEEP) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Bedtime, Brand.Sleep)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Last night", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Fmt.duration(n.asleepMin), style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        "${Fmt.time(n.startMs)} – ${Fmt.time(n.endMs)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (n.segments.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Hypnogram(n.segments, n.startMs, n.endMs, Modifier.fillMaxWidth().height(64.dp))
                }
            }
        }

        // Heart
        if (snap.todayHr.isNotEmpty() || today?.restingHr != null) {
            AppCard(onClick = { onOpen(Tab.VITALS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.MonitorHeart, Brand.Heart)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Heart rate today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            snap.todayHr.lastOrNull()?.let { "${it.bpm} bpm" } ?: "—",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
                if (snap.todayHr.size >= 2) {
                    Spacer(Modifier.height(8.dp))
                    LineChart(
                        snap.todayHr.map { it.bpm.toFloat() }, Brand.Heart, Modifier.fillMaxWidth().height(80.dp),
                        xs = snap.todayHr.map { it.minuteOfDay.toFloat() }, xRange = 0f..1440f,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HrStat("Resting", today?.restingHr?.toString() ?: "—")
                    HrStat("Min", today?.minHr?.toString() ?: "—")
                    HrStat("Avg", today?.avgHr?.toString() ?: "—")
                    HrStat("Max", today?.maxHr?.toString() ?: "—")
                }
            }
        }

        // Insights preview
        val top = (s.insights.filter { it.kind == InsightKind.ATTENTION } + s.insights.filter { it.kind == InsightKind.POSITIVE })
            .take(3)
        if (top.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Insights for you")
                TextButton(onClick = { onOpen(Tab.INSIGHTS) }) { Text("See all") }
            }
            top.forEach { InsightCard(it) }
        }

        val todays = snap.workouts.filter { it.localDate == LocalDate.now() }
        if (todays.isNotEmpty()) {
            SectionTitle("Today's workouts")
            AppCard { todays.forEach { WorkoutRow(it) } }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HrStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MiniStat(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, value: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint, 32.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(value, style = MaterialTheme.typography.titleMedium)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SyncStatusCard(s: UiState, actions: Actions) {
    val snap = s.snapshot
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Bluetooth, Brand.Blue)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.deviceName ?: "Fitbit Air", style = MaterialTheme.typography.titleMedium)
                val latest = snap?.latestDataMs
                Text(
                    when {
                        s.loading -> "Syncing…"
                        latest != null -> "Latest band data ${Fmt.ago(latest)}"
                        snap != null && snap.syncedAt > 0 -> "Checked ${Fmt.ago(snap.syncedAt)}"
                        else -> "Not synced yet"
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = actions.refresh, enabled = !s.loading) { Text("Sync now") }
        }
        s.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
fun EmptyDataCard(actions: Actions) {
    AppCard {
        Text("No band data found yet", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Airwise reads what your Fitbit Air has already synced to Health Connect. Check that:\n" +
                "1. The band is connected in the Fitbit / Google Health app and has synced.\n" +
                "2. Sharing with Health Connect is turned on there.\n" +
                "3. Airwise has permission to read it in Health Connect.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = actions.openBandApp) { Text("Open band app") }
            OutlinedButton(onClick = actions.openHealthConnect) { Text("Health Connect") }
        }
    }
}
