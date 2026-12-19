package com.ridepilot.app

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ridepilot.app.core.i18n.LocalAppResources
import com.ridepilot.app.core.i18n.LocaleHelper
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.core.permissions.PermissionHelper
import com.ridepilot.app.data.repository.DriverPreferencesRepository
import com.ridepilot.app.ui.screens.AssistantConfigScreen
import com.ridepilot.app.ui.screens.EarningsScreen
import com.ridepilot.app.ui.screens.HomeScreen
import com.ridepilot.app.ui.screens.NotificationsScreen
import com.ridepilot.app.ui.screens.OnboardingFlow
import com.ridepilot.app.ui.screens.PermissionsSetupScreen
import com.ridepilot.app.ui.screens.PlatformsScreen
import com.ridepilot.app.ui.screens.ProfileScreen
import com.ridepilot.app.ui.screens.RidesScreen
import com.ridepilot.app.ui.screens.SubscriptionPaywallScreen
import com.ridepilot.app.ui.screens.TouchTestScreen
import com.ridepilot.app.ui.screens.UpiCheckoutScreen
import com.ridepilot.app.ui.theme.RidePilotTheme
import com.ridepilot.app.ui.viewmodel.EarningsRange
import com.ridepilot.app.ui.viewmodel.MainTab
import com.ridepilot.app.ui.viewmodel.RidePilotViewModel
import com.ridepilot.app.ui.viewmodel.SubScreen

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val savedLanguage = DriverPreferencesRepository.readSavedLanguageSync(newBase)
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, savedLanguage))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val viewModel: RidePilotViewModel = viewModel()
            RidePilotApp(viewModel = viewModel)
        }
    }
}

