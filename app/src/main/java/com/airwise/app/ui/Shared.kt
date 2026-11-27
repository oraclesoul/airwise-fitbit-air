package com.airwise.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.airwise.app.data.Fmt
import com.airwise.app.data.Insight
import com.airwise.app.data.InsightKind
import com.airwise.app.data.Workout
import com.airwise.app.data.WorkoutKind

fun WorkoutKind.icon(): ImageVector = when (this) {
    WorkoutKind.WALK -> Icons.Rounded.DirectionsWalk
    WorkoutKind.RUN -> Icons.Rounded.DirectionsRun
    WorkoutKind.BIKE -> Icons.Rounded.DirectionsBike
    WorkoutKind.SWIM -> Icons.Rounded.Pool
    WorkoutKind.STRENGTH -> Icons.Rounded.FitnessCenter
    WorkoutKind.OTHER -> Icons.Rounded.SelfImprovement
}

fun WorkoutKind.color(): Color = when (this) {
    WorkoutKind.WALK -> Brand.Green
    WorkoutKind.RUN -> Brand.Red
    WorkoutKind.BIKE -> Brand.Yellow
    WorkoutKind.SWIM -> Brand.Teal
    WorkoutKind.STRENGTH -> Brand.Purple
    WorkoutKind.OTHER -> Brand.Blue
}

fun InsightKind.color(): Color = when (this) {
    InsightKind.POSITIVE -> Brand.Green
    InsightKind.ATTENTION -> Brand.Red
    InsightKind.TIP -> Brand.Blue
}

fun InsightKind.icon(): ImageVector = when (this) {
    InsightKind.POSITIVE -> Icons.Rounded.CheckCircle
    InsightKind.ATTENTION -> Icons.Rounded.Warning
    InsightKind.TIP -> Icons.Rounded.TipsAndUpdates
}

@Composable
fun InsightCard(insight: Insight, modifier: Modifier = Modifier) {
    AppCard(modifier) {
        Row(verticalAlignment = Alignment.Top) {
            IconBadge(insight.kind.icon(), insight.kind.color(), 36.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    insight.category.label.uppercase(), style = MaterialTheme.typography.labelMedium,
                    color = insight.kind.color(),
                )
                Text(insight.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(insight.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun WorkoutRow(w: Workout) {
    val kind = w.workoutKind
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(kind.icon(), kind.color(), 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(w.name, style = MaterialTheme.typography.titleMedium)
            Text(
                "${Fmt.time(w.startMs)} · ${Fmt.duration(w.durationMin)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            val primary = when {
                (w.distanceM ?: 0.0) >= 100 -> Fmt.km(w.distanceM!!)
                w.avgHr != null -> "${w.avgHr} bpm"
                else -> null
            }
            primary?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            val secondary = listOfNotNull(
                if (w.workoutKind == WorkoutKind.RUN) Fmt.pace(w.distanceM, w.durationMin) else null,
                w.kcal?.takeIf { it > 0 }?.let { "${it.toInt()} kcal" },
            ).joinToString(" · ")
            if (secondary.isNotEmpty()) Text(secondary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
