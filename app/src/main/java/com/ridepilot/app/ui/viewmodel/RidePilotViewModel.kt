package com.ridepilot.app.ui.viewmodel

import android.app.Application
import android.content.pm.ApplicationInfo
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ridepilot.app.RidePilotApplication
import com.ridepilot.app.core.permissions.PermissionHelper
import com.ridepilot.app.data.remote.ApiResponse
import com.ridepilot.app.data.remote.DualOtpChallengeResult
import com.ridepilot.app.data.remote.RemoteDriverDto
import com.ridepilot.app.domain.filter.PlatformOfferParser
import com.ridepilot.app.domain.filter.RideFilterEngine
import com.ridepilot.app.domain.model.AppLanguage
import com.ridepilot.app.domain.model.AutomationStatusState
import com.ridepilot.app.domain.model.DailyChartPoint
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.EarningsSummary
import com.ridepilot.app.domain.model.FilterProfilePreset
import com.ridepilot.app.domain.model.FilterRule
import com.ridepilot.app.domain.model.OfferEvaluation
import com.ridepilot.app.domain.model.PaymentOrder
import com.ridepilot.app.domain.model.PermissionSnapshot
import com.ridepilot.app.domain.model.PlatformBreakdown
import com.ridepilot.app.domain.model.RideRecord
import com.ridepilot.app.domain.model.RideSource
import com.ridepilot.app.domain.model.RideStatus
import com.ridepilot.app.domain.model.SubscriptionPlanOption
import com.ridepilot.app.domain.model.SubscriptionTier
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.domain.model.SyncStatus
import com.ridepilot.app.domain.model.ThemeMode
import com.ridepilot.app.domain.model.WorkingCategory
import com.ridepilot.app.service.RideAlertAudioPlayer
import com.ridepilot.app.service.RidePilotForegroundService
import com.ridepilot.app.service.adb.AdbAuthState
import com.ridepilot.app.service.adb.AdbAvailabilityReport
import com.ridepilot.app.service.adb.AdbConnectionState
import com.ridepilot.app.service.adb.AdbEndpointInfo
import com.ridepilot.app.service.adb.AdbLogEntry
import com.ridepilot.app.service.adb.AdbPairingState
import com.ridepilot.app.service.adb.WirelessADBManager
import com.ridepilot.app.service.touch.GestureRequest
import com.ridepilot.app.service.touch.GestureType
import com.ridepilot.app.service.touch.TouchBackendStatus
import com.ridepilot.app.service.touch.TouchExecutionResult
import com.ridepilot.app.service.touch.TouchExecutionState
import com.ridepilot.app.service.touch.TouchInteractionBackend
import com.ridepilot.app.service.touch.TouchInteractionManager
import com.ridepilot.app.service.touch.TouchLogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class MainTab {
    HOME,
    PLATFORMS,
    HISTORY,
    EARNINGS,
    PROFILE
}

enum class SubScreen {
    NONE,
    ASSISTANT_CONFIG,
    PERMISSIONS_SETUP,
    NOTIFICATIONS,
    TOUCH_TEST
}

data class TouchLabUiState(
    val state: TouchExecutionState = TouchExecutionState.IDLE,
    val accessibilityBound: Boolean = false,
    val uiAutomationAttached: Boolean = false,
    val backendStatuses: List<TouchBackendStatus> = emptyList(),
    val lastResult: TouchExecutionResult? = null,
    val logs: List<TouchLogEntry> = emptyList()
)

data class WirelessAdbUiState(
    val availability: AdbAvailabilityReport? = null,
    val connectionState: AdbConnectionState = AdbConnectionState.DISCONNECTED,
    val pairingState: AdbPairingState = AdbPairingState.NOT_PAIRED,
    val authState: AdbAuthState = AdbAuthState.UNAUTHENTICATED,
    val statusMessage: String = "",
    val remoteBanner: String = "",
    val keyFingerprint: String = "",
    val discoveredEndpoints: List<AdbEndpointInfo> = emptyList(),
    val logs: List<AdbLogEntry> = emptyList()
)

