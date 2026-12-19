package com.ridepilot.app.ui.screens

import android.accounts.AccountManager
import android.app.Activity
import android.content.pm.ApplicationInfo
import android.util.Patterns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.domain.model.AppLanguage
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.WorkingCategory
import com.ridepilot.app.ui.components.CityPickerDialog
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.StatePickerDialog
import com.ridepilot.app.ui.components.workingCategoryLabel
import com.ridepilot.app.ui.theme.LocalRidePilotColors

private enum class OnboardingStep {
    WELCOME,
    LANGUAGE,
    AUTH_MOBILE,
    AUTH_GMAIL,
    PROFILE_SETUP
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingFlow(
    preferences: DriverPreferences,
    isAuthBusy: Boolean,
    authError: String?,
    otpSent: Boolean,
    devOtpHint: String?,
    onSelectLanguage: (AppLanguage) -> Unit,
    onRequestOtp: (phoneNumber: String) -> Unit,
    onVerifyOtp: (phoneNumber: String, otp: String) -> Unit,
    onResetOtp: () -> Unit,
    onLinkGmail: (gmail: String) -> Unit,
    onCompleteProfile: (
        name: String,
        stateName: String,
        city: String,
        categories: Set<WorkingCategory>
    ) -> Unit,
    onLogout: () -> Unit,
    onAdminLogin: (phone: String, passkey: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val ext = LocalRidePilotColors.current
    var showAdminDialog by remember { mutableStateOf(false) }
    var adminPinInput by remember { mutableStateOf("") }

    var step by remember {
        mutableStateOf(
            when {
                !preferences.isLoggedIn -> OnboardingStep.WELCOME
                preferences.linkedGmail.isBlank() -> OnboardingStep.AUTH_GMAIL
                else -> OnboardingStep.PROFILE_SETUP
            }
        )
    }

    // Automatically route forward when server auth session updates DriverPreferences
    LaunchedEffect(preferences.isLoggedIn, preferences.linkedGmail, preferences.hasCompletedOnboarding) {
        if (preferences.isLoggedIn && preferences.linkedGmail.isBlank()) {
            step = OnboardingStep.AUTH_GMAIL
        } else if (preferences.isLoggedIn && preferences.linkedGmail.isNotBlank() && !preferences.hasCompletedOnboarding) {
            step = OnboardingStep.PROFILE_SETUP
        } else if (!preferences.isLoggedIn && (step == OnboardingStep.AUTH_GMAIL || step == OnboardingStep.PROFILE_SETUP)) {
            step = OnboardingStep.AUTH_MOBILE
        }
    }

    var phoneInput by remember(preferences.phoneNumber) { mutableStateOf(preferences.phoneNumber) }
    var otpInput by remember { mutableStateOf("") }
    var gmailInput by remember(preferences.linkedGmail) { mutableStateOf(preferences.linkedGmail) }
    var nameInput by remember(preferences.driverName) { mutableStateOf(preferences.driverName) }
    var stateInput by remember(preferences.stateName) { mutableStateOf(preferences.stateName) }
    var cityInput by remember(preferences.city) { mutableStateOf(preferences.city) }
    var selectedCategories by remember(preferences.workingCategories) {
        mutableStateOf(preferences.workingCategories)
    }
    var localError by remember { mutableStateOf<String?>(null) }

    var showStateDialog by remember { mutableStateOf(false) }
    var showCityDialog by remember { mutableStateOf(false) }

    val invalidPhoneMsg = appString(R.string.invalid_phone_error)
    val invalidOtpMsg = appString(R.string.invalid_otp_error)
    val invalidGmailMsg = appString(R.string.invalid_gmail_error)
    val completeFieldsMsg = appString(R.string.profile_validation_error)

    val gmailPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val chosen = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (!chosen.isNullOrBlank()) {
                gmailInput = chosen
                localError = null
            }
        }
    }

    if (showStateDialog) {
        StatePickerDialog(
            selectedState = stateInput,
            onSelectState = { pickedState ->
                if (pickedState != stateInput) {
                    stateInput = pickedState
                    cityInput = ""
                }
                localError = null
                showStateDialog = false
            },
            onDismiss = { showStateDialog = false }
        )
    }

    if (showCityDialog && stateInput.isNotBlank()) {
        CityPickerDialog(
            stateName = stateInput,
            selectedCity = cityInput,
            onSelectCity = { pickedCity ->
                cityInput = pickedCity
                localError = null
                showCityDialog = false
            },
            onDismiss = { showCityDialog = false }
        )
    }

