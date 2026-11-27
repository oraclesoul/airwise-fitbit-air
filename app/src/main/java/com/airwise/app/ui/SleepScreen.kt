package com.airwise.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.airwise.app.UiState
import com.airwise.app.data.Fmt
import com.airwise.app.data.SleepNight
import com.airwise.app.insights.InsightEngine
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SleepScreen(s: UiState, actions: Actions) {
    val snap = s.snapshot
    val night = snap?.lastNight
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sleep", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp))
        if (night == null) {
            EmptyDataCard(actions)
            return@Column
        }
        val score = InsightEngine.sleepScore(night, s.goals.sleepMin)

        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RingGauge(score / 100f, Brand.Sleep, Modifier.size(96.dp), stroke = 10.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$score", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                        Text("score", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(20.dp))
                Column {
                    Text(Fmt.duration(night.asleepMin), style = MaterialTheme.typography.headlineMedium)
                    Text("asleep", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${Fmt.time(night.startMs)} – ${Fmt.time(night.endMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (night.segments.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Hypnogram(night.segments, night.startMs, night.endMs, Modifier.fillMaxWidth().height(110.dp))
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    LegendDot(Brand.Awake, "Awake"); LegendDot(Brand.Rem, "REM")
                    LegendDot(Brand.Light, "Light"); LegendDot(Brand.Deep, "Deep")
                }
            }
        }

        if (night.hasStages) {
            AppCard {
                Text("Sleep stages", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                StageRow("Deep", night.deepMin, night.asleepMin, Brand.Deep, "13–23%")
                StageRow("REM", night.remMin, night.asleepMin, Brand.Rem, "20–25%")
                StageRow("Light", night.lightMin, night.asleepMin, Brand.Light, "45–55%")
                StageRow("Awake", night.awakeMin, night.inBedMin, Brand.Awake, "< 10%")
            }
        }

        AppCard {
            Text("Night details", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            KeyValueRow("Time in bed", Fmt.duration(night.inBedMin))
            KeyValueRow("Sleep efficiency", "${night.efficiency.roundToInt()}%")
            KeyValueRow("Goal", Fmt.duration(s.goals.sleepMin))
            val diff = night.asleepMin - s.goals.sleepMin
            KeyValueRow("vs goal", (if (diff >= 0) "+" else "−") + Fmt.duration(kotlin.math.abs(diff)))
            snap.days.lastOrNull { it.respRate != null }?.respRate?.let { KeyValueRow("Breathing rate", "%.1f /min".format(it)) }
        }

        val recent = snap.sleeps.takeLast(14)
        if (recent.size >= 2) {
            AppCard {
                Text("Last ${recent.size} nights", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Average ${Fmt.duration(recent.map { it.asleepMin }.average().roundToInt())}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                BarChart(
                    values = recent.map { it.asleepMin / 60f },
                    labels = recent.map { it.localDate.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) },
                    color = Brand.Sleep, goal = s.goals.sleepMin / 60f,
                )
            }
            AppCard {
                Text("Bedtime consistency", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                recent.takeLast(7).reversed().forEach { n -> BedtimeRow(n) }
            }
        }
    }
}

@Composable
private fun StageRow(label: String, minutes: Int, total: Int, color: Color, typical: String) {
    val pct = if (total > 0) minutes * 100f / total else 0f
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                "${Fmt.duration(minutes)} · ${pct.roundToInt()}%  (typical $typical)",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth((pct / 100f).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(color))
        }
    }
}

@Composable
private fun BedtimeRow(n: SleepNight) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            n.localDate.format(DateTimeFormatter.ofPattern("EEE d MMM")),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("${Fmt.time(n.startMs)} → ${Fmt.time(n.endMs)}", style = MaterialTheme.typography.bodyMedium)
    }
}
