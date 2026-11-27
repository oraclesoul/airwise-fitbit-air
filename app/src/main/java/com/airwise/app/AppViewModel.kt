package com.airwise.app

import android.app.Application
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.airwise.app.data.Goals
import com.airwise.app.data.HealthRepository
import com.airwise.app.data.Insight
import com.airwise.app.data.Scores
import com.airwise.app.data.Snapshot
import com.airwise.app.data.Store
import com.airwise.app.insights.InsightEngine
import com.airwise.app.sync.SyncScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class HcState { CHECKING, UNAVAILABLE, NEEDS_UPDATE, NEEDS_PERMISSION, READY }

data class BtDevice(val name: String, val address: String)

data class UiState(
    val hc: HcState = HcState.CHECKING,
    val loading: Boolean = false,
    val snapshot: Snapshot? = null,
    val error: String? = null,
    val goals: Goals = Goals(),
    val autoSync: Boolean = true,
    val deviceName: String? = null,
    val deviceAddress: String? = null,
    val backgroundGranted: Boolean = false,
    val backgroundSupported: Boolean = false,
    val bluetoothGranted: Boolean = false,
    val bondedDevices: List<BtDevice> = emptyList(),
    val insights: List<Insight> = emptyList(),
    val scores: Scores = Scores(null, null, null),
)

class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val repo = HealthRepository(app)
    private var loadJob: Job? = null

    private val _state = MutableStateFlow(
        UiState(
            goals = store.goals,
            autoSync = store.autoSync,
            deviceName = store.deviceName,
            deviceAddress = store.deviceAddress,
        ).withSnapshot(store.loadSnapshot(), store.goals),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private fun UiState.withSnapshot(s: Snapshot?, goals: Goals): UiState =
        if (s == null) copy(snapshot = null) else copy(
            snapshot = s,
            insights = InsightEngine.analyze(s, goals),
            scores = InsightEngine.scores(s, goals),
        )

    suspend fun permissionsToRequest(): Set<String> = repo.requestablePermissions()

    /** Re-checks Health Connect availability + permissions, then refreshes data when ready. */
    fun onResume() {
        viewModelScope.launch {
            val hc = when (HealthRepository.sdkStatus(app)) {
                HealthConnectClient.SDK_AVAILABLE -> null
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HcState.NEEDS_UPDATE
                else -> HcState.UNAVAILABLE
            }
            if (hc != null) {
                _state.update { it.copy(hc = hc) }
                return@launch
            }
            val granted = runCatching { repo.grantedPermissions() }.getOrDefault(emptySet())
            val ready = granted.any { it in HealthRepository.corePermissions }
            _state.update {
                it.copy(
                    hc = if (ready) HcState.READY else HcState.NEEDS_PERMISSION,
                    backgroundGranted = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in granted,
                    backgroundSupported = repo.backgroundReadSupported(),
                )
            }
            refreshBluetooth()
            if (ready) {
                if (store.autoSync) SyncScheduler.enablePeriodic(app)
                val stale = System.currentTimeMillis() - (_state.value.snapshot?.syncedAt ?: 0L) > 60_000
                if (stale) refresh()
            }
        }
    }

    fun refresh() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val snap = withContext(Dispatchers.IO) { repo.load() }
                store.saveSnapshot(snap)
                store.lastSignature = snap.signature()
                _state.update { it.withSnapshot(snap, it.goals).copy(loading = false) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message ?: "Couldn't read Health Connect") }
            }
        }
    }

    fun refreshBluetooth() {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            app, android.Manifest.permission.BLUETOOTH_CONNECT,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED || android.os.Build.VERSION.SDK_INT < 31
        val devices = if (granted) runCatching {
            @Suppress("MissingPermission")
            app.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.bondedDevices
                ?.map { BtDevice(it.name ?: it.address, it.address) }
                ?.sortedBy { it.name.lowercase() }
        }.getOrNull().orEmpty() else emptyList()

        if (store.deviceAddress == null) {
            devices.firstOrNull { it.name.contains("fitbit", true) || it.name.equals("air", true) }?.let {
                store.deviceAddress = it.address
                store.deviceName = it.name
            }
        }
        _state.update {
            it.copy(
                bluetoothGranted = granted,
                bondedDevices = devices,
                deviceAddress = store.deviceAddress,
                deviceName = store.deviceName,
            )
        }
    }

    fun setAutoSync(on: Boolean) {
        store.autoSync = on
        if (on) SyncScheduler.enablePeriodic(app) else SyncScheduler.disablePeriodic(app)
        _state.update { it.copy(autoSync = on) }
    }

    /** Pass null to react to any Bluetooth device connecting. */
    fun setDevice(device: BtDevice?) {
        store.deviceAddress = device?.address
        store.deviceName = device?.name
        _state.update { it.copy(deviceAddress = device?.address, deviceName = device?.name) }
    }

    fun setGoals(goals: Goals) {
        store.stepGoal = goals.steps
        store.sleepGoalMin = goals.sleepMin
        _state.update { it.copy(goals = goals).withSnapshot(it.snapshot, goals) }
    }
}
