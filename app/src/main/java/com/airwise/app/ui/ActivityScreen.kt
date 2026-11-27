package com.airwise.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.airwise.app.UiState
import com.airwise.app.data.Fmt
import com.airwise.app.data.WorkoutKind
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ActivityScreen(s: UiState, actions: Actions) {
    val snap = s.snapshot
    var filter by rememberSaveable { mutableStateOf("ALL") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Activity", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp))
        if (snap == null || !snap.hasAnyData) {
            EmptyDataCard(actions)
            return@Column
        }

        val days = snap.days.takeLast(14)
        AppCard {
            Text("Steps", style = MaterialTheme.typography.titleMedium)
            val done = days.dropLast(1).filter { it.steps > 0 }
            if (done.isNotEmpty()) {
                Text(
                    "Daily average ${Fmt.number(done.map { it.steps }.average().toLong())} · goal ${Fmt.number(s.goals.steps.toLong())}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            BarChart(
                values = days.map { it.steps.toFloat() },
                labels = days.map { it.localDate.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) },
                color = Brand.Steps, goal = s.goals.steps.toFloat(),
            )
        }

        // Weekly totals by type
        val weekStart = LocalDate.now().minusDays(6)
        val week = snap.workouts.filter { !it.localDate.isBefore(weekStart) }
        SectionTitle("Last 7 days")
        AppCard {
            val kinds = listOf(WorkoutKind.WALK, WorkoutKind.RUN, WorkoutKind.BIKE, WorkoutKind.SWIM, WorkoutKind.STRENGTH)
            kinds.forEachIndexed { i, k ->
                val list = week.filter { it.workoutKind == k }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(k.icon(), k.color(), 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(k.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (list.isEmpty()) "No sessions" else "${list.size} session${if (list.size > 1) "s" else ""}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (list.isEmpty()) "—" else Fmt.duration(list.sumOf { it.durationMin }), style = MaterialTheme.typography.titleMedium)
                        val dist = list.sumOf { it.distanceM ?: 0.0 }
                        if (dist >= 100 && k != WorkoutKind.STRENGTH) {
                            Text(Fmt.km(dist), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (i < kinds.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
        }

        SectionTitle("Workouts")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = filter == "ALL", onClick = { filter = "ALL" }, label = { Text("All") })
            WorkoutKind.entries.filter { it != WorkoutKind.OTHER }.forEach { k ->
                FilterChip(selected = filter == k.name, onClick = { filter = k.name }, label = { Text(k.label) })
            }
            FilterChip(selected = filter == "OTHER", onClick = { filter = "OTHER" }, label = { Text("Other") })
        }
        val shown = snap.workouts.filter { filter == "ALL" || it.kind == filter }
        if (shown.isEmpty()) {
            AppCard { Text("No workouts in the last 30 days.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            shown.groupBy { it.localDate }.forEach { (date, list) ->
                AppCard {
                    Text(
                        if (date == LocalDate.now()) "Today" else date.format(DateTimeFormatter.ofPattern("EEEE, d MMM")),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    list.forEach { WorkoutRow(it) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
