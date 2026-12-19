package com.ridepilot.app.core.permissions

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ridepilot.app.domain.model.PermissionSnapshot
import com.ridepilot.app.service.RideAccessibilityService
import com.ridepilot.app.service.RideNotificationListenerService

/**
 * Inspects and opens system permission screens required by RidePilot,
 * including Android 13+ notification permissions and Realme/ColorOS background checks.
 */
object PermissionHelper {

    fun snapshot(context: Context): PermissionSnapshot {
        return PermissionSnapshot(
            postNotificationsGranted = isPostNotificationsGranted(context),
            notificationListenerEnabled = isNotificationListenerEnabled(context),
            accessibilityServiceEnabled = isAccessibilityServiceEnabled(context),
            ignoringBatteryOptimizations = isIgnoringBatteryOptimizations(context),
            overlayPermissionGranted = Settings.canDrawOverlays(context)
        )
    }

    fun isPostNotificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        if (context.packageName in enabledPackages) return true

        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val target = ComponentName(context, RideNotificationListenerService::class.java).flattenToString()
        return flat.split(':').any { it.equals(target, ignoreCase = true) }
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val targetComponent = ComponentName(context, RideAccessibilityService::class.java)
        val enabledServices = am?.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        ).orEmpty()

        return enabledServices.any { info ->
            val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
            serviceInfo.packageName == targetComponent.packageName &&
                serviceInfo.name == targetComponent.className
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openNotificationListenerSettings(context: Context) {
        launchSafe(
            context = context,
            primary = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            fallback = appDetailsIntent(context)
        )
    }

    fun openAccessibilitySettings(context: Context) {
        launchSafe(
            context = context,
            primary = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            fallback = appDetailsIntent(context)
        )
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val directRequest = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        launchSafe(
            context = context,
            primary = directRequest,
            fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        )
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        launchSafe(context, intent, appDetailsIntent(context))
    }

    fun openAppDetailsSettings(context: Context) {
        launchSafe(context, appDetailsIntent(context), Intent(Settings.ACTION_SETTINGS))
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        launchSafe(context, intent, appDetailsIntent(context))
    }

    private fun appDetailsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    private fun launchSafe(context: Context, primary: Intent, fallback: Intent) {
        val preparedPrimary = Intent(primary).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(preparedPrimary)
        }.onFailure {
            val preparedFallback = Intent(fallback).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(preparedFallback) }
        }
    }
}
