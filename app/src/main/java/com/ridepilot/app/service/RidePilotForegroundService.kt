package com.ridepilot.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ridepilot.app.MainActivity
import com.ridepilot.app.R
import com.ridepilot.app.RidePilotApplication
import com.ridepilot.app.core.permissions.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Foreground service active while the driver is Online, keeping shift timing
 * and ride/notification monitoring reliable on Realme/ColorOS and Android 14-16+.
 */
class RidePilotForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as? RidePilotApplication
        if (intent?.action == ACTION_GO_OFFLINE) {
            app?.container?.preferencesRepository?.setOnline(false)
            app?.container?.rideRepository?.endShiftSession()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotification = buildNotification(grossEarnings = 0.0, rides = 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationChannels.NOTIFICATION_ID_SHIFT,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationChannels.NOTIFICATION_ID_SHIFT, initialNotification)
        }

        if (app != null) {
            serviceScope.launch {
                combine(
                    app.container.rideRepository.todaySummary,
                    app.container.preferencesRepository.preferences
                ) { summary, prefs ->
                    summary to prefs
                }.collect { (summary, prefs) ->
                    if (!prefs.isOnline) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else if (PermissionHelper.isPostNotificationsGranted(this@RidePilotForegroundService)) {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                        nm?.notify(
                            NotificationChannels.NOTIFICATION_ID_SHIFT,
                            buildNotification(summary.grossEarnings, summary.acceptedRides)
                        )
                    }
                }
            }

            // Watchdog: if Accessibility or Notification Access is turned off while Online,
            // stop shift automation immediately and flag setup prompt for next resume.
            serviceScope.launch {
                while (isActive) {
                    delay(2_500L)
                    if (app.container.preferencesRepository.current.isOnline &&
                        !PermissionHelper.snapshot(this@RidePilotForegroundService).allRecommendedReady
                    ) {
                        app.container.preferencesRepository.markAutoPausedDueToPermission()
                        app.container.preferencesRepository.setOnline(false)
                        app.container.rideRepository.endShiftSession()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(grossEarnings: Double, rides: Int): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val offlineIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RidePilotForegroundService::class.java).apply {
                action = ACTION_GO_OFFLINE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(R.string.notification_online_title)
        val content = getString(
            R.string.notification_online_body,
            grossEarnings.roundToInt(),
            rides
        )

        return NotificationCompat.Builder(this, NotificationChannels.CHANNEL_SHIFT_STATUS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, getString(R.string.go_offline), offlineIntent)
            .build()
    }

    companion object {
        private const val ACTION_GO_OFFLINE = "com.ridepilot.app.action.GO_OFFLINE"

        fun start(context: Context) {
            val intent = Intent(context, RidePilotForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RidePilotForegroundService::class.java))
        }
    }
}
