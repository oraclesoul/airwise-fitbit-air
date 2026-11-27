package com.airwise.app.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.airwise.app.MainActivity
import com.airwise.app.R
import com.airwise.app.data.Fmt
import com.airwise.app.data.Goals
import com.airwise.app.data.Snapshot
import com.airwise.app.insights.InsightEngine

object Notifier {
    private const val CHANNEL = "sync"

    fun syncSummary(context: Context, snap: Snapshot, goals: Goals) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Band sync", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown when new data arrives from your Fitbit Air"
            },
        )
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) return

        val parts = mutableListOf<String>()
        snap.today?.takeIf { it.steps > 0 }?.let { parts += "${Fmt.number(it.steps)} steps" }
        snap.lastNight?.let { parts += "slept ${Fmt.duration(it.asleepMin)}" }
        InsightEngine.scores(snap, goals).readiness?.let { parts += "readiness $it" }
        if (parts.isEmpty()) return

        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_airwise)
            .setContentTitle("Synced from your Fitbit Air")
            .setContentText(parts.joinToString(" · "))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        nm.notify(1, n)
    }
}
