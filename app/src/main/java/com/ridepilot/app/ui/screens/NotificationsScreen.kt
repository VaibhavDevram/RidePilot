package com.ridepilot.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.domain.model.AppNotificationCategory
import com.ridepilot.app.domain.model.AppNotificationItem
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.theme.LocalRidePilotColors

@Composable
fun NotificationsScreen(
    isAppActivated: Boolean,
    readNotificationIds: Set<String>,
    onMarkAllRead: (List<String>) -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current

    val items = buildList {
        if (!isAppActivated) {
            add(
                AppNotificationItem(
                    id = "setup_required",
                    title = appString(R.string.notif_setup_title),
                    message = appString(R.string.notif_setup_msg),
                    category = AppNotificationCategory.SYSTEM,
                    timestampLabel = "Action needed",
                    isActionableSetup = true
                )
            )
        }
        add(
            AppNotificationItem(
                id = "feature_area_filter_v1",
                title = appString(R.string.notif_area_title),
                message = appString(R.string.notif_area_msg),
                category = AppNotificationCategory.FEATURE,
                timestampLabel = "Today"
            )
        )
        add(
            AppNotificationItem(
                id = "update_auto_accept_v1",
                title = appString(R.string.notif_auto_title),
                message = appString(R.string.notif_auto_msg),
                category = AppNotificationCategory.UPDATE,
                timestampLabel = "Today"
            )
        )
        add(
            AppNotificationItem(
                id = "offer_mh_launch_v1",
                title = appString(R.string.notif_offer_title),
                message = appString(R.string.notif_offer_msg),
                category = AppNotificationCategory.OFFER,
                timestampLabel = "RidePilot"
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = appString(R.string.back)
                    )
                }
                SectionHeading(text = appString(R.string.notifications_inbox_title))
            }

            TextButton(onClick = { onMarkAllRead(items.map { it.id }) }) {
                Text(appString(R.string.mark_all_read))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.id }) { item ->
                val isUnread = item.id !in readNotificationIds
                val accent = when (item.category) {
                    AppNotificationCategory.SYSTEM -> ext.dangerRed
                    AppNotificationCategory.FEATURE -> ext.onlineGreen
                    AppNotificationCategory.UPDATE -> ext.accentIndigo
                    AppNotificationCategory.OFFER -> ext.warningAmber
                }
                val badgeText = when (item.category) {
                    AppNotificationCategory.SYSTEM -> appString(R.string.notif_badge_system)
                    AppNotificationCategory.FEATURE -> appString(R.string.notif_badge_feature)
                    AppNotificationCategory.UPDATE -> appString(R.string.notif_badge_update)
                    AppNotificationCategory.OFFER -> appString(R.string.notif_badge_offer)
                }
                val icon = when (item.category) {
                    AppNotificationCategory.SYSTEM -> Icons.Rounded.Security
                    AppNotificationCategory.FEATURE -> Icons.Rounded.AutoAwesome
                    AppNotificationCategory.UPDATE -> Icons.Rounded.Campaign
                    AppNotificationCategory.OFFER -> Icons.Rounded.LocalOffer
                }

                RidePilotCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 18) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = accent.copy(alpha = 0.14f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                    }
                                }

                                if (isUnread) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(ext.onlineGreen)
                                    )
                                }
                            }

                            Text(
                                text = item.timestampLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.mutedText
                            )
                        }

                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                            text = item.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.mutedText
                        )

                        if (item.isActionableSetup) {
                            Button(
                                onClick = onOpenPermissionsSetup,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.dangerRed,
                                    contentColor = Color.White
                                )
                            ) {
                                Text(appString(R.string.activate_now_button))
                            }
                        }
                    }
                }
            }
        }
    }
}