enum class RideFilterChip {
    ALL,
    ACCEPTED,
    COMPLETED,
    FILTERED
}

enum class EarningsRange(val days: Int) {
    TODAY(1),
    WEEK(7),
    MONTH(30)
}

class RidePilotViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RidePilotApplication
    private val prefsRepo = app.container.preferencesRepository
    private val rideRepo = app.container.rideRepository
    private val paymentGateway = app.container.paymentGateway
    private val apiClient = app.container.apiClient
    private val touchManager = app.container.touchInteractionManager
    private val wirelessAdbManager = app.container.wirelessAdbManager

    val preferences: StateFlow<DriverPreferences> = prefsRepo.preferences
    val rides: StateFlow<List<RideRecord>> = rideRepo.rides
    val todaySummary: StateFlow<EarningsSummary> = rideRepo.todaySummary

    private val _selectedTab = MutableStateFlow(MainTab.HOME)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _subScreen = MutableStateFlow(SubScreen.NONE)
    val subScreen: StateFlow<SubScreen> = _subScreen.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionHelper.snapshot(application))
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _simulatorResult = MutableStateFlow<OfferEvaluation?>(null)
    val simulatorResult: StateFlow<OfferEvaluation?> = _simulatorResult.asStateFlow()

    private val _subscriptionPlans = MutableStateFlow<List<SubscriptionPlanOption>>(emptyList())
    val subscriptionPlans: StateFlow<List<SubscriptionPlanOption>> = _subscriptionPlans.asStateFlow()

    private val _selectedPlanTier = MutableStateFlow(SubscriptionTier.NONE)
    val selectedPlanTier: StateFlow<SubscriptionTier> = _selectedPlanTier.asStateFlow()

    private val _activePaymentOrder = MutableStateFlow<PaymentOrder?>(null)
    val activePaymentOrder: StateFlow<PaymentOrder?> = _activePaymentOrder.asStateFlow()

    private val _isPaymentBusy = MutableStateFlow(false)
    val isPaymentBusy: StateFlow<Boolean> = _isPaymentBusy.asStateFlow()

    private val _paymentStatusMessage = MutableStateFlow<String?>(null)
    val paymentStatusMessage: StateFlow<String?> = _paymentStatusMessage.asStateFlow()

    private val _isPaywallCheckoutOpen = MutableStateFlow(false)
    val isPaywallCheckoutOpen: StateFlow<Boolean> = _isPaywallCheckoutOpen.asStateFlow()

    private val _setupRequiredPrompt = MutableStateFlow(false)
    val setupRequiredPrompt: StateFlow<Boolean> = _setupRequiredPrompt.asStateFlow()

    // Server Auth & Profile Flows
    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _otpSent = MutableStateFlow(false)
    val otpSent: StateFlow<Boolean> = _otpSent.asStateFlow()

    private val _devOtpHint = MutableStateFlow<String?>(null)
    val devOtpHint: StateFlow<String?> = _devOtpHint.asStateFlow()

    // Dual-OTP Contact Change Flows
    private val _dualOtpChallenge = MutableStateFlow<DualOtpChallengeResult?>(null)
    val dualOtpChallenge: StateFlow<DualOtpChallengeResult?> = _dualOtpChallenge.asStateFlow()

    private val _isContactChangeBusy = MutableStateFlow(false)
    val isContactChangeBusy: StateFlow<Boolean> = _isContactChangeBusy.asStateFlow()

    private val _contactChangeError = MutableStateFlow<String?>(null)
    val contactChangeError: StateFlow<String?> = _contactChangeError.asStateFlow()

    private val _touchLabState = MutableStateFlow(
        TouchLabUiState(
            backendStatuses = touchManager.inspectBackendStatuses(application)
        )
    )
    val touchLabState: StateFlow<TouchLabUiState> = _touchLabState.asStateFlow()

    private val touchStateListener = TouchInteractionManager.StateListener { state, bound, uiAuto, lastResult, logs ->
        _touchLabState.value = TouchLabUiState(
            state = state,
            accessibilityBound = bound,
            uiAutomationAttached = uiAuto,
            backendStatuses = touchManager.inspectBackendStatuses(app),
            lastResult = lastResult,
            logs = logs
        )
    }

    private val _wirelessAdbState = MutableStateFlow(
        WirelessAdbUiState(
            availability = wirelessAdbManager.inspectAvailability(application),
            keyFingerprint = wirelessAdbManager.getKeyFingerprint(application)
        )
    )
    val wirelessAdbState: StateFlow<WirelessAdbUiState> = _wirelessAdbState.asStateFlow()

    private val wirelessAdbListener = WirelessADBManager.StateListener { connState, pairState, authState, msg, banner, fp, endpoints, adbLogs ->
        _wirelessAdbState.value = WirelessAdbUiState(
            availability = wirelessAdbManager.inspectAvailability(app),
            connectionState = connState,
            pairingState = pairState,
            authState = authState,
            statusMessage = msg,
            remoteBanner = banner,
            keyFingerprint = fp,
            discoveredEndpoints = endpoints,
            logs = adbLogs
        )
    }

    init {
        touchManager.addStateListener(touchStateListener)
        wirelessAdbManager.addStateListener(wirelessAdbListener)
        viewModelScope.launch {
            _subscriptionPlans.value = paymentGateway.fetchPlans(prefsRepo.current.postgresSyncUrl)
            val token = prefsRepo.current.authToken
            if (token.isNotBlank()) {
                when (val meResult = apiClient.fetchMe(prefsRepo.current.postgresSyncUrl, token)) {
                    is ApiResponse.Success -> prefsRepo.updateFromRemoteDriver(meResult.data)
                    is ApiResponse.Error -> Unit
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _subScreen.value = SubScreen.NONE
        _selectedTab.value = tab
    }

    fun openSubScreen(screen: SubScreen, requireSetupMessage: Boolean = false) {
        if (screen == SubScreen.PERMISSIONS_SETUP) {
            _setupRequiredPrompt.value = requireSetupMessage
        } else {
            _setupRequiredPrompt.value = false
        }
        _subScreen.value = screen
    }

    fun closeSubScreen() {
        _setupRequiredPrompt.value = false
        _subScreen.value = SubScreen.NONE
    }

    fun refreshPermissions() {
        val snapshot = PermissionHelper.snapshot(app)
        _permissions.value = snapshot
        val wasAutoPaused = prefsRepo.consumeAutoPausedDueToPermission()
        if ((prefsRepo.current.isOnline || wasAutoPaused) && !snapshot.allRecommendedReady) {
            if (prefsRepo.current.isOnline) {
                prefsRepo.setOnline(false)
                rideRepo.endShiftSession()
                RidePilotForegroundService.stop(app)
            }
            _setupRequiredPrompt.value = true
            _subScreen.value = SubScreen.PERMISSIONS_SETUP
        }
    }

    fun automationStatus(): AutomationStatusState {
        val prefs = preferences.value
        val perms = permissions.value
        return when {
            !perms.allRecommendedReady -> AutomationStatusState.PERMISSION_REQUIRED
            prefs.isOnline && prefs.assistantEnabled -> AutomationStatusState.ACTIVE
            prefs.isOnline -> AutomationStatusState.READY
            else -> AutomationStatusState.PAUSED
        }
    }

    fun toggleOnline() {
        val nextOnline = !prefsRepo.current.isOnline
        prefsRepo.setOnline(nextOnline)
        if (nextOnline) {
            if (!prefsRepo.current.assistantEnabled && _permissions.value.coreAutomationReady) {
                prefsRepo.setAssistantConfig(
                    assistantEnabled = true,
                    autoLogFromNotifications = prefsRepo.current.autoLogFromNotifications,
                    accessibilityAssistEnabled = _permissions.value.accessibilityServiceEnabled,
                    filterRule = prefsRepo.current.filterRule
                )
            }
            rideRepo.startShiftSession()
            RidePilotForegroundService.start(app)
            RideAlertAudioPlayer.playStartAutomationChime()
        } else {
            rideRepo.endShiftSession()
            RidePilotForegroundService.stop(app)
        }
    }

    fun setLanguage(language: AppLanguage) {
        prefsRepo.setLanguage(language)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefsRepo.setThemeMode(mode)
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun resetOtpFlow() {
        _otpSent.value = false
        _devOtpHint.value = null
        _authError.value = null
    }

    fun requestLoginOtp(phoneNumber: String) {
        if (_isAuthBusy.value) return
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = apiClient.requestOtp(prefsRepo.current.postgresSyncUrl, phoneNumber)) {
                is ApiResponse.Success -> {
                    if (res.data.sent) {
                        _otpSent.value = true
                        _devOtpHint.value = res.data.devOtp
                    } else {
                        _authError.value = "Could not send OTP"
                    }
                }
                is ApiResponse.Error -> {
                    _authError.value = res.message
                }
            }
            _isAuthBusy.value = false
        }
    }

    fun verifyLoginOtp(phoneNumber: String, otp: String) {
        if (_isAuthBusy.value) return
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = apiClient.verifyOtp(
                baseUrl = prefsRepo.current.postgresSyncUrl,
                phoneNumber = phoneNumber,
                otp = otp,
                language = prefsRepo.current.language
            )) {
                is ApiResponse.Success -> {
                    prefsRepo.applyAuthSession(res.data.token, res.data.driver)
                    _otpSent.value = false
                    _devOtpHint.value = null
                    _subscriptionPlans.value = paymentGateway.fetchPlans(prefsRepo.current.postgresSyncUrl)
                }
                is ApiResponse.Error -> {
                    _authError.value = res.message
                }
            }
            _isAuthBusy.value = false
        }
    }

    fun loginAsAdmin(passkey: String, phoneOverride: String = "") {
        if (_isAuthBusy.value) return
        val trimmedKey = passkey.trim()
        if (trimmedKey.length < 4) {
            _authError.value = "Enter Admin PIN"
            return
        }
        val activePhone = phoneOverride.trim().ifBlank { prefsRepo.current.phoneNumber }.ifBlank { "9999999999" }
        val isDebuggable = (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = apiClient.adminLogin(
                baseUrl = prefsRepo.current.postgresSyncUrl,
                phoneNumber = activePhone,
                passkey = trimmedKey,
                language = prefsRepo.current.language
            )) {
                is ApiResponse.Success -> {
                    prefsRepo.applyAuthSession(res.data.token, res.data.driver)
                    _otpSent.value = false
                    _devOtpHint.value = null
                    _isPaywallCheckoutOpen.value = false
                    _subscriptionPlans.value = paymentGateway.fetchPlans(prefsRepo.current.postgresSyncUrl)
                }
                is ApiResponse.Error -> {
                    if (isDebuggable && res.code == 0 && trimmedKey == DEBUG_ADMIN_PIN) {
                        val oneYearMs = 365L * 24L * 60L * 60L * 1000L
                        val adminDto = RemoteDriverDto(
                            id = "debug-admin",
                            phoneNumber = activePhone,
                            linkedGmail = prefsRepo.current.linkedGmail.ifBlank { "admin@ridepilot.local" },
                            fullName = prefsRepo.current.driverName.ifBlank { "RidePilot Admin" },
                            stateName = prefsRepo.current.stateName.ifBlank { "Maharashtra" },
                            cityName = prefsRepo.current.city.ifBlank { "Thane" },
                            workingCategories = prefsRepo.current.workingCategories.ifEmpty {
                                setOf(WorkingCategory.AUTO, WorkingCategory.CAB)
                            },
                            preferredLanguage = prefsRepo.current.language,
                            subscriptionTier = SubscriptionTier.MONTHLY,
                            subscriptionValidUntilMillis = System.currentTimeMillis() + oneYearMs
                        )
                        prefsRepo.applyAuthSession(token = "", driver = adminDto)
                        _otpSent.value = false
                        _devOtpHint.value = null
                        _isPaywallCheckoutOpen.value = false
                    } else {
                        _authError.value = res.message
                    }
                }
            }
            _isAuthBusy.value = false
        }
    }

    companion object {
        private const val DEBUG_ADMIN_PIN = "202600"
    }

    fun linkGmail(gmail: String) {
        if (_isAuthBusy.value) return
        val token = prefsRepo.current.authToken
        if (token.isBlank()) {
            _authError.value = "Session expired. Please verify mobile OTP again."
            return
        }
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = apiClient.linkGmail(prefsRepo.current.postgresSyncUrl, token, gmail)) {
                is ApiResponse.Success -> prefsRepo.updateFromRemoteDriver(res.data)
                is ApiResponse.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun saveDriverProfile(
        name: String,
        stateName: String,
        city: String,
        categories: Set<WorkingCategory>,
        onSuccess: () -> Unit = {}
    ) {
        if (_isAuthBusy.value) return
        val token = prefsRepo.current.authToken
        if (token.isBlank()) {
            prefsRepo.completeOnboardingProfile(name, stateName, city, categories)
            onSuccess()
            return
        }
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = apiClient.updateProfile(
                baseUrl = prefsRepo.current.postgresSyncUrl,
                token = token,
                fullName = name,
                stateName = stateName,
                cityName = city,
                categories = categories,
                language = prefsRepo.current.language
            )) {
                is ApiResponse.Success -> {
                    prefsRepo.updateFromRemoteDriver(res.data)
                    onSuccess()
                }
                is ApiResponse.Error -> {
                    _authError.value = res.message
                }
            }
            _isAuthBusy.value = false
        }
    }

    fun selectPlanTier(tier: SubscriptionTier) {
        _selectedPlanTier.value = tier
        _paymentStatusMessage.value = null
    }

    fun proceedToPaywallCheckout() {
        if (_selectedPlanTier.value == SubscriptionTier.NONE) return
        _activePaymentOrder.value = null
        _paymentStatusMessage.value = null
        _isPaywallCheckoutOpen.value = true
    }

    fun refreshRemoteDriverSession() {
        val token = prefsRepo.current.authToken
        if (token.isBlank()) return
        viewModelScope.launch {
            when (val meResult = apiClient.fetchMe(prefsRepo.current.postgresSyncUrl, token)) {
                is ApiResponse.Success -> prefsRepo.updateFromRemoteDriver(meResult.data)
                is ApiResponse.Error -> Unit
            }
        }
    }

    fun enforceSubscriptionExpiry() {
        if (prefsRepo.current.isOnline) {
            prefsRepo.setOnline(false)
            rideRepo.endShiftSession()
            RidePilotForegroundService.stop(app)
        }
        if (_subScreen.value != SubScreen.NONE) {
            _subScreen.value = SubScreen.NONE
        }
    }

    fun closePaywallCheckout() {
        _isPaywallCheckoutOpen.value = false
        _activePaymentOrder.value = null
        _paymentStatusMessage.value = null
    }

    fun createSubscriptionOrder(tier: SubscriptionTier, upiAppPackage: String) {
        if (_isPaymentBusy.value) return
        val token = prefsRepo.current.authToken
        if (token.isBlank()) {
            _paymentStatusMessage.value = "Session expired. Please log in again."
            return
        }
        viewModelScope.launch {
            _isPaymentBusy.value = true
            _paymentStatusMessage.value = null
            when (val res = paymentGateway.createOrder(
                backendUrl = prefsRepo.current.postgresSyncUrl,
                authToken = token,
                tier = tier,
                upiAppPackage = upiAppPackage
            )) {
                is ApiResponse.Success -> _activePaymentOrder.value = res.data
                is ApiResponse.Error -> _paymentStatusMessage.value = res.message
            }
            _isPaymentBusy.value = false
        }
    }

    fun verifySubscriptionOrder(
        orderId: String,
        devSimulateSuccess: Boolean,
        upiResponseRaw: String? = null,
        gatewayReferenceId: String? = null
    ) {
        if (_isPaymentBusy.value) return
        val token = prefsRepo.current.authToken
        if (token.isBlank()) {
            _paymentStatusMessage.value = "Session expired. Please log in again."
            return
        }
        viewModelScope.launch {
            _isPaymentBusy.value = true
            _paymentStatusMessage.value = null
            when (val res = apiClient.verifyPayment(
                baseUrl = prefsRepo.current.postgresSyncUrl,
                token = token,
                orderId = orderId,
                devSimulateSuccess = devSimulateSuccess,
                upiResponseRaw = upiResponseRaw,
                gatewayReferenceId = gatewayReferenceId
            )) {
                is ApiResponse.Success -> {
                    prefsRepo.updateFromRemoteDriver(res.data.driver)
                    _activePaymentOrder.value = null
                    _isPaywallCheckoutOpen.value = false
                    _subScreen.value = SubScreen.NONE
                }
                is ApiResponse.Error -> {
                    _paymentStatusMessage.value = res.message
                }
            }
            _isPaymentBusy.value = false
        }
    }

    fun resetContactChangeState() {
        _dualOtpChallenge.value = null
        _contactChangeError.value = null
        _isContactChangeBusy.value = false
    }

    fun requestPhoneChange(newPhoneNumber: String) {
        if (_isContactChangeBusy.value) return
        val token = prefsRepo.current.authToken
        viewModelScope.launch {
            _isContactChangeBusy.value = true
            _contactChangeError.value = null
            when (val res = apiClient.requestPhoneChange(prefsRepo.current.postgresSyncUrl, token, newPhoneNumber)) {
                is ApiResponse.Success -> _dualOtpChallenge.value = res.data
                is ApiResponse.Error -> _contactChangeError.value = res.message
            }
            _isContactChangeBusy.value = false
        }
    }

    fun confirmPhoneChange(
        newPhoneNumber: String,
        oldOtp: String,
        newOtp: String,
        onSuccess: () -> Unit
    ) {
        if (_isContactChangeBusy.value) return
        val token = prefsRepo.current.authToken
        viewModelScope.launch {
            _isContactChangeBusy.value = true
            _contactChangeError.value = null
            when (val res = apiClient.confirmPhoneChange(
                baseUrl = prefsRepo.current.postgresSyncUrl,
                token = token,
                newPhoneNumber = newPhoneNumber,
                oldOtp = oldOtp,
                newOtp = newOtp
            )) {
                is ApiResponse.Success -> {
                    val (driver, newToken) = res.data
                    prefsRepo.updateFromRemoteDriver(driver, updatedToken = newToken)
                    resetContactChangeState()
                    onSuccess()
                }
                is ApiResponse.Error -> {
                    _contactChangeError.value = res.message
                }
            }
            _isContactChangeBusy.value = false
        }
    }

    fun requestEmailChange(newGmail: String) {
        if (_isContactChangeBusy.value) return
        val token = prefsRepo.current.authToken
        viewModelScope.launch {
            _isContactChangeBusy.value = true
            _contactChangeError.value = null
            when (val res = apiClient.requestEmailChange(prefsRepo.current.postgresSyncUrl, token, newGmail)) {
                is ApiResponse.Success -> _dualOtpChallenge.value = res.data
                is ApiResponse.Error -> _contactChangeError.value = res.message
            }
            _isContactChangeBusy.value = false
        }
    }

    fun confirmEmailChange(
        newGmail: String,
        oldOtp: String,
        newOtp: String,
        onSuccess: () -> Unit
    ) {
        if (_isContactChangeBusy.value) return
        val token = prefsRepo.current.authToken
        viewModelScope.launch {
            _isContactChangeBusy.value = true
            _contactChangeError.value = null
            when (val res = apiClient.confirmEmailChange(
                baseUrl = prefsRepo.current.postgresSyncUrl,
                token = token,
                newGmail = newGmail,
                oldOtp = oldOtp,
                newOtp = newOtp
            )) {
                is ApiResponse.Success -> {
                    prefsRepo.updateFromRemoteDriver(res.data)
                    resetContactChangeState()
                    onSuccess()
                }
                is ApiResponse.Error -> {
                    _contactChangeError.value = res.message
                }
            }
            _isContactChangeBusy.value = false
        }
    }

    fun logout() {
        if (prefsRepo.current.isOnline) {
            rideRepo.endShiftSession()
            RidePilotForegroundService.stop(app)
        }
        prefsRepo.logout()
        _otpSent.value = false
        _devOtpHint.value = null
        _authError.value = null
        _selectedPlanTier.value = SubscriptionTier.NONE
        _activePaymentOrder.value = null
        _isPaywallCheckoutOpen.value = false
        _subScreen.value = SubScreen.NONE
        _selectedTab.value = MainTab.HOME
    }

    fun togglePlatform(platform: SupportedPlatform) {
        prefsRepo.togglePlatform(platform)
    }

    fun applyFilterProfile(preset: FilterProfilePreset) {
        prefsRepo.applyFilterProfile(preset)
    }

    fun markNotificationsRead(ids: Collection<String>) {
        prefsRepo.markNotificationsRead(ids)
    }

    fun saveAssistantConfig(
        assistantEnabled: Boolean,
        autoLogNotifications: Boolean,
        accessibilityAssist: Boolean,
        filterRule: FilterRule
    ) {
        prefsRepo.setAssistantConfig(
            assistantEnabled = assistantEnabled,
            autoLogFromNotifications = autoLogNotifications,
            accessibilityAssistEnabled = accessibilityAssist,
            filterRule = filterRule
        )
    }

    fun savePostgresSyncUrl(url: String) {
        prefsRepo.setPostgresSyncUrl(url)
        viewModelScope.launch {
            _subscriptionPlans.value = paymentGateway.fetchPlans(url)
        }
    }

    fun syncToPostgresNow() {
        if (_isSyncing.value) return
        val currentPrefs = prefsRepo.current
        viewModelScope.launch {
            _isSyncing.value = true
            _syncMessage.value = null
            val result = rideRepo.syncPendingToPostgres(
                endpointUrl = currentPrefs.postgresSyncUrl,
                driver = currentPrefs,
                bearerToken = currentPrefs.authToken
            )
            _syncMessage.value = if (result.errorMessage != null) {
                result.errorMessage
            } else {
                "Synced ${result.syncedRideIds.size} rides to PostgreSQL"
            }
            _isSyncing.value = false
        }
    }

    fun updateRideStatus(rideId: Long, status: RideStatus) {
        viewModelScope.launch {
            rideRepo.updateRideStatus(rideId, status)
        }
    }

    fun summaryForRange(range: EarningsRange): EarningsSummary {
        return rideRepo.computeSummaryForDays(range.days)
    }

    fun breakdownForRange(range: EarningsRange): List<PlatformBreakdown> {
        return rideRepo.computePlatformBreakdown(range.days)
    }

    fun chartPointsForRange(range: EarningsRange): List<DailyChartPoint> {
        return rideRepo.computeDailyChartPoints(range.days)
    }

    fun lastActivityByPlatform(): Map<SupportedPlatform, Long> {
        return rideRepo.lastActivityByPlatform()
    }

    fun pendingSyncCount(): Int {
        return rides.value.count { it.syncStatus != SyncStatus.SYNCED }
    }

    fun runFilterSimulator(
        platform: SupportedPlatform,
        sampleText: String,
        autoLogIfMatched: Boolean = false
    ) {
        val parsed = PlatformOfferParser.parse(
            platform = platform,
            title = platform.displayName,
            body = sampleText,
            source = RideSource.SIMULATOR
        )
        if (parsed == null) {
            _simulatorResult.value = null
            return
        }
        val eval = RideFilterEngine.evaluate(
            offer = parsed,
            rule = prefsRepo.current.filterRule,
            enabledPlatforms = prefsRepo.current.enabledPlatforms
        )
        _simulatorResult.value = eval
        rideRepo.publishOfferEvaluation(eval)

        if (autoLogIfMatched && eval.isMatch && parsed.fareRupees != null) {
            viewModelScope.launch {
                rideRepo.insertCapturedRide(
                    RideRecord(
                        platform = parsed.platform,
                        serviceCategory = parsed.platform.defaultCategory,
                        fareRupees = parsed.fareRupees,
                        distanceKm = parsed.tripDistanceKm ?: 0.0,
                        pickupDistanceKm = parsed.pickupDistanceKm ?: 0.0,
                        durationMinutes = parsed.durationMinutes ?: 0,
                        status = RideStatus.ACCEPTED,
                        notes = "Auto-accepted • ${eval.reasonSummary}",
                        source = RideSource.SIMULATOR,
                        verifiedCapture = false
                    )
                )
            }
            RideAlertAudioPlayer.playAcceptedAlert(
                context = app,
                language = prefsRepo.current.language,
                fareRupees = parsed.fareRupees
            )
        }
    }

    fun refreshTouchCapabilities() {
        _touchLabState.value = _touchLabState.value.copy(
            state = touchManager.currentState,
            accessibilityBound = touchManager.isAccessibilityServiceBound,
            uiAutomationAttached = touchManager.isUiAutomationAttached,
            backendStatuses = touchManager.inspectBackendStatuses(app),
            lastResult = touchManager.lastResult,
            logs = touchManager.interactionLogs
        )
    }

    fun runTouchTest(
        type: GestureType,
        backend: TouchInteractionBackend,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long
    ) {
        val request = when (type) {
            GestureType.TAP -> GestureRequest.tap(startX, startY, durationMs, false, "TouchLabTap")
            GestureType.LONG_PRESS -> GestureRequest.longPress(startX, startY, durationMs, "TouchLabLongPress")
            GestureType.SWIPE -> GestureRequest.swipe(startX, startY, endX, endY, durationMs, "TouchLabSwipe")
        }
        touchManager.execute(app, request, backend, null)
    }

    fun cancelActiveTouchTest() {
        touchManager.cancelActiveGesture("Cancelled from Touch Interaction Lab")
    }

    fun clearTouchLogs() {
        touchManager.clearLogs()
    }

    fun refreshWirelessAdbStatus() {
        _wirelessAdbState.value = _wirelessAdbState.value.copy(
            availability = wirelessAdbManager.inspectAvailability(app),
            connectionState = wirelessAdbManager.connectionState,
            pairingState = wirelessAdbManager.pairingState,
            authState = wirelessAdbManager.authState,
            statusMessage = wirelessAdbManager.statusMessage,
            remoteBanner = wirelessAdbManager.remoteBanner,
            keyFingerprint = wirelessAdbManager.getKeyFingerprint(app),
            discoveredEndpoints = wirelessAdbManager.discoveredEndpoints,
            logs = wirelessAdbManager.logs
        )
    }

    fun openDeveloperOptions() {
        wirelessAdbManager.openDeveloperOptions(app)
    }

    fun startAdbDiscovery() {
        wirelessAdbManager.startDiscovery(app)
    }

    fun stopAdbDiscovery() {
        wirelessAdbManager.stopDiscovery()
    }

    fun pairWirelessAdb(host: String, port: Int, pairingCode: String) {
        wirelessAdbManager.pair(app, host, port, pairingCode, WirelessADBManager.DEFAULT_TIMEOUT_MS, null)
    }

    fun connectWirelessAdb(host: String, port: Int) {
        wirelessAdbManager.connect(app, host, port, WirelessADBManager.DEFAULT_TIMEOUT_MS, null)
    }

    fun disconnectWirelessAdb() {
        wirelessAdbManager.disconnect("Disconnected from Testing Lab")
    }

    fun clearAdbLogs() {
        wirelessAdbManager.clearLogs()
    }

    override fun onCleared() {
        touchManager.removeStateListener(touchStateListener)
        wirelessAdbManager.removeStateListener(wirelessAdbListener)
        wirelessAdbManager.stopDiscovery()
        super.onCleared()
    }
}
