package com.ridepilot.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.core.permissions.PermissionHelper
import com.ridepilot.app.domain.model.PermissionSnapshot
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.theme.LocalRidePilotColors

@Composable
fun PermissionsSetupScreen(
    permissions: PermissionSnapshot,
    showSetupRequiredBanner: Boolean = false,
    onRequestPostNotifications: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalRidePilotColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = appString(R.string.back)
                )
            }
            SectionHeading(text = appString(R.string.permissions_title))
        }

        if (showSetupRequiredBanner && !permissions.allRecommendedReady) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = ext.dangerRed.copy(alpha = 0.12f),
                border = BorderStroke(1.5.dp, ext.dangerRed)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = ext.dangerRed
                    )
                    Text(
                        text = appString(R.string.complete_setup_first_banner),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.dangerRed
                    )
                }
            }
        }

        PermissionItemCard(
            title = appString(R.string.perm_notifications_title),
            description = appString(R.string.perm_notifications_desc),
            granted = permissions.postNotificationsGranted,
            onAction = onRequestPostNotifications
        )

        PermissionItemCard(
            title = appString(R.string.perm_notif_access_title),
            description = appString(R.string.perm_notif_access_desc),
            granted = permissions.notificationListenerEnabled,
            onAction = { PermissionHelper.openNotificationListenerSettings(context) }
        )

        PermissionItemCard(
            title = appString(R.string.perm_accessibility_title),
            description = appString(R.string.perm_accessibility_desc),
            granted = permissions.accessibilityServiceEnabled,
            onAction = { PermissionHelper.openAccessibilitySettings(context) }
        )

        PermissionItemCard(
            title = appString(R.string.perm_battery_title),
            description = appString(R.string.perm_battery_desc),
            granted = permissions.ignoringBatteryOptimizations,
            onAction = { PermissionHelper.openBatteryOptimizationSettings(context) }
        )

        PermissionItemCard(
            title = appString(R.string.perm_overlay_title),
            description = appString(R.string.perm_overlay_desc),
            granted = permissions.overlayPermissionGranted,
            onAction = { PermissionHelper.openOverlaySettings(context) }
        )

        // Realme / Android 13+ Sideload Restricted Settings Tip
        RidePilotCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = appString(R.string.realme_restricted_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = ext.warningAmber
                )
                Text(
                    text = appString(R.string.realme_restricted_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedButton(
                    onClick = { PermissionHelper.openAppDetailsSettings(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(appString(R.string.open_app_info))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun PermissionItemCard(
    title: String,
    description: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    val ext = LocalRidePilotColors.current

    RidePilotCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = if (granted) ext.onlineGreen else ext.warningAmber
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = ext.mutedText
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (granted) appString(R.string.perm_granted) else appString(R.string.perm_required),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (granted) ext.onlineGreen else ext.warningAmber
                )
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (granted) ext.actionNavy else ext.onlineGreen,
                        contentColor = Color.White
                    )
                ) {
                    Text(appString(R.string.open_settings))
                }
            }
        }
    }
}
