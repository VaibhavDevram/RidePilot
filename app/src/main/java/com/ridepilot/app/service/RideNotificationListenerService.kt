package com.ridepilot.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.ridepilot.app.MainActivity
import com.ridepilot.app.R
import com.ridepilot.app.RidePilotApplication
import com.ridepilot.app.core.permissions.PermissionHelper
import com.ridepilot.app.domain.filter.OfferUiMatcher
import com.ridepilot.app.domain.filter.PlatformOfferParser
import com.ridepilot.app.domain.filter.RideFilterEngine
import com.ridepilot.app.domain.model.OfferEvaluation
import com.ridepilot.app.domain.model.RideSource
import com.ridepilot.app.domain.model.RideStatus

/**
 * Listens for notifications from supported ride-hailing & delivery apps
 * (Uber, Ola, Rapido, Zomato, Swiggy, Blinkit, Zepto, Instamart, Flipkart Minutes, Porter),
 * evaluates them against driver filter rules, fires inline notification Accept actions when
 * available, and logs verified outcomes offline.
 */
class RideNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val app = applicationContext as? RidePilotApplication ?: return
        val prefs = app.container.preferencesRepository.current
        if (!prefs.isOnline || !prefs.assistantEnabled || !prefs.autoLogFromNotifications) {
            return
        }

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val body = listOf(bigText, text, subText)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")

        val offer = PlatformOfferParser.parseFromPackage(
            packageName = pkg,
            title = title,
            body = body,
            source = RideSource.NOTIFICATION,
            detectedAtMillis = sbn.postTime
        ) ?: return

        val evaluation = RideFilterEngine.evaluate(
            offer = offer,
            rule = prefs.filterRule,
            enabledPlatforms = prefs.enabledPlatforms
        )

        app.container.rideRepository.publishOfferEvaluation(evaluation)

        val fare = offer.fareRupees
        if (fare == null || fare <= 0.0) return

        if (!evaluation.isMatch) {
            app.container.rideRepository.insertDetectedOfferIfNotDuplicate(
                platform = offer.platform,
                fareRupees = fare,
                distanceKm = offer.tripDistanceKm ?: 0.0,
                pickupDistanceKm = offer.pickupDistanceKm ?: 0.0,
                durationMinutes = offer.durationMinutes ?: 0,
                status = RideStatus.REJECTED_BY_FILTER,
                source = RideSource.NOTIFICATION,
                notes = evaluation.reasonSummary,
                nowMillis = sbn.postTime
            )
            return
        }

        var acceptedViaAction = false
        var openedPartnerCard = false
        if (prefs.filterRule.autoAssistAccept) {
            val actions = sbn.notification?.actions
            val acceptAction = actions?.firstOrNull { action ->
                OfferUiMatcher.isNotificationAcceptAction(action.title?.toString())
            }
            if (acceptAction?.actionIntent != null) {
                runCatching {
                    acceptAction.actionIntent.send()
                    acceptedViaAction = true
                }
            } else if (sbn.notification?.contentIntent != null) {
                val now = System.currentTimeMillis()
                if (now - lastContentLaunchAtMillis >= CONTENT_LAUNCH_COOLDOWN_MS) {
                    lastContentLaunchAtMillis = now
                    runCatching {
                        sbn.notification.contentIntent.send()
                        openedPartnerCard = true
                    }
                }
            }
        }

        val status = if (acceptedViaAction) RideStatus.ACCEPTED else RideStatus.UNKNOWN
        val notes = when {
            !prefs.filterRule.autoAssistAccept ->
                "Alert Only (Auto-Accept OFF) • ${evaluation.reasonSummary}"
            acceptedViaAction ->
                "Auto-accepted • ${evaluation.reasonSummary}"
            openedPartnerCard ->
                "Matched alert • Opening ${offer.platform.displayName} to accept"
            else ->
                "Matched notification • Open ${offer.platform.displayName} (${evaluation.reasonSummary})"
        }

        app.container.rideRepository.insertDetectedOfferIfNotDuplicate(
            platform = offer.platform,
            fareRupees = fare,
            distanceKm = offer.tripDistanceKm ?: 0.0,
            pickupDistanceKm = offer.pickupDistanceKm ?: 0.0,
            durationMinutes = offer.durationMinutes ?: 0,
            status = status,
            source = RideSource.NOTIFICATION,
            notes = notes,
            nowMillis = sbn.postTime
        )

        if (prefs.filterRule.alertOnGoodRide && (acceptedViaAction || !prefs.filterRule.autoAssistAccept)) {
            postGoodRideAlert(this, evaluation)
            if (acceptedViaAction) {
                RideAlertAudioPlayer.playAcceptedAlert(
                    context = this,
                    language = prefs.language,
                    fareRupees = fare
                )
            }
        }
    }

    companion object {
        private const val CONTENT_LAUNCH_COOLDOWN_MS = 4_000L
        @Volatile
        private var lastContentLaunchAtMillis: Long = 0L

        internal fun postGoodRideAlert(context: Context, evaluation: OfferEvaluation) {
            if (!PermissionHelper.isPostNotificationsGranted(context)) return
            NotificationChannels.ensureCreated(context)

            val openIntent = PendingIntent.getActivity(
                context,
                2,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(
                context,
                NotificationChannels.CHANNEL_RIDE_ALERTS
            )
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("${evaluation.offer.platform.displayName} • ${context.getString(R.string.good_ride_match)}")
                .setContentText(evaluation.reasonSummary)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NotificationChannels.NOTIFICATION_ID_RIDE_ALERT, notification)
        }
    }
}
