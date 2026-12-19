package com.ridepilot.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object NotificationChannels {
    const val CHANNEL_SHIFT_STATUS = "ridepilot_shift_status"
    const val CHANNEL_RIDE_ALERTS = "ridepilot_ride_alerts"

    const val NOTIFICATION_ID_SHIFT = 1001
    const val NOTIFICATION_ID_RIDE_ALERT = 1002

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val shiftChannel = NotificationChannel(
            CHANNEL_SHIFT_STATUS,
            "Online Shift Status",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows whether RidePilot is online and today's earnings summary."
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_RIDE_ALERTS,
            "Smart Ride Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when an incoming ride or delivery order matches your filter rules."
            enableVibration(true)
        }

        manager.createNotificationChannels(listOf(shiftChannel, alertsChannel))
    }
}
