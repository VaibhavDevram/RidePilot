package com.ridepilot.simulator

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SimulatorActivity : ComponentActivity() {

    private lateinit var overlayManager: SystemOverlayManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overlayManager = SystemOverlayManager(this)

        setContent {
            MaterialTheme {
                SimulatorScreen(
                    canDrawOverlays = { Settings.canDrawOverlays(this) },
                    openOverlaySettings = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    },
                    launchSystemOverlay = { config, launchedAt, onHint, onAccept, onDecline, onExpire ->
                        overlayManager.showOfferOverlay(
                            config = config,
                            launchedAtMs = launchedAt,
                            onAttemptHint = onHint,
                            onAccepted = onAccept,
                            onDeclined = onDecline,
                            onExpired = onExpire
                        )
                    },
                    dismissSystemOverlay = { overlayManager.dismiss() }
                )
            }
        }
    }

    override fun onDestroy() {
        overlayManager.dismiss()
        super.onDestroy()
    }
}

private enum class SimulatorTab(val title: String) {
    ALL_SUITE("Auto Test All Conditions"),
    CUSTOM_SINGLE("Single Custom Pop-Up")
}

private data class CaseSignal(
    val accepted: Boolean,
    val detail: String
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SimulatorScreen(
    canDrawOverlays: () -> Boolean,
    openOverlaySettings: () -> Unit,
    launchSystemOverlay: (
        config: SimScenarioConfig,
        launchedAtMs: Long,
        onHint: (String) -> Unit,
        onAccept: (String) -> Unit,
        onDecline: () -> Unit,
        onExpire: () -> Unit
    ) -> Unit,
    dismissSystemOverlay: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(SimulatorTab.ALL_SUITE) }
    var selectedPlatform by remember { mutableStateOf(SimPlatform.OLA) }
    var overlayPermissionGranted by remember { mutableStateOf(canDrawOverlays()) }

    // Filter test thresholds used by the All-Conditions Suite
    var goodFareText by remember { mutableStateOf("180") }
    var goodPickupText by remember { mutableStateOf("1.0") }
    var goodTripText by remember { mutableStateOf("4.5") }
    var lowFareTrapText by remember { mutableStateOf("25") }
    var farPickupTrapText by remember { mutableStateOf("12.5") }

    fun rebuildSuite(): List<SuiteTestCase> {
        return buildAllConditionsSuite(
            platform = selectedPlatform,
            baseGoodFare = goodFareText.toIntOrNull()?.coerceAtLeast(30) ?: 180,
            basePickupKm = goodPickupText.toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0,
            baseTripKm = goodTripText.toDoubleOrNull()?.coerceAtLeast(0.5) ?: 4.5,
            lowFareTrap = lowFareTrapText.toIntOrNull()?.coerceAtLeast(5) ?: 25,
            farPickupTrapKm = farPickupTrapText.toDoubleOrNull()?.coerceAtLeast(2.0) ?: 12.5,
            overlayAllowed = canDrawOverlays()
        )
    }

    var suiteCases by remember { mutableStateOf(rebuildSuite()) }
    var isSuiteRunning by remember { mutableStateOf(false) }
    var suiteJob by remember { mutableStateOf<Job?>(null) }
    var currentSuiteWaiter by remember { mutableStateOf<CompletableDeferred<CaseSignal>?>(null) }

    // Active popup state (shared between Suite Runner and Custom Single Mode)
    var activeConfig by remember { mutableStateOf(SimScenarioConfig(platform = SimPlatform.OLA)) }
    var showComposePopup by remember { mutableStateOf(false) }
    var showAcceptedBanner by remember { mutableStateOf(false) }
    var showTripCompletedBanner by remember { mutableStateOf(false) }
    var launchedAtMs by remember { mutableLongStateOf(0L) }
    var remainingSeconds by remember { mutableIntStateOf(8) }
    var attemptHint by remember { mutableStateOf("Waiting for RidePilot Accessibility…") }

    // Custom Single Mode state
    var singleConfig by remember { mutableStateOf(SimScenarioConfig(platform = SimPlatform.OLA)) }
    var singleOutcome by remember {
        mutableStateOf(
            SimOutcome(
                accepted = null,
                title = "Ready to test single condition",
                detail = "Pick a gesture, window mode, and fare values."
            )
        )
    }
    var pendingLaunchCountdown by remember { mutableIntStateOf(0) }

    fun closeAllPopups() {
        showComposePopup = false
        showAcceptedBanner = false
        showTripCompletedBanner = false
        dismissSystemOverlay()
    }

    fun stopSuite() {
        suiteJob?.cancel()
        suiteJob = null
        currentSuiteWaiter?.cancel()
        currentSuiteWaiter = null
        isSuiteRunning = false
        closeAllPopups()
    }

    fun launchPopupFor(
        cfg: SimScenarioConfig,
        onAcceptedCallback: (String) -> Unit,
        onDeclinedCallback: () -> Unit,
        onExpiredCallback: () -> Unit
    ) {
        overlayPermissionGranted = canDrawOverlays()
        activeConfig = cfg
        launchedAtMs = SystemClock.elapsedRealtime()
        remainingSeconds = cfg.countdownSec()
        attemptHint = "Waiting for RidePilot Accessibility…"
        showAcceptedBanner = false
        showTripCompletedBanner = false

        if (cfg.windowMode == PopupWindowMode.SYSTEM_OVERLAY && overlayPermissionGranted) {
            showComposePopup = false
            launchSystemOverlay(
                cfg,
                launchedAtMs,
                { hint -> attemptHint = hint },
                onAcceptedCallback,
                onDeclinedCallback,
                onExpiredCallback
            )
        } else {
            dismissSystemOverlay()
            showComposePopup = true
        }
    }

    fun startAllConditionsSuite() {
        stopSuite()
        overlayPermissionGranted = canDrawOverlays()
        val freshCases = rebuildSuite()
        suiteCases = freshCases
        isSuiteRunning = true

        suiteJob = scope.launch {
            try {
                for (index in freshCases.indices) {
                    val tc = freshCases[index]
                    suiteCases = suiteCases.mapIndexed { i, item ->
                        if (i == index) {
                            item.copy(status = SuiteCaseStatus.RUNNING, resultDetail = "Running pop-up…")
                        } else {
                            item
                        }
                    }

                    val waiter = CompletableDeferred<CaseSignal>()
                    currentSuiteWaiter = waiter

                    launchPopupFor(
                        cfg = tc.config,
                        onAcceptedCallback = { method ->
                            if (!waiter.isCompleted) {
                                waiter.complete(CaseSignal(accepted = true, detail = method))
                            }
                        },
                        onDeclinedCallback = {
                            if (!waiter.isCompleted) {
                                waiter.complete(CaseSignal(accepted = false, detail = "Dismissed manually"))
                            }
                        },
                        onExpiredCallback = {
                            if (!waiter.isCompleted) {
                                waiter.complete(
                                    CaseSignal(
                                        accepted = false,
                                        detail = "No match within ${tc.config.countdownSec()}s"
                                    )
                                )
                            }
                        }
                    )

                    val signal = waiter.await()
                    currentSuiteWaiter = null

                    if (signal.accepted) {
                        // Show brief post-accept screen so RidePilot verification confirms ACCEPTED cleanly
                        showComposePopup = false
                        showAcceptedBanner = activeConfig.windowMode != PopupWindowMode.SYSTEM_OVERLAY
                        delay(1300L)
                        showAcceptedBanner = false
                        dismissSystemOverlay()
                    } else {
                        closeAllPopups()
                    }

                    val passed = (signal.accepted == tc.expectMatch)
                    val summaryDetail = when {
                        tc.expectMatch && signal.accepted -> "PASS • ${signal.detail}"
                        tc.expectMatch && !signal.accepted -> "FAIL • Missed (${signal.detail})"
                        !tc.expectMatch && !signal.accepted -> "PASS • Filter blocked (${signal.detail})"
                        else -> "FAIL • Accepted when filter should block (${signal.detail})"
                    }

                    suiteCases = suiteCases.mapIndexed { i, item ->
                        if (i == index) {
                            item.copy(
                                status = if (passed) SuiteCaseStatus.PASSED else SuiteCaseStatus.FAILED,
                                resultDetail = summaryDetail
                            )
                        } else {
                            item
                        }
                    }

                    // Respect RideAccessibilityService cooldown (> 1.5s) before launching next pop-up
                    if (index < freshCases.lastIndex) {
                        delay(1750L)
                    }
                }
            } finally {
                isSuiteRunning = false
                currentSuiteWaiter = null
                closeAllPopups()
            }
        }
    }

    // Countdown tick for active Compose popup (both Suite Mode and Custom Single Mode)
    LaunchedEffect(showComposePopup, remainingSeconds, activeConfig.includeLiveTimer) {
        if (showComposePopup && activeConfig.includeLiveTimer) {
            if (remainingSeconds <= 0) {
                showComposePopup = false
                val waiter = currentSuiteWaiter
                if (waiter != null && !waiter.isCompleted) {
                    waiter.complete(
                        CaseSignal(
                            accepted = false,
                            detail = "No match within ${activeConfig.countdownSec()}s"
                        )
                    )
                } else {
                    singleOutcome = SimOutcome(
                        accepted = false,
                        title = "Expired (Not Triggered)",
                        detail = "RidePilot skipped by filter or did not act within ${activeConfig.countdownSec()}s."
                    )
                }
            } else {
                delay(1000L)
            }
            if (showComposePopup && remainingSeconds > 0) {
                remainingSeconds -= 1
            }
        }
    }

    // Optional 3s delay launcher for Single Custom Mode
    LaunchedEffect(pendingLaunchCountdown) {
        if (pendingLaunchCountdown > 0) {
            delay(1000L)
            val next = pendingLaunchCountdown - 1
            pendingLaunchCountdown = next
            if (next == 0) {
                val cfg = singleConfig.copy(platform = selectedPlatform)
                launchPopupFor(
                    cfg = cfg,
                    onAcceptedCallback = { method ->
                        showComposePopup = false
                        showAcceptedBanner = true
                        singleOutcome = SimOutcome(
                            accepted = true,
                            title = "CONFIRMED (${cfg.platform.displayName} ₹${cfg.fareRupees()})",
                            detail = method
                        )
                    },
                    onDeclinedCallback = {
                        closeAllPopups()
                        singleOutcome = SimOutcome(
                            accepted = false,
                            title = "Declined / Dismissed",
                            detail = "${cfg.platform.displayName} ₹${cfg.fareRupees()} offer dismissed."
                        )
                    },
                    onExpiredCallback = {
                        closeAllPopups()
                        singleOutcome = SimOutcome(
                            accepted = false,
                            title = "Expired (Not Triggered)",
                            detail = "Skipped by filter or did not act in ${cfg.countdownSec()}s."
                        )
                    }
                )
            }
        }
    }

    Scaffold(
        containerColor = Color(0xFFF8FAFC),
        bottomBar = {
            Surface(color = Color.White, shadowElevation = 10.dp) {
                if (selectedTab == SimulatorTab.ALL_SUITE) {
                    Button(
                        onClick = {
                            if (isSuiteRunning) stopSuite() else startAllConditionsSuite()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSuiteRunning) Color(0xFFDC2626) else Color(0xFF0F172A)
                        )
                    ) {
                        Text(
                            text = if (isSuiteRunning) {
                                "Stop ${selectedPlatform.displayName} Test Suite"
                            } else {
                                "Run All 10 Conditions for ${selectedPlatform.displayName}"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            overlayPermissionGranted = canDrawOverlays()
                            if (singleConfig.delayThreeSeconds) {
                                pendingLaunchCountdown = 3
                            } else {
                                val cfg = singleConfig.copy(platform = selectedPlatform)
                                launchPopupFor(
                                    cfg = cfg,
                                    onAcceptedCallback = { method ->
                                        showComposePopup = false
                                        showAcceptedBanner = true
                                        singleOutcome = SimOutcome(
                                            accepted = true,
                                            title = "CONFIRMED (${cfg.platform.displayName} ₹${cfg.fareRupees()})",
                                            detail = method
                                        )
                                    },
                                    onDeclinedCallback = {
                                        closeAllPopups()
                                        singleOutcome = SimOutcome(
                                            accepted = false,
                                            title = "Declined / Dismissed",
                                            detail = "${cfg.platform.displayName} offer dismissed."
                                        )
                                    },
                                    onExpiredCallback = {
                                        closeAllPopups()
                                        singleOutcome = SimOutcome(
                                            accepted = false,
                                            title = "Expired",
                                            detail = "Skipped by filter or timed out."
                                        )
                                    }
                                )
                            }
                        },
                        enabled = pendingLaunchCountdown == 0 && !isSuiteRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(54.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A))
                    ) {
                        Text(
                            text = if (pendingLaunchCountdown > 0) {
                                "Launching in ${pendingLaunchCountdown}s…"
                            } else {
                                "Trigger ${selectedPlatform.displayName} Single Pop-Up"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Ride Simulator",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "Pick 1 platform → test all gestures, windows & filters",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                }
                OutlinedButton(
                    onClick = {
                        overlayPermissionGranted = canDrawOverlays()
                        if (!overlayPermissionGranted) openOverlaySettings()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (overlayPermissionGranted) "Overlay ON" else "Allow Overlay",
                        fontSize = 12.sp,
                        color = if (overlayPermissionGranted) Color(0xFF15803D) else Color(0xFFB45309)
                    )
                }
            }

            // Tab selector: Auto All-Conditions Suite vs Custom Single
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SimulatorTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = {
                            if (!isSuiteRunning) selectedTab = tab
                        },
                        label = { Text(tab.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Pick ONE platform at a time
            SectionTitle("Pick Platform (1 at a time)")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SimPlatform.entries.forEach { platform ->
                    val selected = selectedPlatform == platform
                    FilterChip(
                        selected = selected,
                        enabled = !isSuiteRunning,
                        onClick = {
                            selectedPlatform = platform
                            suiteCases = rebuildSuite()
                        },
                        label = {
                            Text(
                                text = platform.displayName,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = platform.accentColor,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            if (selectedTab == SimulatorTab.ALL_SUITE) {
                // Suite filter parameters
                SectionTitle("Suite Test Values (Matches vs Filter Traps)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NumberField(
                        label = "Match Fare ₹",
                        value = goodFareText,
                        onValueChange = {
                            goodFareText = it
                            if (!isSuiteRunning) suiteCases = rebuildSuite()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "Pickup km",
                        value = goodPickupText,
                        onValueChange = {
                            goodPickupText = it
                            if (!isSuiteRunning) suiteCases = rebuildSuite()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "Trip km",
                        value = goodTripText,
                        onValueChange = {
                            goodTripText = it
                            if (!isSuiteRunning) suiteCases = rebuildSuite()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NumberField(
                        label = "Low Fare Trap ₹",
                        value = lowFareTrapText,
                        onValueChange = {
                            lowFareTrapText = it
                            if (!isSuiteRunning) suiteCases = rebuildSuite()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "Far Pickup Trap km",
                        value = farPickupTrapText,
                        onValueChange = {
                            farPickupTrapText = it
                            if (!isSuiteRunning) suiteCases = rebuildSuite()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Suite Summary Progress
                val passedCount = suiteCases.count { it.status == SuiteCaseStatus.PASSED }
                val failedCount = suiteCases.count { it.status == SuiteCaseStatus.FAILED }
                val completedCount = passedCount + failedCount
                val summaryBg = when {
                    failedCount > 0 -> Color(0xFFFEE2E2)
                    completedCount == suiteCases.size -> Color(0xFFDCFCE7)
                    else -> Color(0xFFE2E8F0)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = summaryBg),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${selectedPlatform.displayName} All-Conditions Scorecard",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "$passedCount/${suiteCases.size} Passed" +
                                    if (failedCount > 0) " ($failedCount Failed)" else "",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (failedCount > 0) Color(0xFFB91C1C) else Color(0xFF15803D)
                            )
                        }
                        if (isSuiteRunning) {
                            LinearProgressIndicator(
                                progress = { completedCount.toFloat() / suiteCases.size.coerceAtLeast(1) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // 10 Test Rows
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    suiteCases.forEach { tc ->
                        val (bg, border, badgeText, badgeColor) = when (tc.status) {
                            SuiteCaseStatus.PENDING -> Quad(
                                Color.White, Color(0xFFE2E8F0), "WAIT", Color(0xFF64748B)
                            )
                            SuiteCaseStatus.RUNNING -> Quad(
                                Color(0xFFFEF9C3), Color(0xFFEAB308), "LIVE", Color(0xFFB45309)
                            )
                            SuiteCaseStatus.PASSED -> Quad(
                                Color(0xFFECFDF5), Color(0xFF16A34A), "PASS", Color(0xFF15803D)
                            )
                            SuiteCaseStatus.FAILED -> Quad(
                                Color(0xFFFEF2F2), Color(0xFFDC2626), "FAIL", Color(0xFFB91C1C)
                            )
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = bg),
                            border = BorderStroke(1.dp, border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tc.label,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = tc.resultDetail,
                                        fontSize = 11.sp,
                                        color = Color(0xFF475569)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = badgeColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        color = badgeColor,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Single Custom Mode UI
                val outcomeColor = when (singleOutcome.accepted) {
                    true -> Color(0xFFDCFCE7)
                    false -> Color(0xFFFEE2E2)
                    null -> Color(0xFFE2E8F0)
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = outcomeColor),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(singleOutcome.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                        Text(singleOutcome.detail, fontSize = 12.sp, color = Color(0xFF334155))
                    }
                }

                SectionTitle("Gesture & Control Type")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GestureStyle.entries.forEach { style ->
                        val selected = singleConfig.gestureStyle == style
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { singleConfig = singleConfig.copy(gestureStyle = style) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) Color(0xFFECFDF5) else Color.White
                            ),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) Color(0xFF16A34A) else Color(0xFFE2E8F0)
                            )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(style.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF0F172A))
                                Text(style.subtitle, fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                        }
                    }
                }

                SectionTitle("Window Mode")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PopupWindowMode.entries.forEach { mode ->
                        FilterChip(
                            selected = singleConfig.windowMode == mode,
                            onClick = {
                                if (mode == PopupWindowMode.SYSTEM_OVERLAY && !canDrawOverlays()) {
                                    openOverlaySettings()
                                }
                                singleConfig = singleConfig.copy(windowMode = mode)
                            },
                            label = { Text(mode.title, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                SectionTitle("Fare & Filter Values")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NumberField(
                        label = "Fare (₹)",
                        value = singleConfig.fareText,
                        onValueChange = { singleConfig = singleConfig.copy(fareText = it) },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "Pickup (km)",
                        value = singleConfig.pickupKmText,
                        onValueChange = { singleConfig = singleConfig.copy(pickupKmText = it) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NumberField(
                        label = "Trip (km)",
                        value = singleConfig.tripKmText,
                        onValueChange = { singleConfig = singleConfig.copy(tripKmText = it) },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "Time (min)",
                        value = singleConfig.durationMinText,
                        onValueChange = { singleConfig = singleConfig.copy(durationMinText = it) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        ToggleRow(
                            title = "Include Promo & KYC Text",
                            subtitle = "Tests promo-filter bypass",
                            checked = singleConfig.includePromoClutter,
                            onCheckedChange = { singleConfig = singleConfig.copy(includePromoClutter = it) }
                        )
                        ToggleRow(
                            title = "Live 1s Countdown Timer",
                            subtitle = "Tests retry stability while timer updates",
                            checked = singleConfig.includeLiveTimer,
                            onCheckedChange = { singleConfig = singleConfig.copy(includeLiveTimer = it) }
                        )
                        ToggleRow(
                            title = "Marathi / Hindi Digits",
                            subtitle = "Renders ₹१४५ & Devanagari label",
                            checked = singleConfig.useDevanagariDigits,
                            onCheckedChange = { singleConfig = singleConfig.copy(useDevanagariDigits = it) }
                        )
                        ToggleRow(
                            title = "3s Delay Before Pop-Up",
                            subtitle = "Switch screen before pop-up fires",
                            checked = singleConfig.delayThreeSeconds,
                            onCheckedChange = { singleConfig = singleConfig.copy(delayThreeSeconds = it) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    // Active Compose Pop-Up (Dialog Window or In-App Bottom Sheet)
    if (showComposePopup) {
        val handleAccept: (String) -> Unit = { method ->
            val waiter = currentSuiteWaiter
            if (waiter != null && !waiter.isCompleted) {
                waiter.complete(CaseSignal(accepted = true, detail = method))
            } else {
                showComposePopup = false
                showAcceptedBanner = true
                singleOutcome = SimOutcome(
                    accepted = true,
                    title = "CONFIRMED (${activeConfig.platform.displayName} ₹${activeConfig.fareRupees()})",
                    detail = method
                )
            }
        }
        val handleDecline: () -> Unit = {
            val waiter = currentSuiteWaiter
            if (waiter != null && !waiter.isCompleted) {
                waiter.complete(CaseSignal(accepted = false, detail = "Declined/Dismissed"))
            } else {
                showComposePopup = false
                singleOutcome = SimOutcome(false, "Dismissed", "Closed manually.")
            }
        }

        if (activeConfig.windowMode == PopupWindowMode.DIALOG_WINDOW) {
            Dialog(
                onDismissRequest = handleDecline,
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    OfferCardContent(
                        config = activeConfig,
                        remainingSeconds = remainingSeconds,
                        attemptHint = attemptHint,
                        launchedAtMs = launchedAtMs,
                        onAttemptHint = { attemptHint = it },
                        onAccepted = handleAccept,
                        onDeclined = handleDecline
                    )
                }
            }
        } else {
            // Pure Compose docked bottom-sheet overlay (avoids Material3 ModalBottomSheet teardown NPE)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = handleDecline
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(horizontal = 14.dp, vertical = 20.dp)
                ) {
                    OfferCardContent(
                        config = activeConfig,
                        remainingSeconds = remainingSeconds,
                        attemptHint = attemptHint,
                        launchedAtMs = launchedAtMs,
                        onAttemptHint = { attemptHint = it },
                        onAccepted = handleAccept,
                        onDeclined = handleDecline
                    )
                }
            }
        }
    }

    // Post-accept navigation screen (for RidePilot verification check)
    if (showAcceptedBanner) {
        Dialog(onDismissRequest = { if (!isSuiteRunning) showAcceptedBanner = false }) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Color(0xFF16A34A))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${activeConfig.platform.displayName} • [SIM:${activeConfig.platform.name}]",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    Text(
                        text = "Head to Pickup • Enter OTP",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF15803D)
                    )
                    if (!isSuiteRunning) {
                        Text(
                            text = singleOutcome.detail,
                            fontSize = 13.sp,
                            color = Color(0xFF334155)
                        )
                        if (showTripCompletedBanner) {
                            Text(
                                text = "Trip Completed • Collect Cash ₹${activeConfig.fareRupees()}",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF047857)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { showTripCompletedBanner = true }) {
                                Text("Mark Completed")
                            }
                            Button(onClick = { showAcceptedBanner = false }) {
                                Text("Done")
                            }
                        }
                    } else {
                        Text(
                            text = "Verifying with RidePilot… advancing suite next",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF334155)
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            if (raw.all { it.isDigit() || it == '.' }) {
                onValueChange(raw)
            }
        },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF0F172A))
            Text(subtitle, fontSize = 11.sp, color = Color(0xFF64748B))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