    val stepIndex = when (step) {
        OnboardingStep.WELCOME -> 1
        OnboardingStep.LANGUAGE -> 2
        OnboardingStep.AUTH_MOBILE -> 3
        OnboardingStep.AUTH_GMAIL -> 4
        OnboardingStep.PROFILE_SETUP -> 5
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + step indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.onlineGreen,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = appString(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ext.onlineTint
            ) {
                Text(
                    text = "$stepIndex / 5",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.onlineGreen,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        val combinedError = localError ?: authError
        if (!combinedError.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = ext.dangerRed.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, ext.dangerRed)
            ) {
                Text(
                    text = combinedError,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.dangerRed,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        when (step) {
            OnboardingStep.WELCOME -> {
                RidePilotCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = ext.onlineGreen,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = appString(R.string.app_tagline),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = appString(R.string.welcome_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.mutedText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = { step = OnboardingStep.LANGUAGE },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.onlineGreen)
                        ) {
                            Text(
                                text = appString(R.string.get_started_button),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            OnboardingStep.LANGUAGE -> {
                RidePilotCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = null,
                                tint = ext.onlineGreen
                            )
                            Text(
                                text = appString(R.string.choose_language_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AppLanguage.entries.forEach { lang ->
                            val selected = preferences.language == lang
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectLanguage(lang) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) ext.onlineTint else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) ext.onlineGreen else ext.cardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = lang.nativeName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = ext.onlineGreen
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                localError = null
                                step = OnboardingStep.AUTH_MOBILE
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.onlineGreen)
                        ) {
                            Text(
                                text = appString(R.string.continue_button),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            OnboardingStep.AUTH_MOBILE -> {
                RidePilotCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = ext.onlineGreen
                            )
                            Text(
                                text = appString(R.string.login_welcome_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = appString(R.string.login_welcome_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.mutedText
                        )

                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { input ->
                                phoneInput = input.filter { it.isDigit() }.take(10)
                                localError = null
                            },
                            enabled = !otpSent && !isAuthBusy,
                            label = { Text(appString(R.string.mobile_number_label)) },
                            prefix = { Text("+91 ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (otpSent) {
                            if (!devOtpHint.isNullOrBlank()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = ext.onlineTint,
                                    border = BorderStroke(1.dp, ext.onlineGreen)
                                ) {
                                    Text(
                                        text = appString(R.string.dev_otp_notice, devOtpHint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.onlineGreen,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = otpInput,
                                onValueChange = { input ->
                                    otpInput = input.filter { it.isDigit() }.take(6)
                                    localError = null
                                },
                                enabled = !isAuthBusy,
                                label = { Text(appString(R.string.otp_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = {
                                        otpInput = ""
                                        localError = null
                                        onResetOtp()
                                    },
                                    enabled = !isAuthBusy
                                ) {
                                    Text(appString(R.string.change_number))
                                }
                                TextButton(
                                    onClick = {
                                        localError = null
                                        onRequestOtp(phoneInput)
                                    },
                                    enabled = !isAuthBusy
                                ) {
                                    Text(appString(R.string.resend_otp_ready))
                                }
                            }

                            Button(
                                onClick = {
                                    if (otpInput.length != 6) {
                                        localError = invalidOtpMsg
                                    } else {
                                        localError = null
                                        onVerifyOtp(phoneInput, otpInput)
                                    }
                                },
                                enabled = !isAuthBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ext.onlineGreen)
                            ) {
                                if (isAuthBusy) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = appString(R.string.verify_otp_button),
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (phoneInput.length != 10) {
                                        localError = invalidPhoneMsg
                                    } else {
                                        localError = null
                                        onRequestOtp(phoneInput)
                                    }
                                },
                                enabled = !isAuthBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ext.onlineGreen)
                            ) {
                                if (isAuthBusy) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = appString(R.string.send_otp_button),
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (isDebuggable) {
                            OutlinedButton(
                                onClick = {
                                    adminPinInput = ""
                                    localError = null
                                    showAdminDialog = true
                                },
                                enabled = !isAuthBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Admin / Developer Login")
                            }
                        }
                    }
                }
            }

            OnboardingStep.AUTH_GMAIL -> {
                RidePilotCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Email,
                                contentDescription = null,
                                tint = ext.onlineGreen
                            )
                            Text(
                                text = appString(R.string.link_gmail_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = appString(R.string.link_gmail_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.mutedText
                        )

                        OutlinedButton(
                            onClick = {
                                val intent = AccountManager.newChooseAccountIntent(
                                    null,
                                    null,
                                    arrayOf("com.google"),
                                    null,
                                    null,
                                    null,
                                    null
                                )
                                gmailPickerLauncher.launch(intent)
                            },
                            enabled = !isAuthBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Email,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(appString(R.string.choose_gmail_button))
                        }

                        OutlinedTextField(
                            value = gmailInput,
                            onValueChange = {
                                gmailInput = it.trim()
                                localError = null
                            },
                            enabled = !isAuthBusy,
                            label = { Text(appString(R.string.gmail_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                if (!Patterns.EMAIL_ADDRESS.matcher(gmailInput).matches() ||
                                    !gmailInput.lowercase().endsWith("@gmail.com")
                                ) {
                                    localError = invalidGmailMsg
                                } else {
                                    localError = null
                                    onLinkGmail(gmailInput.lowercase())
                                }
                            },
                            enabled = !isAuthBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.onlineGreen)
                        ) {
                            if (isAuthBusy) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = appString(R.string.continue_button),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        TextButton(
                            onClick = onLogout,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(appString(R.string.change_number))
                        }
                    }
                }
            }

            OnboardingStep.PROFILE_SETUP -> {
                RidePilotCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = appString(R.string.profile_setup_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = appString(R.string.profile_setup_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.mutedText
                        )

                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = {
                                nameInput = it
                                localError = null
                            },
                            enabled = !isAuthBusy,
                            label = { Text(appString(R.string.driver_name_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Compulsory State Selector Button -> All Indian States Popup
                        Text(
                            text = appString(R.string.select_state_button),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = { showStateDialog = true },
                            enabled = !isAuthBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Map,
                                contentDescription = null,
                                tint = ext.onlineGreen
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stateInput.ifBlank { appString(R.string.select_state_button) },
                                modifier = Modifier.weight(1f),
                                color = if (stateInput.isBlank()) ext.mutedText else MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = null
                            )
                        }

                        // Compulsory City Selector Button -> Cities of Selected State Popup
                        Text(
                            text = appString(R.string.driver_city_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = { showCityDialog = true },
                            enabled = !isAuthBusy && stateInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationCity,
                                contentDescription = null,
                                tint = if (stateInput.isNotBlank()) ext.onlineGreen else ext.mutedText
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    stateInput.isBlank() -> appString(R.string.select_state_first)
                                    cityInput.isBlank() -> appString(R.string.select_city_button)
                                    else -> cityInput
                                },
                                modifier = Modifier.weight(1f),
                                color = if (cityInput.isBlank()) ext.mutedText else MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = null
                            )
                        }

                        // Compulsory Working / Vehicle Type Selection
                        Text(
                            text = appString(R.string.working_categories_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WorkingCategory.entries.forEach { cat ->
                                val isSelected = selectedCategories.contains(cat)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        val next = selectedCategories.toMutableSet()
                                        if (isSelected && next.size > 1) {
                                            next.remove(cat)
                                        } else {
                                            next.add(cat)
                                        }
                                        selectedCategories = next
                                    },
                                    label = { Text(workingCategoryLabel(cat)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ext.onlineTint,
                                        selectedLabelColor = ext.onlineGreen
                                    )
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (nameInput.isBlank() ||
                                    stateInput.isBlank() ||
                                    cityInput.isBlank() ||
                                    selectedCategories.isEmpty()
                                ) {
                                    localError = completeFieldsMsg
                                } else {
                                    localError = null
                                    onCompleteProfile(
                                        nameInput.trim(),
                                        stateInput,
                                        cityInput,
                                        selectedCategories
                                    )
                                }
                            },
                            enabled = !isAuthBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.onlineGreen)
                        ) {
                            if (isAuthBusy) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = appString(R.string.complete_setup_button),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showAdminDialog && isDebuggable) {
            AlertDialog(
                onDismissRequest = { showAdminDialog = false },
                title = { Text("Admin / Developer Login") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Debug builds support Admin PIN unlock (default PIN: 202600) to bypass subscription paywall during testing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.mutedText
                        )
                        OutlinedTextField(
                            value = adminPinInput,
                            onValueChange = { adminPinInput = it.filter { c -> c.isDigit() || c.isLetter() || c == '-' }.take(24) },
                            label = { Text("Admin PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showAdminDialog = false
                            onAdminLogin(phoneInput, adminPinInput)
                        }
                    ) {
                        Text("Login as Admin")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAdminDialog = false }) {
                        Text(appString(R.string.cancel))
                    }
                }
            )
        }
    }
}
