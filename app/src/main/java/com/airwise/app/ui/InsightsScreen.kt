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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.airwise.app.UiState
import com.airwise.app.data.InsightKind

@Composable
fun InsightsScreen(s: UiState, actions: Actions) {
    val snap = s.snapshot
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Insights", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp))
        if (snap == null || !snap.hasAnyData) {
            EmptyDataCard(actions)
            return@Column
        }

        val good = s.insights.filter { it.kind == InsightKind.POSITIVE }
        val fix = s.insights.filter { it.kind == InsightKind.ATTENTION }
        val tips = s.insights.filter { it.kind == InsightKind.TIP }

        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RingGauge((s.scores.readiness ?: 0) / 100f, Brand.Blue, Modifier.size(72.dp), stroke = 8.dp) {
                    Text(s.scores.readiness?.toString() ?: "–", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Your week at a glance", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${good.size} going well · ${fix.size} to improve · ${tips.size} ${if (tips.size == 1) "tip" else "tips"}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (fix.isNotEmpty()) {
            SectionTitle("Needs attention")
            fix.forEach { InsightCard(it) }
        }
        if (good.isNotEmpty()) {
            SectionTitle("Going well")
            good.forEach { InsightCard(it) }
        }
        if (tips.isNotEmpty()) {
            SectionTitle("Tips to improve")
            tips.forEach { InsightCard(it) }
        }
        Text(
            "Insights are generated on your phone from your own baselines. They are for wellness only and not medical advice.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}
