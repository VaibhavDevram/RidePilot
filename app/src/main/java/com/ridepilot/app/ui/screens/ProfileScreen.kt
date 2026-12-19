package com.ridepilot.app.ui.screens

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.data.remote.DualOtpChallengeResult
import com.ridepilot.app.domain.model.AppLanguage
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.SubscriptionPlanOption
import com.ridepilot.app.domain.model.SubscriptionTier
import com.ridepilot.app.domain.model.ThemeMode
import com.ridepilot.app.domain.model.WorkingCategory
import com.ridepilot.app.ui.components.CityPickerDialog
import com.ridepilot.app.ui.components.FormatUtils
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.RidePilotLogo
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.components.StatePickerDialog
import com.ridepilot.app.ui.components.workingCategoryLabel
import com.ridepilot.app.ui.theme.LocalRidePilotColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    preferences: DriverPreferences,
    currentTimeMillis: Long,
    totalCapturedRides: Int,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    syncMessage: String?,
    dualOtpChallenge: DualOtpChallengeResult?,
    isContactChangeBusy: Boolean,
    contactChangeError: String?,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSaveProfile: (name: String, stateName: String, city: String, categories: Set<WorkingCategory>) -> Unit,
    onRequestPhoneChange: (newPhoneNumber: String) -> Unit,
    onConfirmPhoneChange: (newPhoneNumber: String, oldOtp: String, newOtp: String, onSuccess: () -> Unit) -> Unit,
    onRequestEmailChange: (newGmail: String) -> Unit,
    onConfirmEmailChange: (newGmail: String, oldOtp: String, newOtp: String, onSuccess: () -> Unit) -> Unit,
    onResetContactChange: () -> Unit,
    onLogout: () -> Unit,
    onSavePostgresUrl: (String) -> Unit,
    onSyncNow: () -> Unit,
    onOpenAssistantConfig: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenTouchLab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalRidePilotColors.current
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var activeContactChangeMode by remember { mutableStateOf<ContactChangeMode?>(null) }
    var syncUrl by remember(preferences.postgresSyncUrl) { mutableStateOf(preferences.postgresSyncUrl) }

    val planName = planDisplayName(preferences.subscriptionTier)
    val remainingMs = preferences.remainingTimeMillis(currentTimeMillis)
    val totalHours = (remainingMs / (60L * 60L * 1000L)).toInt()
    val remainingDays = ((remainingMs + 24L * 60L * 60L * 1000L - 1L) / (24L * 60L * 60L * 1000L)).toInt()
    val remainingLabel = when {
        remainingMs <= 0L -> appString(R.string.plan_none)
        totalHours >= 24 -> appString(R.string.days_remaining_label, remainingDays)
        totalHours >= 1 -> appString(R.string.hours_remaining_label, totalHours)
        else -> appString(
            R.string.minutes_remaining_label,
            (remainingMs / (60L * 1000L)).toInt().coerceAtLeast(1)
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionHeading(text = appString(R.string.profile_settings_title))

        // Blurred Interstellar Tesseract Warp + Animated 3D Bike/Auto/Cab Road Hero Card
        val heroShape = RoundedCornerShape(22.dp)
        val initials = preferences.driverName
            .trim()
            .split(" ")
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "RP" }

        val heroMotion = rememberInfiniteTransition(label = "profile_hero_motion")
        val vehicleFloat by heroMotion.animateFloat(
            initialValue = -1.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "vehicle_float"
        )
        val warpShimmer by heroMotion.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "warp_shimmer"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 16.dp,
                    shape = heroShape,
                    ambientColor = Color(0xFF7C3AED).copy(alpha = 0.55f),
                    spotColor = Color(0xFFF59E0B).copy(alpha = 0.45f)
                )
                .clip(heroShape)
                .background(Color(0xFF0A0D18))
                .clickable { showEditProfileDialog = true }
        ) {
            // Blurred Tesseract Warp Light Streaks Background
            Image(
                painter = painterResource(id = R.drawable.hero_tesseract_warp),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .blur(12.dp)
            )

            // Subtle animated shimmer + readability scrim keeping blurred warp visible
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF070A14).copy(alpha = 0.52f),
                            Color(0xFF0B0E1A).copy(alpha = 0.34f),
                            Color(0xFF070A12).copy(alpha = 0.48f)
                        )
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFF59E0B).copy(alpha = 0.14f + 0.08f * warpShimmer),
                            Color.Transparent
                        ),
                        center = Offset(w * (0.28f + 0.40f * warpShimmer), h * 0.32f),
                        radius = w * 0.45f
                    ),
                    radius = w * 0.45f,
                    center = Offset(w * (0.28f + 0.40f * warpShimmer), h * 0.32f)
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initials,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                            Column {
                                Text(
                                    text = preferences.driverName.ifBlank { appString(R.string.greeting_default) },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationCity,
                                        contentDescription = null,
                                        tint = Color(0xFFFEF08A),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (preferences.stateName.isNotBlank()) {
                                            "${preferences.city}, ${preferences.stateName}"
                                        } else {
                                            preferences.city
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White.copy(alpha = 0.95f)
                                    )
                                }
                            }
                        }

                        RidePilotLogo(size = 38.dp)
                    }

                    // Working Categories Displayed Directly on Hero Card
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        preferences.workingCategories.forEach { cat ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.36f)
                            ) {
                                Text(
                                    text = workingCategoryLabel(cat),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileHeroStatPill(
                            label = appString(R.string.verified_rides_stat),
                            value = totalCapturedRides.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        ProfileHeroStatPill(
                            label = appString(R.string.active_apps_stat),
                            value = preferences.enabledPlatforms.size.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.42f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = Color(0xFFFEF08A),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = appString(R.string.tap_to_edit_profile),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Animated 3D Bike, Auto Rickshaw & Yellow Cab standing side-by-side on road
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.hero_vehicles_3d),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset {
                                IntOffset(x = 0, y = vehicleFloat.dp.toPx().roundToInt())
                            }
                    )
                }
            }
        }

        // Subscription & Account Card — Kept Emerald Green (Money / Plans)
        val subShape = RoundedCornerShape(18.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = subShape,
                    ambientColor = ext.onlineGreen.copy(alpha = 0.45f),
                    spotColor = ext.onlineGreen.copy(alpha = 0.55f)
                ),
            shape = subShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, ext.onlineGreen.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProfileCardHeader(
                    icon = Icons.Rounded.WorkspacePremium,
                    title = appString(R.string.account_subscription_title),
                    tint = ext.onlineGreen
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ext.onlineTint
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = ext.onlineGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = planName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ext.onlineGreen
                        )
                    }
                }

                if (preferences.subscriptionValidUntilMillis > 0L) {
                    Text(
                        text = remainingLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.onlineGreen
                    )
                    Text(
                        text = appString(
                            R.string.subscription_expires_label,
                            FormatUtils.formatTime(preferences.subscriptionValidUntilMillis)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = appString(R.string.active_plan_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText
                )

                if (preferences.phoneNumber.isNotBlank()) {
                    Text(
                        text = appString(R.string.linked_mobile_label, preferences.phoneNumber),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (preferences.linkedGmail.isNotBlank()) {
                    Text(
                        text = appString(R.string.linked_gmail_label, preferences.linkedGmail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.mutedText
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            onResetContactChange()
                            activeContactChangeMode = ContactChangeMode.PHONE
                        }
                    ) {
                        Text(appString(R.string.change_phone_button))
                    }
                    TextButton(
                        onClick = {
                            onResetContactChange()
                            activeContactChangeMode = ContactChangeMode.EMAIL
                        }
                    ) {
                        Text(appString(R.string.change_gmail_button))
                    }
                    TextButton(onClick = onLogout) {
                        Text(appString(R.string.logout_button), color = ext.dangerRed)
                    }
                }
            }
        }

        // Language & Appearance Card
        RidePilotCard(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 6.dp,
                    shape = RoundedCornerShape(18.dp),
                    ambientColor = Color(0xFF7C3AED).copy(alpha = 0.25f),
                    spotColor = Color(0xFFDC2626).copy(alpha = 0.20f)
                )
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProfileCardHeader(
                    icon = Icons.Rounded.Language,
                    title = appString(R.string.language_label),
                    tint = Color(0xFF7C3AED)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = preferences.language == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang.nativeName) }
                        )
                    }
                }

                ProfileCardHeader(
                    icon = Icons.Rounded.Palette,
                    title = appString(R.string.theme_label),
                    tint = Color(0xFFEA580C)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = preferences.themeMode == ThemeMode.SYSTEM,
                        onClick = { onSelectTheme(ThemeMode.SYSTEM) },
                        label = { Text(appString(R.string.theme_system)) }
                    )
                    FilterChip(
                        selected = preferences.themeMode == ThemeMode.LIGHT,
                        onClick = { onSelectTheme(ThemeMode.LIGHT) },
                        label = { Text(appString(R.string.theme_light)) }
                    )
                    FilterChip(
                        selected = preferences.themeMode == ThemeMode.DARK,
                        onClick = { onSelectTheme(ThemeMode.DARK) },
                        label = { Text(appString(R.string.theme_dark)) }
                    )
                }
            }
        }

        // Quick Controls (Filters & Permissions)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onOpenAssistantConfig,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.onlineGreen,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(appString(R.string.manage_filters))
            }
            Button(
                onClick = onOpenPermissions,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF111318),
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(appString(R.string.setup_permissions))
            }
        }

        val context = androidx.compose.ui.platform.LocalContext.current
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebuggable) {
            OutlinedButton(
                onClick = onOpenTouchLab,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(appString(R.string.touch_lab_button))
            }
        }

        // PostgreSQL Backend Sync Card
        RidePilotCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProfileCardHeader(
                    icon = Icons.Rounded.CloudSync,
                    title = appString(R.string.postgres_sync_title),
                    tint = ext.mutedText
                )
                Text(
                    text = appString(R.string.postgres_sync_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.mutedText
                )
                Text(
                    text = appString(R.string.pending_sync_count, pendingSyncCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.warningAmber
                )
                OutlinedTextField(
                    value = syncUrl,
                    onValueChange = { syncUrl = it },
                    label = { Text(appString(R.string.postgres_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!syncMessage.isNullOrBlank()) {
                    Text(
                        text = syncMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.mutedText
                    )
                }
                Button(
                    onClick = {
                        onSavePostgresUrl(syncUrl)
                        onSyncNow()
                    },
                    enabled = !isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.actionNavy,
                        contentColor = Color.White
                    )
                ) {
                    Text(appString(R.string.sync_now))
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
    }

    if (showEditProfileDialog) {
        EditDriverProfileDialog(
            initialName = preferences.driverName,
            initialState = preferences.stateName,
            initialCity = preferences.city,
            initialCategories = preferences.workingCategories,
            onDismiss = { showEditProfileDialog = false },
            onSave = { newName, newState, newCity, newCategories ->
                onSaveProfile(newName, newState, newCity, newCategories)
                showEditProfileDialog = false
            }
        )
    }

    activeContactChangeMode?.let { mode ->
        DualOtpContactChangeDialog(
            mode = mode,
            currentPhone = preferences.phoneNumber,
            currentGmail = preferences.linkedGmail,
            isBusy = isContactChangeBusy,
            errorMessage = contactChangeError,
            dualOtpChallenge = dualOtpChallenge,
            onRequestChange = { newValue ->
                if (mode == ContactChangeMode.PHONE) {
                    onRequestPhoneChange(newValue)
                } else {
                    onRequestEmailChange(newValue)
                }
            },
            onConfirmChange = { newValue, oldOtp, newOtp ->
                if (mode == ContactChangeMode.PHONE) {
                    onConfirmPhoneChange(newValue, oldOtp, newOtp) {
                        activeContactChangeMode = null
                    }
                } else {
                    onConfirmEmailChange(newValue, oldOtp, newOtp) {
                        activeContactChangeMode = null
                    }
                }
            },
            onDismiss = {
                onResetContactChange()
                activeContactChangeMode = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditDriverProfileDialog(
    initialName: String,
    initialState: String,
    initialCity: String,
    initialCategories: Set<WorkingCategory>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Set<WorkingCategory>) -> Unit
) {
    val ext = LocalRidePilotColors.current
    var name by remember { mutableStateOf(initialName) }
    var stateName by remember { mutableStateOf(initialState) }
    var city by remember { mutableStateOf(initialCity) }
    var selectedCategories by remember { mutableStateOf(initialCategories) }
    var showStateDialog by remember { mutableStateOf(false) }
    var showCityDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val profileValidationMsg = appString(R.string.profile_validation_error)

    if (showStateDialog) {
        StatePickerDialog(
            selectedState = stateName,
            onSelectState = { picked ->
                if (picked != stateName) {
                    stateName = picked
                    city = ""
                }
                validationError = null
                showStateDialog = false
            },
            onDismiss = { showStateDialog = false }
        )
    }

    if (showCityDialog && stateName.isNotBlank()) {
        CityPickerDialog(
            stateName = stateName,
            selectedCity = city,
            onSelectCity = { picked ->
                city = picked
                validationError = null
                showCityDialog = false
            },
            onDismiss = { showCityDialog = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(R.string.edit_profile_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text(appString(R.string.driver_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showStateDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = null,
                        tint = ext.onlineGreen
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stateName.ifBlank { appString(R.string.select_state_button) },
                        modifier = Modifier.weight(1f),
                        color = if (stateName.isBlank()) ext.mutedText else MaterialTheme.colorScheme.onSurface
                    )
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                }
                OutlinedButton(
                    onClick = { showCityDialog = true },
                    enabled = stateName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationCity,
                        contentDescription = null,
                        tint = if (stateName.isNotBlank()) ext.onlineGreen else ext.mutedText
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            stateName.isBlank() -> appString(R.string.select_state_first)
                            city.isBlank() -> appString(R.string.select_city_button)
                            else -> city
                        },
                        modifier = Modifier.weight(1f),
                        color = if (city.isBlank()) ext.mutedText else MaterialTheme.colorScheme.onSurface
                    )
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                }
                Text(
                    text = appString(R.string.working_categories_label),
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WorkingCategory.entries.forEach { cat ->
                        val selected = cat in selectedCategories
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = selectedCategories.toMutableSet()
                                if (selected && next.size > 1) next.remove(cat) else next.add(cat)
                                selectedCategories = next
                            },
                            label = { Text(workingCategoryLabel(cat)) }
                        )
                    }
                }
                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.dangerRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank() || stateName.isBlank() || city.isBlank() || selectedCategories.isEmpty()) {
                        validationError = profileValidationMsg
                    } else {
                        onSave(name.trim(), stateName, city, selectedCategories)
                    }
                }
            ) {
                Text(appString(R.string.save_profile))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(appString(R.string.back))
            }
        }
    )
}



@Composable
private fun ProfileHeroStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.24f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.88f)
            )
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ProfileCardHeader(
    icon: ImageVector,
    title: String,
    tint: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
