package com.airwise.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.airwise.app.BtDevice
import com.airwise.app.UiState
import com.airwise.app.data.Fmt
import com.airwise.app.data.Goals

@Composable
fun SettingsScreen(
    s: UiState,
    actions: Actions,
    onAutoSync: (Boolean) -> Unit,
    onDevice: (BtDevice?) -> Unit,
    onGoals: (Goals) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppCard {
            Text("Automatic sync", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sync when the band connects", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "When Bluetooth links to your band, Airwise reads the fresh data your Fitbit app just saved to Health Connect. It also checks every 15 minutes.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = s.autoSync, onCheckedChange = onAutoSync)
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text("Band to watch", style = MaterialTheme.typography.labelLarge)
            if (!s.bluetoothGranted) {
                Text(
                    "Allow Nearby devices access so Airwise can notice your band connecting.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = actions.grantBluetooth) { Text("Allow Bluetooth access") }
            } else {
                DeviceOption("Any Bluetooth device", s.deviceAddress == null) { onDevice(null) }
                s.bondedDevices.forEach { d -> DeviceOption(d.name, s.deviceAddress == d.address) { onDevice(d) } }
                if (s.bondedDevices.isEmpty()) {
                    Text(
                        "No paired devices found. Pair your Fitbit Air in the Fitbit / Google Health app first.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        AppCard {
            Text("Background access", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            when {
                !s.backgroundSupported -> Text(
                    "This phone's Health Connect can't share data in the background. Open Airwise to sync.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                s.backgroundGranted -> Text("Allowed — Airwise can sync while closed.", style = MaterialTheme.typography.bodyMedium, color = Brand.Green)
                else -> {
                    Text(
                        "Not allowed yet. Without it, automatic sync can't read Health Connect while the app is closed.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = actions.grantHealth) { Text("Allow background sync") }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = actions.requestNotifications) { Text("Allow sync notifications") }
        }

        AppCard {
            Text("Goals", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Stepper("Daily steps", Fmt.number(s.goals.steps.toLong()),
                onMinus = { onGoals(s.goals.copy(steps = (s.goals.steps - 500).coerceAtLeast(2000))) },
                onPlus = { onGoals(s.goals.copy(steps = (s.goals.steps + 500).coerceAtMost(30000))) })
            Spacer(Modifier.height(8.dp))
            Stepper("Sleep per night", Fmt.duration(s.goals.sleepMin),
                onMinus = { onGoals(s.goals.copy(sleepMin = (s.goals.sleepMin - 15).coerceAtLeast(300))) },
                onPlus = { onGoals(s.goals.copy(sleepMin = (s.goals.sleepMin + 15).coerceAtMost(660))) })
        }

        AppCard {
            Text("Data sources", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            val sources = s.snapshot?.sources.orEmpty()
            Text(
                if (sources.isEmpty()) "No apps have written data to Health Connect recently."
                else "Seen in Health Connect: ${sources.joinToString(", ")}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.openBandApp) { Text("Open band app") }
                OutlinedButton(onClick = actions.openHealthConnect) { Text("Health Connect") }
            }
        }

        AppCard {
            Text("About", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Airwise 1.0 · Your data stays on this phone. Airwise only reads from Health Connect and never uploads anything. " +
                    "Insights are for general wellness and are not medical advice.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DeviceOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
        FilledTonalIconButton(onClick = onMinus) { Icon(Icons.Rounded.Remove, "Decrease") }
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton(onClick = onPlus) { Icon(Icons.Rounded.Add, "Increase") }
    }
}
