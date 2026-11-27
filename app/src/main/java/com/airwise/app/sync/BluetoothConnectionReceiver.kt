package com.airwise.app.sync

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.airwise.app.data.Store

/** Starts a sync whenever the chosen band (or any Bluetooth device if none is chosen) connects. */
class BluetoothConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val store = Store(context)
        if (!store.autoSync) return

        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val wanted = store.deviceAddress
        if (wanted != null && device?.address != wanted) return

        SyncScheduler.onBluetoothConnected(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Store(context).autoSync) SyncScheduler.enablePeriodic(context)
    }
}
