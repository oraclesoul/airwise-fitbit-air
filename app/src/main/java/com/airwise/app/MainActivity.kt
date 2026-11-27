package com.airwise.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.airwise.app.data.HealthRepository
import com.airwise.app.ui.Actions
import com.airwise.app.ui.AirwiseApp
import com.airwise.app.ui.AirwiseTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    private val healthPermissions = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) {
        vm.onResume()
        requestAndroidPermissions()
    }

    private val androidPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { vm.refreshBluetooth() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val actions = Actions(
            grantHealth = {
                lifecycleScope.launch {
                    runCatching { healthPermissions.launch(vm.permissionsToRequest()) }
                }
            },
            grantBluetooth = { requestAndroidPermissions(force = true) },
            requestNotifications = { requestAndroidPermissions(force = true) },
            openHealthConnect = ::openHealthConnect,
            installHealthConnect = ::installHealthConnect,
            openBandApp = ::openBandApp,
            refresh = vm::refresh,
        )
        setContent { AirwiseTheme { AirwiseApp(vm, actions) } }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    private fun requestAndroidPermissions(force: Boolean = false) {
        val missing = buildList {
            if (Build.VERSION.SDK_INT >= 31 && !has(Manifest.permission.BLUETOOTH_CONNECT)) add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) {
            androidPermissions.launch(missing.toTypedArray())
        } else if (force) {
            // Already granted, or denied permanently: send the user to the system settings page.
            startActivity(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
            )
        }
    }

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun openHealthConnect() {
        try {
            startActivity(HealthConnectClient.getHealthConnectManageDataIntent(this))
        } catch (e: Exception) {
            installHealthConnect()
        }
    }

    private fun installHealthConnect() {
        val uri = Uri.parse(
            "market://details?id=${HealthRepository.HC_PACKAGE}&url=healthconnect%3A%2F%2Fonboarding",
        )
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).apply { setPackage("com.android.vending") })
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${HealthRepository.HC_PACKAGE}")))
        }
    }

    private fun openBandApp() {
        val launch = listOf("com.fitbit.FitbitMobile", "com.google.android.apps.health")
            .firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (launch != null) startActivity(launch) else openHealthConnect()
    }
}
