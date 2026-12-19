package com.ridepilot.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.PermissionSnapshot
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.ui.components.CompactSlideToggle
import com.ridepilot.app.ui.components.FormatUtils
import com.ridepilot.app.ui.components.PlatformLogo
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.theme.LocalRidePilotColors

@Composable
fun PlatformsScreen(
    preferences: DriverPreferences,
    permissions: PermissionSnapshot,
    lastActivityMap: Map<SupportedPlatform, Long>,
    onTogglePlatform: (SupportedPlatform) -> Unit,
    onOpenFilterConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        SectionHeading(text = appString(R.string.platforms_title))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = appString(R.string.platforms_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = ext.mutedText
        )
        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(SupportedPlatform.entries, key = { it.name }) { platform ->
                val isEnabled = platform in preferences.enabledPlatforms
                val isMonitored = isEnabled && preferences.assistantEnabled && permissions.coreAutomationReady
                val lastActivityMillis = lastActivityMap[platform]

                RidePilotCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 18) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                PlatformLogo(platform = platform, size = 44.dp)
                                Column {
                                    Text(
                                        text = platform.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val statusText = when {
                                        isMonitored -> appString(R.string.platform_monitoring)
                                        isEnabled -> appString(R.string.platform_active)
                                        else -> appString(R.string.platform_disabled)
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            isMonitored -> ext.onlineGreen
                                            isEnabled -> MaterialTheme.colorScheme.onSurface
                                            else -> ext.mutedText
                                        }
                                    )
                                }
                            }
                            CompactSlideToggle(
                                checked = isEnabled,
                                onCheckedChange = { onTogglePlatform(platform) },
                                enabledColor = ext.onlineGreen,
                                disabledColor = Color(0xFF9CA3AF)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = platformDescription(platform),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.mutedText
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (platform.supportsAutoAccept) {
                                        appString(R.string.capability_auto_accept)
                                    } else {
                                        appString(R.string.capability_alert_only)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.onlineGreen
                                )
                                Text(
                                    text = if (lastActivityMillis != null) {
                                        appString(
                                            R.string.last_activity_label,
                                            FormatUtils.formatTime(lastActivityMillis)
                                        )
                                    } else {
                                        appString(R.string.no_activity_yet)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.mutedText
                                )
                            }

                            TextButton(onClick = onOpenFilterConfig) {
                                Text(appString(R.string.configure_assistant))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun platformDescription(platform: SupportedPlatform): String {
    return when (platform) {
        SupportedPlatform.UBER -> appString(R.string.platform_desc_uber)
        SupportedPlatform.OLA -> appString(R.string.platform_desc_ola)
        SupportedPlatform.RAPIDO -> appString(R.string.platform_desc_rapido)
        SupportedPlatform.ZOMATO -> appString(R.string.platform_desc_zomato)
        SupportedPlatform.SWIGGY -> appString(R.string.platform_desc_swiggy)
        SupportedPlatform.ZEPTO -> appString(R.string.platform_desc_zepto)
        SupportedPlatform.BLINKIT -> appString(R.string.platform_desc_blinkit)
        SupportedPlatform.INSTAMART -> appString(R.string.platform_desc_instamart)
        SupportedPlatform.FLIPKART_MINUTES -> appString(R.string.platform_desc_flipkart_minutes)
        SupportedPlatform.PORTER -> appString(R.string.platform_desc_porter)
        SupportedPlatform.OTHER -> appString(R.string.platform_desc_other)
    }
}