@Composable
fun RidePilotApp(viewModel: RidePilotViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner

    val preferences by viewModel.preferences.collectAsState()
    val rides by viewModel.rides.collectAsState()
    val todaySummary by viewModel.todaySummary.collectAsState()
    val permissions by viewModel.permissions.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val subScreen by viewModel.subScreen.collectAsState()
    val syncMessage by viewModel.syncMessage.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val simulatorResult by viewModel.simulatorResult.collectAsState()
    val plans by viewModel.subscriptionPlans.collectAsState()
    val selectedPlanTier by viewModel.selectedPlanTier.collectAsState()
    val activePaymentOrder by viewModel.activePaymentOrder.collectAsState()
    val isPaymentBusy by viewModel.isPaymentBusy.collectAsState()
    val paymentMessage by viewModel.paymentStatusMessage.collectAsState()
    val isPaywallCheckoutOpen by viewModel.isPaywallCheckoutOpen.collectAsState()
    val isAuthBusy by viewModel.isAuthBusy.collectAsState()
    val authError by viewModel.authError.collectAsState()
    val otpSent by viewModel.otpSent.collectAsState()
    val devOtpHint by viewModel.devOtpHint.collectAsState()
    val dualOtpChallenge by viewModel.dualOtpChallenge.collectAsState()
    val isContactChangeBusy by viewModel.isContactChangeBusy.collectAsState()
    val contactChangeError by viewModel.contactChangeError.collectAsState()
    val setupRequiredPrompt by viewModel.setupRequiredPrompt.collectAsState()
    val touchLabState by viewModel.touchLabState.collectAsState()
    val wirelessAdbState by viewModel.wirelessAdbState.collectAsState()

    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            currentTimeMillis = System.currentTimeMillis()
        }
    }

    val localizedResources = remember(preferences.language, context) {
        LocaleHelper.localizedResources(context, preferences.language)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val owner = lifecycleOwner
        if (owner == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    currentTimeMillis = System.currentTimeMillis()
                    viewModel.refreshPermissions()
                    viewModel.refreshTouchCapabilities()
                    viewModel.refreshWirelessAdbStatus()
                    viewModel.refreshRemoteDriverSession()
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose {
                owner.lifecycle.removeObserver(observer)
            }
        }
    }

    val isSubscriptionActive = preferences.isSubscriptionActiveAt(currentTimeMillis)
    LaunchedEffect(preferences.isLoggedIn, isSubscriptionActive) {
        if (preferences.isLoggedIn && !isSubscriptionActive) {
            viewModel.enforceSubscriptionExpiry()
        }
    }

    BackHandler(enabled = subScreen != SubScreen.NONE) {
        viewModel.closeSubScreen()
    }

    CompositionLocalProvider(LocalAppResources provides localizedResources) {
        RidePilotTheme(themeMode = preferences.themeMode) {
            if (!preferences.isLoggedIn ||
                preferences.linkedGmail.isBlank() ||
                !preferences.hasCompletedOnboarding
            ) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    OnboardingFlow(
                        preferences = preferences,
                        isAuthBusy = isAuthBusy,
                        authError = authError,
                        otpSent = otpSent,
                        devOtpHint = devOtpHint,
                        onSelectLanguage = viewModel::setLanguage,
                        onRequestOtp = viewModel::requestLoginOtp,
                        onVerifyOtp = viewModel::verifyLoginOtp,
                        onResetOtp = viewModel::resetOtpFlow,
                        onLinkGmail = viewModel::linkGmail,
                        onCompleteProfile = { name, stateName, city, categories ->
                            viewModel.saveDriverProfile(name, stateName, city, categories)
                        },
                        onLogout = viewModel::logout,
                        onAdminLogin = { phone, passkey ->
                            viewModel.loginAsAdmin(passkey = passkey, phoneOverride = phone)
                        },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            } else if (!isSubscriptionActive) {
                BackHandler(enabled = isPaywallCheckoutOpen) {
                    viewModel.closePaywallCheckout()
                }
                val chosenPlan = plans.firstOrNull { it.tier == selectedPlanTier }
                    ?: plans.firstOrNull()
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    if (isPaywallCheckoutOpen && chosenPlan != null) {
                        UpiCheckoutScreen(
                            preferences = preferences,
                            selectedPlan = chosenPlan,
                            activeOrder = activePaymentOrder,
                            isBusy = isPaymentBusy,
                            errorMessage = paymentMessage,
                            onCreateOrder = viewModel::createSubscriptionOrder,
                            onVerifyOrder = viewModel::verifySubscriptionOrder,
                            onBack = viewModel::closePaywallCheckout,
                            modifier = Modifier.padding(innerPadding)
                        )
                    } else {
                        SubscriptionPaywallScreen(
                            preferences = preferences,
                            plans = plans,
                            selectedTier = selectedPlanTier,
                            onSelectTier = viewModel::selectPlanTier,
                            onProceedToCheckout = viewModel::proceedToPaywallCheckout,
                            onLogout = viewModel::logout,
                            isAdminBusy = isAuthBusy,
                            adminError = authError,
                            onAdminLogin = { passkey -> viewModel.loginAsAdmin(passkey = passkey) },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            } else {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (subScreen == SubScreen.NONE) {
                            RidePilotBottomBar(
                                selectedTab = selectedTab,
                                onSelectTab = viewModel::selectTab
                            )
                        }
                    }
                ) { innerPadding ->
                    val contentModifier = Modifier.padding(innerPadding)

                    when (subScreen) {
                        SubScreen.ASSISTANT_CONFIG -> {
                            AssistantConfigScreen(
                                preferences = preferences,
                                simulatorResult = simulatorResult,
                                onApplyFilterProfile = viewModel::applyFilterProfile,
                                onSaveConfig = { enabled, autoNotifs, accAssist, rule ->
                                    viewModel.saveAssistantConfig(enabled, autoNotifs, accAssist, rule)
                                    viewModel.closeSubScreen()
                                },
                                onRunSimulator = viewModel::runFilterSimulator,
                                onBack = viewModel::closeSubScreen,
                                modifier = contentModifier
                            )
                        }

                        SubScreen.PERMISSIONS_SETUP -> {
                            PermissionsSetupScreen(
                                permissions = permissions,
                                showSetupRequiredBanner = setupRequiredPrompt,
                                onRequestPostNotifications = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        if (PermissionHelper.isPostNotificationsGranted(context)) {
                                            PermissionHelper.openAppNotificationSettings(context)
                                        } else {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    } else {
                                        PermissionHelper.openAppNotificationSettings(context)
                                    }
                                },
                                onBack = viewModel::closeSubScreen,
                                modifier = contentModifier
                            )
                        }

                        SubScreen.NOTIFICATIONS -> {
                            NotificationsScreen(
                                isAppActivated = permissions.allRecommendedReady,
                                readNotificationIds = preferences.readNotificationIds,
                                onMarkAllRead = viewModel::markNotificationsRead,
                                onOpenPermissionsSetup = {
                                    viewModel.openSubScreen(SubScreen.PERMISSIONS_SETUP)
                                },
                                onBack = viewModel::closeSubScreen,
                                modifier = contentModifier
                            )
                        }

                        SubScreen.TOUCH_TEST -> {
                            TouchTestScreen(
                                touchState = touchLabState,
                                adbState = wirelessAdbState,
                                onRefreshCapabilities = {
                                    viewModel.refreshTouchCapabilities()
                                    viewModel.refreshWirelessAdbStatus()
                                },
                                onOpenDeveloperOptions = viewModel::openDeveloperOptions,
                                onStartAdbDiscovery = viewModel::startAdbDiscovery,
                                onStopAdbDiscovery = viewModel::stopAdbDiscovery,
                                onPairWirelessAdb = viewModel::pairWirelessAdb,
                                onConnectWirelessAdb = viewModel::connectWirelessAdb,
                                onDisconnectWirelessAdb = viewModel::disconnectWirelessAdb,
                                onClearAdbLogs = viewModel::clearAdbLogs,
                                onRunGesture = viewModel::runTouchTest,
                                onCancelActive = viewModel::cancelActiveTouchTest,
                                onClearLogs = viewModel::clearTouchLogs,
                                onBack = viewModel::closeSubScreen,
                                modifier = contentModifier
                            )
                        }

                        SubScreen.NONE -> {
                            when (selectedTab) {
                                MainTab.HOME -> {
                                    val weekly = remember(rides) {
                                        viewModel.summaryForRange(EarningsRange.WEEK).grossEarnings
                                    }
                                    val monthly = remember(rides) {
                                        viewModel.summaryForRange(EarningsRange.MONTH).grossEarnings
                                    }
                                    HomeScreen(
                                        preferences = preferences,
                                        summary = todaySummary,
                                        weeklyEarnings = weekly,
                                        monthlyEarnings = monthly,
                                        automationState = viewModel.automationStatus(),
                                        permissions = permissions,
                                        onToggleOnline = {
                                            if (!preferences.isOnline && !permissions.allRecommendedReady) {
                                                viewModel.openSubScreen(
                                                    SubScreen.PERMISSIONS_SETUP,
                                                    requireSetupMessage = true
                                                )
                                            } else {
                                                if (!preferences.isOnline &&
                                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                    !PermissionHelper.isPostNotificationsGranted(context)
                                                ) {
                                                    notificationPermissionLauncher.launch(
                                                        Manifest.permission.POST_NOTIFICATIONS
                                                    )
                                                }
                                                viewModel.toggleOnline()
                                            }
                                        },
                                        onTogglePlatform = viewModel::togglePlatform,
                                        onSelectLanguage = viewModel::setLanguage,
                                        onSelectTheme = viewModel::setThemeMode,
                                        onApplyFilterProfile = viewModel::applyFilterProfile,
                                        onOpenAssistantConfig = {
                                            viewModel.openSubScreen(SubScreen.ASSISTANT_CONFIG)
                                        },
                                        onOpenPermissionsSetup = {
                                            viewModel.openSubScreen(SubScreen.PERMISSIONS_SETUP)
                                        },
                                        onOpenNotifications = {
                                            viewModel.openSubScreen(SubScreen.NOTIFICATIONS)
                                        },
                                        onOpenProfileTab = { viewModel.selectTab(MainTab.PROFILE) },
                                        modifier = contentModifier
                                    )
                                }

                                MainTab.PLATFORMS -> {
                                    val lastActivityMap = remember(rides) {
                                        viewModel.lastActivityByPlatform()
                                    }
                                    PlatformsScreen(
                                        preferences = preferences,
                                        permissions = permissions,
                                        lastActivityMap = lastActivityMap,
                                        onTogglePlatform = viewModel::togglePlatform,
                                        onOpenFilterConfig = {
                                            viewModel.openSubScreen(SubScreen.ASSISTANT_CONFIG)
                                        },
                                        modifier = contentModifier
                                    )
                                }

                                MainTab.HISTORY -> {
                                    RidesScreen(
                                        rides = rides,
                                        onUpdateStatus = viewModel::updateRideStatus,
                                        modifier = contentModifier
                                    )
                                }

                                MainTab.EARNINGS -> {
                                    EarningsScreen(
                                        rides = rides,
                                        summaryProvider = viewModel::summaryForRange,
                                        breakdownProvider = viewModel::breakdownForRange,
                                        chartProvider = viewModel::chartPointsForRange,
                                        modifier = contentModifier
                                    )
                                }

                                MainTab.PROFILE -> {
                                    ProfileScreen(
                                        preferences = preferences,
                                        currentTimeMillis = currentTimeMillis,
                                        totalCapturedRides = rides.size,
                                        pendingSyncCount = viewModel.pendingSyncCount(),
                                        isSyncing = isSyncing,
                                        syncMessage = syncMessage,
                                        dualOtpChallenge = dualOtpChallenge,
                                        isContactChangeBusy = isContactChangeBusy,
                                        contactChangeError = contactChangeError,
                                        onSelectLanguage = viewModel::setLanguage,
                                        onSelectTheme = viewModel::setThemeMode,
                                        onSaveProfile = { name, stateName, city, categories ->
                                            viewModel.saveDriverProfile(name, stateName, city, categories)
                                        },
                                        onRequestPhoneChange = viewModel::requestPhoneChange,
                                        onConfirmPhoneChange = viewModel::confirmPhoneChange,
                                        onRequestEmailChange = viewModel::requestEmailChange,
                                        onConfirmEmailChange = viewModel::confirmEmailChange,
                                        onResetContactChange = viewModel::resetContactChangeState,
                                        onLogout = viewModel::logout,
                                        onSavePostgresUrl = viewModel::savePostgresSyncUrl,
                                        onSyncNow = viewModel::syncToPostgresNow,
                                        onOpenAssistantConfig = {
                                            viewModel.openSubScreen(SubScreen.ASSISTANT_CONFIG)
                                        },
                                        onOpenPermissions = {
                                            viewModel.openSubScreen(SubScreen.PERMISSIONS_SETUP)
                                        },
                                        onOpenTouchLab = {
                                            viewModel.openSubScreen(SubScreen.TOUCH_TEST)
                                        },
                                        modifier = contentModifier
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RidePilotBottomBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        NavigationBarItem(
            selected = selectedTab == MainTab.HOME,
            onClick = { onSelectTab(MainTab.HOME) },
            icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
            label = { Text(appString(R.string.nav_home), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        )
        NavigationBarItem(
            selected = selectedTab == MainTab.PLATFORMS,
            onClick = { onSelectTab(MainTab.PLATFORMS) },
            icon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
            label = { Text(appString(R.string.nav_platforms), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        )
        NavigationBarItem(
            selected = selectedTab == MainTab.HISTORY,
            onClick = { onSelectTab(MainTab.HISTORY) },
            icon = { Icon(Icons.Rounded.History, contentDescription = null) },
            label = { Text(appString(R.string.nav_history), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        )
        NavigationBarItem(
            selected = selectedTab == MainTab.EARNINGS,
            onClick = { onSelectTab(MainTab.EARNINGS) },
            icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null) },
            label = { Text(appString(R.string.nav_earnings), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        )
        NavigationBarItem(
            selected = selectedTab == MainTab.PROFILE,
            onClick = { onSelectTab(MainTab.PROFILE) },
            icon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            label = { Text(appString(R.string.nav_profile), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        )
    }
}
