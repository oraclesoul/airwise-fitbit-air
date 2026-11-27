package com.airwise.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.airwise.app.UiState
import com.airwise.app.data.DaySummary
import com.airwise.app.data.Fmt

@Composable
fun VitalsScreen(s: UiState, actions: Actions) {
    val snap = s.snapshot
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Vitals", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp))
        if (snap == null || !snap.hasAnyData) {
            EmptyDataCard(actions)
            return@Column
        }
        val days = snap.days.takeLast(30)

        MetricCard(
            "Resting heart rate", Icons.Rounded.Favorite, Brand.Heart, days, "bpm", decimals = 0,
            note = "Lower is usually better. A rise of 4+ bpm can mean stress, illness or poor recovery.",
        ) { it.restingHr?.toDouble() }
        MetricCard(
            "Heart rate variability", Icons.Rounded.MonitorHeart, Brand.Green, days, "ms", decimals = 0,
            note = "Higher than your baseline means good recovery. Compare against your own trend, not others.",
        ) { it.hrvMs }
        MetricCard(
            "Blood oxygen (SpO₂)", Icons.Rounded.WaterDrop, Brand.Blue, days, "%", decimals = 1,
            note = "Typically 95–100% overnight. Repeated readings below 90% are worth discussing with a doctor.",
        ) { it.spo2Avg }
        MetricCard(
            "Breathing rate", Icons.Rounded.Air, Brand.Teal, days, "/min", decimals = 1,
            note = "Normal sleeping rate is 12–20 breaths per minute and stays steady night to night.",
        ) { it.respRate }
        MetricCard(
            "Skin temperature", Icons.Rounded.Thermostat, Brand.Energy, days, "°C vs baseline", decimals = 1, signed = true,
            note = "Shown as the change from your personal baseline. Shifts above 1 °C can signal illness or a warm room.",
        ) { it.skinTempDelta }

        snap.vo2Max?.let {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Speed, Brand.Purple)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Cardio fitness (VO₂ max)", style = MaterialTheme.typography.titleMedium)
                        Text("%.0f mL/kg/min".format(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text(
            "Airwise is a wellness companion, not a medical device. Talk to a doctor about any health concern.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MetricCard(
    title: String,
    icon: ImageVector,
    tint: Color,
    days: List<DaySummary>,
    unit: String,
    decimals: Int,
    note: String,
    signed: Boolean = false,
    pick: (DaySummary) -> Double?,
) {
    val values = days.map(pick)
    val present = values.filterNotNull()
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (present.isEmpty()) "No data yet" else "${present.size} days of data",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            present.lastOrNull()?.let {
                val txt = if (signed) Fmt.signed(it, decimals) else "%.${decimals}f".format(it)
                Column(horizontalAlignment = Alignment.End) {
                    Text(txt, style = MaterialTheme.typography.titleLarge)
                    Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (present.size >= 2) {
            Spacer(Modifier.height(12.dp))
            val baseline = present.average().toFloat()
            LineChart(values.map { it?.toFloat() }, tint, Modifier.fillMaxWidth().height(72.dp), baseline = baseline)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("30-day avg ${"%.${decimals}f".format(present.average())}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("range ${"%.${decimals}f".format(present.min())}–${"%.${decimals}f".format(present.max())}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
