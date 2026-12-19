package com.ridepilot.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.domain.model.AppLanguage
import com.ridepilot.app.domain.model.AutomationStatusState
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.EarningsSummary
import com.ridepilot.app.domain.model.FilterProfilePreset
import com.ridepilot.app.domain.model.PermissionSnapshot
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.domain.model.ThemeMode
import com.ridepilot.app.ui.components.ActivationSlideBadge
import com.ridepilot.app.ui.components.CompactSlideToggle
import com.ridepilot.app.ui.components.DashboardMetricCard
import com.ridepilot.app.ui.components.FormatUtils
import com.ridepilot.app.ui.components.PlatformLogo
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.RidePilotLogo
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.theme.LocalRidePilotColors
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    preferences: DriverPreferences,
    summary: EarningsSummary,
    weeklyEarnings: Double,
    monthlyEarnings: Double,
    automationState: AutomationStatusState,
    permissions: PermissionSnapshot,
    onToggleOnline: () -> Unit,
    onTogglePlatform: (SupportedPlatform) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onApplyFilterProfile: (FilterProfilePreset) -> Unit,
    onOpenAssistantConfig: () -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfileTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current
    val systemDark = isSystemInDarkTheme()
    val currentlyDark = when (preferences.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val isAppActivated = permissions.allRecommendedReady

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showModeDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Energetic Red-Yellow Flash Hero Header with Dark Black Bell & Profile Icons
        FlashHeroHeader(
            driverName = preferences.driverName,
            city = preferences.city,
            enabledPlatformCount = preferences.enabledPlatforms.size,
            hasUnreadNotifications = !isAppActivated ||
                preferences.readNotificationIds.size < 3,
            onOpenNotifications = onOpenNotifications,
            onOpenProfileTab = onOpenProfileTab
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Dark Green & Light Green Automation Card with Animated 2D Jumping Car
        AutomationStatusHeroCard(
            preferences = preferences,
            automationState = automationState,
            onToggleOnline = onToggleOnline
        )

        Spacer(modifier = Modifier.height(22.dp))

        // Verified Earnings Overview
        SectionHeading(text = appString(R.string.todays_overview))
        Spacer(modifier = Modifier.height(12.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            DashboardMetricCard(
                title = appString(R.string.todays_earnings),
                value = "₹${FormatUtils.formatRupees(summary.grossEarnings)}",
                accentColor = ext.onlineGreen,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            DashboardMetricCard(
                title = appString(R.string.accepted_rides_label),
                value = summary.acceptedRides.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            EditableMinFareMetricCard(
                minFareRupees = preferences.filterRule.minFareRupees,
                onEditClick = onOpenAssistantConfig,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            DashboardMetricCard(
                title = appString(R.string.active_hours),
                value = FormatUtils.formatHoursFromMinutes(summary.activeMinutes),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = appString(R.string.weekly_earnings_label, FormatUtils.formatRupees(weeklyEarnings)),
                style = MaterialTheme.typography.labelSmall,
                color = ext.mutedText
            )
            Text(
                text = appString(R.string.monthly_earnings_label, FormatUtils.formatRupees(monthlyEarnings)),
                style = MaterialTheme.typography.labelSmall,
                color = ext.mutedText
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Quick Actions: All sleek Black except Filters popping out in Emerald Green
        SectionHeading(text = appString(R.string.quick_actions))
        Spacer(modifier = Modifier.height(12.dp))

        val darkTileBg = Color(0xFF111318)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionTile(
                icon = Icons.Rounded.Language,
                label = appString(R.string.quick_language),
                subLabel = preferences.language.code.uppercase(),
                backgroundColor = darkTileBg,
                contentColor = Color.White,
                onClick = { showLanguageDialog = true },
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = if (currentlyDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                label = if (currentlyDark) {
                    appString(R.string.quick_theme_light)
                } else {
                    appString(R.string.quick_theme_dark)
                },
                subLabel = if (currentlyDark) "DARK" else "LIGHT",
                backgroundColor = darkTileBg,
                contentColor = Color.White,
                onClick = {
                    onSelectTheme(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
                },
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Rounded.Speed,
                label = appString(R.string.quick_mode),
                subLabel = shortProfileLabel(preferences.activeFilterProfile),
                backgroundColor = darkTileBg,
                contentColor = Color.White,
                onClick = { showModeDialog = true },
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Rounded.Tune,
                label = appString(R.string.manage_filters),
                subLabel = "₹${preferences.filterRule.minFareRupees.roundToInt()}+",
                backgroundColor = ext.onlineGreen,
                contentColor = Color.White,
                onClick = onOpenAssistantConfig,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Automation Engine Card: Red when NOT all permissions granted, Green when Activated
        SectionHeading(text = appString(R.string.automation_assistant))
        Spacer(modifier = Modifier.height(12.dp))

        RidePilotCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 18) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = appString(R.string.ridepilot_assistant),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isAppActivated) {
                            ext.onlineTint
                        } else {
                            ext.dangerRed.copy(alpha = 0.14f)
                        },
                        modifier = Modifier.clickable(onClick = onOpenPermissionsSetup)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isAppActivated) {
                                    appString(R.string.activated_status)
                                } else {
                                    appString(R.string.not_activated_status)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isAppActivated) ext.onlineGreen else ext.dangerRed,
                                maxLines = 1
                            )
                            ActivationSlideBadge(isActivated = isAppActivated)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val assistantSubtitle = when {
                    !isAppActivated -> appString(R.string.assistant_not_configured)
                    preferences.assistantEnabled -> appString(
                        R.string.assistant_ready_summary,
                        preferences.filterRule.minFareRupees.roundToInt(),
                        preferences.filterRule.minRupeesPerKm.roundToInt()
                    )
                    else -> appString(R.string.assistant_paused_summary)
                }

                Text(
                    text = assistantSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isAppActivated) ext.mutedText else ext.dangerRed
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenAssistantConfig,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = appString(R.string.manage_filters),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isAppActivated) {
                        OutlinedButton(
                            onClick = onOpenPermissionsSetup,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ext.onlineGreen),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            ActivationSlideBadge(isActivated = true)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = appString(R.string.activated_status),
                                color = ext.onlineGreen,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Button(
                            onClick = onOpenPermissionsSetup,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.dangerRed,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            ActivationSlideBadge(isActivated = false)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = appString(R.string.activate_now_button),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Your Platforms — Curved Outer Box with 2-Column Rows & Green/Grey Sliding Switches
        SectionHeading(text = appString(R.string.enabled_platforms_title))
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = appString(R.string.select_platforms_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = ext.mutedText
        )
        Spacer(modifier = Modifier.height(12.dp))

        val homePlatforms = SupportedPlatform.entries.filter { it != SupportedPlatform.OTHER }
        val platformRows = homePlatforms.chunked(2)

        RidePilotCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadiusDp = 22
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                platformRows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { platform ->
                            val isEnabled = platform in preferences.enabledPlatforms
                            PlatformGridTile(
                                platform = platform,
                                checked = isEnabled,
                                onToggle = { onTogglePlatform(platform) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(appString(R.string.choose_language_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        val selected = preferences.language == lang
                        OutlinedButton(
                            onClick = {
                                onSelectLanguage(lang)
                                showLanguageDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = if (selected) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = ext.onlineTint,
                                    contentColor = ext.onlineGreen
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            }
                        ) {
                            Text(
                                text = lang.nativeName,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(appString(R.string.back))
                }
            }
        )
    }

    if (showModeDialog) {
        AlertDialog(
            onDismissRequest = { showModeDialog = false },
            title = { Text(appString(R.string.choose_filter_profile)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterProfilePreset.entries.forEach { preset ->
                        val selected = preferences.activeFilterProfile == preset
                        OutlinedButton(
                            onClick = {
                                onApplyFilterProfile(preset)
                                showModeDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = if (selected) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = ext.onlineTint,
                                    contentColor = ext.onlineGreen
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            }
                        ) {
                            Text(
                                text = "${fullProfileLabel(preset)} (₹${preset.defaultRule.minFareRupees.toInt()}+ • ₹${preset.defaultRule.minRupeesPerKm.toInt()}/km)",
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showModeDialog = false }) {
                    Text(appString(R.string.back))
                }
            }
        )
    }
}

@Composable
private fun AutomationStatusHeroCard(
    preferences: DriverPreferences,
    automationState: AutomationStatusState,
    onToggleOnline: () -> Unit
) {
    val ext = LocalRidePilotColors.current
    val isOnline = preferences.isOnline
    val statusLabel = when (automationState) {
        AutomationStatusState.ACTIVE -> appString(R.string.state_active)
        AutomationStatusState.READY -> appString(R.string.state_ready)
        AutomationStatusState.PAUSED -> appString(R.string.state_paused)
        AutomationStatusState.PERMISSION_REQUIRED -> appString(R.string.state_permission_required)
    }

    val carAnim = rememberInfiniteTransition(label = "automation_hero_car")
    val jumpProgress by carAnim.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "car_jump"
    )
    val bgSweep by carAnim.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bg_sweep"
    )

    val cardShape = RoundedCornerShape(22.dp)
    val glowColor = if (isOnline) Color(0xFF10B981) else Color(0xFF64748B)

    val bgBrush = if (isOnline) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF064E3B),
                Color(0xFF047857),
                Color(0xFF10B981),
                Color(0xFF34D399)
            ),
            start = Offset(0f, 0f),
            end = Offset(980f, 340f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF1E293B),
                Color(0xFF334155),
                Color(0xFF475569),
                Color(0xFF64748B)
            ),
            start = Offset(0f, 0f),
            end = Offset(980f, 340f)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = cardShape,
                ambientColor = glowColor.copy(alpha = 0.50f),
                spotColor = glowColor.copy(alpha = 0.65f)
            )
            .clip(cardShape)
            .background(bgBrush)
    ) {
        // Animated light diagonal sheen + 2D Jumping Car illustration
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height

            val streakOffset = (bgSweep - 0.5f) * w * 0.12f
            val ribbon = Path().apply {
                moveTo(w * 0.42f + streakOffset, 0f)
                lineTo(w * 0.56f + streakOffset, 0f)
                lineTo(w * 0.36f + streakOffset, h)
                lineTo(w * 0.22f + streakOffset, h)
                close()
            }
            drawPath(ribbon, color = Color.White.copy(alpha = if (isOnline) 0.12f else 0.06f))

            // 2D Jumping Car positioned cleanly on the right upper area
            val groundY = h * 0.52f
            val carWidth = (w * 0.24f).coerceIn(130f, 210f)
            val carHeight = carWidth * 0.46f
            val carCenterX = w * 0.80f
            val bounceOffset = if (isOnline) -jumpProgress * (carHeight * 0.36f) else 0f
            val carLeft = carCenterX - carWidth * 0.5f
            val carTop = groundY - carHeight + bounceOffset

            // Ground shadow oval (shrinks slightly when car jumps higher)
            val shadowScale = if (isOnline) (1f - 0.28f * jumpProgress) else 1f
            drawOval(
                color = Color.Black.copy(alpha = if (isOnline) 0.28f else 0.22f),
                topLeft = Offset(
                    carCenterX - (carWidth * 0.44f * shadowScale),
                    groundY - 4f
                ),
                size = Size(carWidth * 0.88f * shadowScale, 12f)
            )

            // Dashed road lines beneath the car
            for (i in 0..2) {
                val dashX = carLeft - 14f + i * (carWidth * 0.42f)
                drawRoundRect(
                    color = Color.White.copy(alpha = if (isOnline) 0.36f else 0.18f),
                    topLeft = Offset(dashX, groundY + 12f),
                    size = Size(carWidth * 0.24f, 4f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }

            // Motion speed streaks when online
            if (isOnline) {
                drawRoundRect(
                    color = Color(0xFFA7F3D0).copy(alpha = 0.65f),
                    topLeft = Offset(carLeft - 30f, carTop + carHeight * 0.42f),
                    size = Size(22f, 4f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                drawRoundRect(
                    color = Color(0xFFA7F3D0).copy(alpha = 0.45f),
                    topLeft = Offset(carLeft - 20f, carTop + carHeight * 0.62f),
                    size = Size(14f, 4f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }

            // 2D Car Cabin (Top roof)
            val cabinPath = Path().apply {
                moveTo(carLeft + carWidth * 0.22f, carTop + carHeight * 0.42f)
                lineTo(carLeft + carWidth * 0.35f, carTop)
                lineTo(carLeft + carWidth * 0.68f, carTop)
                lineTo(carLeft + carWidth * 0.82f, carTop + carHeight * 0.42f)
                close()
            }
            drawPath(
                path = cabinPath,
                color = if (isOnline) Color(0xFFECFDF5) else Color(0xFFCBD5E1)
            )

            // Car Window Tint
            val windowPath = Path().apply {
                moveTo(carLeft + carWidth * 0.28f, carTop + carHeight * 0.39f)
                lineTo(carLeft + carWidth * 0.38f, carTop + carHeight * 0.09f)
                lineTo(carLeft + carWidth * 0.65f, carTop + carHeight * 0.09f)
                lineTo(carLeft + carWidth * 0.76f, carTop + carHeight * 0.39f)
                close()
            }
            drawPath(
                path = windowPath,
                color = if (isOnline) Color(0xFF065F46) else Color(0xFF334155)
            )

            // 2D Car Lower Body
            drawRoundRect(
                color = if (isOnline) Color.White else Color(0xFFE2E8F0),
                topLeft = Offset(carLeft, carTop + carHeight * 0.38f),
                size = Size(carWidth, carHeight * 0.44f),
                cornerRadius = CornerRadius(carHeight * 0.18f, carHeight * 0.18f)
            )

            // Glowing Headlight
            drawCircle(
                color = if (isOnline) Color(0xFFFACC15) else Color(0xFF94A3B8),
                radius = carHeight * 0.09f,
                center = Offset(carLeft + carWidth * 0.93f, carTop + carHeight * 0.56f)
            )

            // Front & Rear Wheels
            val wheelRadius = carHeight * 0.19f
            val wheelY = carTop + carHeight * 0.83f
            listOf(carLeft + carWidth * 0.24f, carLeft + carWidth * 0.76f).forEach { wx ->
                drawCircle(
                    color = Color(0xFF0F172A),
                    radius = wheelRadius,
                    center = Offset(wx, wheelY)
                )
                drawCircle(
                    color = if (isOnline) Color(0xFF34D399) else Color(0xFF94A3B8),
                    radius = wheelRadius * 0.48f,
                    center = Offset(wx, wheelY)
                )
            }
        }

        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = appString(R.string.automation_status_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.32f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when (automationState) {
                                        AutomationStatusState.ACTIVE, AutomationStatusState.READY ->
                                            Color(0xFF6EE7B7)
                                        AutomationStatusState.PERMISSION_REQUIRED ->
                                            Color(0xFFFCA5A5)
                                        AutomationStatusState.PAUSED ->
                                            Color(0xFFCBD5E1)
                                    }
                                )
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (isOnline) {
                    appString(R.string.status_online)
                } else {
                    appString(R.string.status_offline)
                },
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = onToggleOnline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isOnline) Color(0xFF052E16) else ext.onlineGreen,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (isOnline) {
                        appString(R.string.stop_automation)
                    } else {
                        appString(R.string.start_automation)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun EditableMinFareMetricCard(
    minFareRupees: Double,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current
    RidePilotCard(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onEditClick),
        cornerRadiusDp = 18
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = appString(R.string.min_fare_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ext.onlineTint
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = appString(R.string.edit_button),
                            tint = ext.onlineGreen,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = appString(R.string.edit_button),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ext.onlineGreen
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "₹${FormatUtils.formatRupees(minFareRupees)}",
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FlashHeroHeader(
    driverName: String,
    city: String,
    enabledPlatformCount: Int,
    hasUnreadNotifications: Boolean,
    onOpenNotifications: () -> Unit,
    onOpenProfileTab: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "flash_header")
    val flashShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flash_shift"
    )

    val heroGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFFD90429),
            Color(0xFFEF233C),
            Color(0xFFF97316),
            Color(0xFFFACC15)
        ),
        start = Offset(0f, 0f),
        end = Offset(950f, 180f)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(heroGradient)
    ) {
        // Subtle animated Flash / Power-Ranger diagonal bolt streaks
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val shiftX = (flashShift - 0.5f) * w * 0.14f

            val bolt1 = Path().apply {
                moveTo(w * 0.54f + shiftX, 0f)
                lineTo(w * 0.66f + shiftX, 0f)
                lineTo(w * 0.56f + shiftX, h * 0.56f)
                lineTo(w * 0.68f + shiftX, h * 0.56f)
                lineTo(w * 0.48f + shiftX, h)
                lineTo(w * 0.55f + shiftX, h * 0.62f)
                lineTo(w * 0.44f + shiftX, h * 0.62f)
                close()
            }
            drawPath(bolt1, color = Color(0xFFFFF59D).copy(alpha = 0.20f))

            val streak = Path().apply {
                moveTo(w * 0.74f - shiftX * 0.6f, 0f)
                lineTo(w * 0.84f - shiftX * 0.6f, 0f)
                lineTo(w * 0.68f - shiftX * 0.6f, h)
                lineTo(w * 0.58f - shiftX * 0.6f, h)
                close()
            }
            drawPath(streak, color = Color.White.copy(alpha = 0.14f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                RidePilotLogo(size = 44.dp)
                Column {
                    Text(
                        text = if (driverName.isNotBlank()) {
                            appString(R.string.greeting_driver, driverName)
                        } else {
                            appString(R.string.greeting_default)
                        },
                        fontSize = 19.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2
                    )
                    Text(
                        text = "$city • ${appString(R.string.active_platforms_count, enabledPlatformCount)}",
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 2
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenNotifications) {
                    Box {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = appString(R.string.notifications_inbox_title),
                            tint = Color(0xFF09090B)
                        )
                        if (hasUnreadNotifications) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFD90429))
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                }
                IconButton(onClick = onOpenProfileTab) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = appString(R.string.nav_profile),
                        tint = Color(0xFF09090B)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlatformGridTile(
    platform: SupportedPlatform,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current
    val offTrackColor = Color(0xFF9CA3AF)
    val offGlowColor = Color(0xFF94A3B8)
    val tileShape = RoundedCornerShape(14.dp)
    val glowColor = if (checked) ext.onlineGreen else offGlowColor

    Surface(
        modifier = modifier
            .shadow(
                elevation = 8.dp,
                shape = tileShape,
                ambientColor = glowColor.copy(alpha = 0.55f),
                spotColor = glowColor.copy(alpha = 0.70f)
            )
            .clip(tileShape)
            .clickable(onClick = onToggle),
        shape = tileShape,
        color = if (checked) {
            ext.onlineTint.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
        },
        border = BorderStroke(
            1.5.dp,
            if (checked) ext.onlineGreen.copy(alpha = 0.55f) else offGlowColor.copy(alpha = 0.65f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            ) {
                PlatformLogo(platform = platform, size = 30.dp)
                Text(
                    text = platform.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            CompactSlideToggle(
                checked = checked,
                onCheckedChange = { onToggle() },
                enabledColor = ext.onlineGreen,
                disabledColor = offTrackColor
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    subLabel: String,
    backgroundColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = backgroundColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(21.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun shortProfileLabel(preset: FilterProfilePreset): String {
    return when (preset) {
        FilterProfilePreset.NORMAL -> "NORMAL"
        FilterProfilePreset.HIGH -> "HIGH ₹"
        FilterProfilePreset.LITE -> "LITE"
    }
}

@Composable
private fun fullProfileLabel(preset: FilterProfilePreset): String {
    return when (preset) {
        FilterProfilePreset.NORMAL -> appString(R.string.profile_normal)
        FilterProfilePreset.HIGH -> appString(R.string.profile_high)
        FilterProfilePreset.LITE -> appString(R.string.profile_lite)
    }
}
