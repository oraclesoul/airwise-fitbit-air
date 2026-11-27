package com.airwise.app.sync

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object SyncScheduler {
    const val KEY_NOTIFY = "notify"
    private const val PERIODIC = "airwise-periodic-sync"

    fun enablePeriodic(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).build(),
        )
    }

    fun disablePeriodic(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
    }

    /**
     * The band pushes its data to the Fitbit/Google Health app a little after the Bluetooth link comes up,
     * and that app then writes to Health Connect. Read shortly after, and once more to catch late writes.
     */
    fun onBluetoothConnected(context: Context) {
        val wm = WorkManager.getInstance(context)
        val input = Data.Builder().putBoolean(KEY_NOTIFY, true).build()
        wm.enqueueUniqueWork(
            "bt-sync-1", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>().setInitialDelay(40, TimeUnit.SECONDS).setInputData(input).build(),
        )
        wm.enqueueUniqueWork(
            "bt-sync-2", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>().setInitialDelay(4, TimeUnit.MINUTES).setInputData(input).build(),
        )
    }
}
