package com.airwise.app.sync

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.airwise.app.data.HealthRepository
import com.airwise.app.data.Store

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (HealthRepository.sdkStatus(ctx) != HealthConnectClient.SDK_AVAILABLE) return Result.success()
        val store = Store(ctx)
        val repo = HealthRepository(ctx)

        val granted = runCatching { repo.grantedPermissions() }.getOrDefault(emptySet())
        if (granted.none { it in HealthRepository.corePermissions }) return Result.success()
        // Without background access Health Connect returns nothing while the app is not visible.
        if (HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND !in granted && repo.backgroundReadSupported()) {
            return Result.success()
        }

        val snap = try {
            repo.load()
        } catch (e: SecurityException) {
            return Result.success()
        } catch (e: Exception) {
            return if (runAttemptCount < 2) Result.retry() else Result.success()
        }
        if (!snap.hasAnyData && store.loadSnapshot()?.hasAnyData == true) return Result.success()

        store.saveSnapshot(snap)
        val signature = snap.signature()
        val changed = signature != store.lastSignature
        store.lastSignature = signature
        if (changed && inputData.getBoolean(SyncScheduler.KEY_NOTIFY, false)) {
            Notifier.syncSummary(ctx, snap, store.goals)
        }
        return Result.success()
    }
}
