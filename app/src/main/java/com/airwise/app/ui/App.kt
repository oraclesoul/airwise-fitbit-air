package com.airwise.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airwise.app.AppViewModel
import com.airwise.app.HcState

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Rounded.Home),
    SLEEP("Sleep", Icons.Rounded.Bedtime),
    ACTIVITY("Activity", Icons.Rounded.DirectionsRun),
    VITALS("Vitals", Icons.Rounded.MonitorHeart),
    INSIGHTS("Insights", Icons.Rounded.Insights),
}

class Actions(
    val grantHealth: () -> Unit,
    val grantBluetooth: () -> Unit,
    val requestNotifications: () -> Unit,
    val openHealthConnect: () -> Unit,
    val installHealthConnect: () -> Unit,
    val openBandApp: () -> Unit,
    val refresh: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AirwiseApp(vm: AppViewModel, actions: Actions) {
    val s by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    if (s.hc != HcState.READY) {
        Onboarding(s.hc, actions)
        return
    }
    BackHandler(showSettings) { showSettings = false }
    val scroll = rememberScrollState()
    LaunchedEffect(tab, showSettings) { scroll.scrollTo(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = { showSettings = false }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    } else {
                        Box(Modifier.padding(start = 16.dp, end = 4.dp)) { AirwiseLogo(28.dp) }
                    }
                },
                title = { Text(if (showSettings) "Settings" else "Airwise", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    if (!showSettings) {
                        IconButton(onClick = { showSettings = true }) { Icon(Icons.Rounded.Settings, "Settings") }
                    }
                },
            )
        },
        bottomBar = {
            if (!showSettings) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t, onClick = { tab = t },
                            icon = { Icon(t.icon, t.label) }, label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { pad ->
        PullToRefreshBox(isRefreshing = s.loading, onRefresh = actions.refresh, modifier = Modifier.padding(pad).fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (showSettings) {
                    SettingsScreen(s, actions, vm::setAutoSync, vm::setDevice, vm::setGoals)
                } else when (tab) {
                    Tab.TODAY -> TodayScreen(s, actions) { tab = it }
                    Tab.SLEEP -> SleepScreen(s, actions)
                    Tab.ACTIVITY -> ActivityScreen(s, actions)
                    Tab.VITALS -> VitalsScreen(s, actions)
                    Tab.INSIGHTS -> InsightsScreen(s, actions)
                }
            }
        }
    }
}

@Composable
fun Onboarding(state: HcState, actions: Actions) {
    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AirwiseLogo(96.dp)
            Text("Airwise", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Sleep, workouts and vitals from your Fitbit Air — explained in plain language.",
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            AppCard {
                Text("How it works", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Your Fitbit Air syncs over Bluetooth to the Fitbit / Google Health app, which saves your data to Health Connect on this phone. " +
                        "Airwise reads it from there, only on this device, and turns it into scores and insights.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Airwise asks to read: steps, distance, calories, heart rate, resting heart rate, HRV, SpO₂, breathing rate, skin temperature, sleep, workouts and VO₂ max.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (state) {
                HcState.CHECKING -> CircularProgressIndicator()
                HcState.UNAVAILABLE -> {
                    Text("Health Connect isn't installed on this phone.", textAlign = TextAlign.Center)
                    Button(onClick = actions.installHealthConnect, modifier = Modifier.fillMaxWidth()) { Text("Install Health Connect") }
                }
                HcState.NEEDS_UPDATE -> {
                    Text("Health Connect needs an update.", textAlign = TextAlign.Center)
                    Button(onClick = actions.installHealthConnect, modifier = Modifier.fillMaxWidth()) { Text("Update Health Connect") }
                }
                else -> Button(onClick = actions.grantHealth, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Connect Health Connect")
                }
            }
        }
    }
}

@Composable
fun AirwiseLogo(size: Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = s * 0.17f
        val arc = Size(s - stroke, s - stroke)
        val tl = Offset(stroke / 2, stroke / 2)
        val sweep = 88f
        drawArc(Brand.Blue, -90f + 1, sweep, false, tl, arc, style = Stroke(stroke))
        drawArc(Brand.Green, 0f + 1, sweep, false, tl, arc, style = Stroke(stroke))
        drawArc(Brand.Yellow, 90f + 1, sweep, false, tl, arc, style = Stroke(stroke))
        drawArc(Brand.Red, 180f + 1, sweep, false, tl, arc, style = Stroke(stroke))
        val p = Path().apply {
            moveTo(s * 0.30f, s * 0.5f); lineTo(s * 0.43f, s * 0.5f); lineTo(s * 0.48f, s * 0.35f)
            lineTo(s * 0.56f, s * 0.65f); lineTo(s * 0.61f, s * 0.5f); lineTo(s * 0.70f, s * 0.5f)
        }
        drawPath(p, Brand.Blue, style = Stroke(s * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
