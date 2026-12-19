package com.ridepilot.app.ui.screens

import android.graphics.RectF
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.core.permissions.PermissionHelper
import com.ridepilot.app.service.adb.AdbAuthState
import com.ridepilot.app.service.adb.AdbConnectionState
import com.ridepilot.app.service.adb.AdbEndpointInfo
import com.ridepilot.app.service.adb.AdbPairingState
import com.ridepilot.app.service.touch.GestureRequest
import com.ridepilot.app.service.touch.GestureType
import com.ridepilot.app.service.touch.TouchExecutionState
import com.ridepilot.app.service.touch.TouchInteractionBackend
import com.ridepilot.app.ui.components.FormatUtils
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.theme.LocalRidePilotColors
import com.ridepilot.app.ui.viewmodel.TouchLabUiState
import com.ridepilot.app.ui.viewmodel.WirelessAdbUiState
import kotlin.math.roundToInt

/**
 * RidePilot-owned Touch Interaction Test Interface.
 * Displays real runtime privileges for Accessibility dispatchGesture(), UiAutomation, and InputManager,
 * and allows testing configurable Tap, Long Press, and Swipe gestures on a self-contained target pad.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TouchTestScreen(
    touchState: TouchLabUiState,
    adbState: WirelessAdbUiState = WirelessAdbUiState(),
    onRefreshCapabilities: () -> Unit,
    onOpenDeveloperOptions: () -> Unit = {},
    onStartAdbDiscovery: () -> Unit = {},
    onStopAdbDiscovery: () -> Unit = {},
    onPairWirelessAdb: (host: String, port: Int, code: String) -> Unit = { _, _, _ -> },
    onConnectWirelessAdb: (host: String, port: Int) -> Unit = { _, _ -> },
    onDisconnectWirelessAdb: () -> Unit = {},
    onClearAdbLogs: () -> Unit = {},
    onRunGesture: (
        type: GestureType,
        backend: TouchInteractionBackend,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long
    ) -> Unit,
    onCancelActive: () -> Unit,
    onClearLogs: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val ext = LocalRidePilotColors.current

    var adbHostText by remember { mutableStateOf("") }
    var adbPortText by remember { mutableStateOf("") }
    var adbPairCodeText by remember { mutableStateOf("") }

    var selectedBackend by remember { mutableStateOf(TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE) }
    var selectedGesture by remember { mutableStateOf(GestureType.TAP) }

    var startXText by remember { mutableStateOf("500") }
    var startYText by remember { mutableStateOf("1000") }
    var endXText by remember { mutableStateOf("900") }
    var endYText by remember { mutableStateOf("1000") }
    var durationText by remember { mutableStateOf(GestureRequest.DEFAULT_TAP_DURATION_MS.toString()) }

    var padScreenBounds by remember { mutableStateOf<RectF?>(null) }
    var padEventSummary by remember { mutableStateOf("Waiting for touch input inside RidePilot Target Pad...") }
    var padHitCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        onRefreshCapabilities()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = appString(R.string.back)
                    )
                }
                SectionHeading(text = "Touch Interaction Lab")
            }
            IconButton(onClick = onRefreshCapabilities) {
                Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "Refresh status")
            }
        }

        // Execution State & Service Connection Banner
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
                        text = "Execution State",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val stateColor = when (touchState.state) {
                        TouchExecutionState.COMPLETED -> ext.onlineGreen
                        TouchExecutionState.DISPATCHING -> Color(0xFF2563EB)
                        TouchExecutionState.CANCELLED,
                        TouchExecutionState.FAILED,
                        TouchExecutionState.DISCONNECTED -> ext.dangerRed
                        TouchExecutionState.IDLE -> ext.mutedText
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = stateColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = touchState.state.name,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = stateColor
                        )
                    }
                }

                Text(
                    text = if (touchState.accessibilityBound) {
                        "RideAccessibilityService is BOUND and ready to dispatch gestures."
                    } else {
                        "RideAccessibilityService is NOT bound. Enable Accessibility Service to test live gestures."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (touchState.accessibilityBound) ext.onlineGreen else ext.warningAmber
                )

                if (!touchState.accessibilityBound) {
                    OutlinedButton(
                        onClick = { PermissionHelper.openAccessibilitySettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Accessibility Settings")
                    }
                }
            }
        }

        // Development-Only Wireless ADB Communication Module Card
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
                        text = "Wireless ADB Lab (Dev Only)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val connColor = when (adbState.connectionState) {
                        AdbConnectionState.CONNECTED -> ext.onlineGreen
                        AdbConnectionState.CONNECTING,
                        AdbConnectionState.PAIRING,
                        AdbConnectionState.DISCOVERING -> Color(0xFF2563EB)
                        AdbConnectionState.AUTH_FAILED,
                        AdbConnectionState.ERROR -> ext.dangerRed
                        AdbConnectionState.DISCONNECTED,
                        AdbConnectionState.UNAVAILABLE -> ext.mutedText
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = connColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = adbState.connectionState.name,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = connColor
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val pairColor = when (adbState.pairingState) {
                        AdbPairingState.PAIRED -> ext.onlineGreen
                        AdbPairingState.PAIRING_FAILED,
                        AdbPairingState.PAIRING_UNSUPPORTED_RUNTIME -> ext.dangerRed
                        else -> ext.mutedText
                    }
                    val authColor = when (adbState.authState) {
                        AdbAuthState.AUTHENTICATED -> ext.onlineGreen
                        AdbAuthState.AUTH_REJECTED -> ext.dangerRed
                        else -> ext.mutedText
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = pairColor.copy(alpha = 0.12f)) {
                        Text(
                            text = "Pairing: ${adbState.pairingState.name}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = pairColor
                        )
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = authColor.copy(alpha = 0.12f)) {
                        Text(
                            text = "Auth: ${adbState.authState.name}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = authColor
                        )
                    }
                }

                adbState.availability?.let { avail ->
                    Text(
                        text = avail.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "API ${avail.sdkVersion} • DevOptions=${avail.isDeveloperOptionsEnabled} • WiFi=${avail.isWifiConnected}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.mutedText
                    )
                }

                if (adbState.keyFingerprint.isNotBlank()) {
                    Text(
                        text = "RidePilot ADB Key SHA-256: ${adbState.keyFingerprint.take(29)}...",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = ext.mutedText
                    )
                }

                if (adbState.statusMessage.isNotBlank()) {
                    Text(
                        text = adbState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (adbState.connectionState == AdbConnectionState.CONNECTED) ext.onlineGreen else ext.mutedText
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenDeveloperOptions,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Dev Options")
                    }
                    OutlinedButton(
                        onClick = {
                            if (adbState.connectionState == AdbConnectionState.DISCOVERING) {
                                onStopAdbDiscovery()
                            } else {
                                onStartAdbDiscovery()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(if (adbState.connectionState == AdbConnectionState.DISCOVERING) "Stop Scan" else "Scan mDNS")
                    }
                }

                if (adbState.discoveredEndpoints.isNotEmpty()) {
                    Text(
                        text = "Discovered Endpoints (tap to fill):",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.mutedText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        adbState.discoveredEndpoints.forEach { ep ->
                            FilterChip(
                                selected = adbHostText == ep.host && adbPortText == ep.port.toString(),
                                onClick = {
                                    adbHostText = ep.host
                                    adbPortText = ep.port.toString()
                                },
                                label = {
                                    val prefix = if (ep.kind == AdbEndpointInfo.Kind.PAIRING) "PAIR" else "CONN"
                                    Text("$prefix ${ep.host}:${ep.port}")
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = adbHostText,
                        onValueChange = { adbHostText = it },
                        label = { Text("Host IP") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = adbPortText,
                        onValueChange = { adbPortText = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = adbPairCodeText,
                    onValueChange = { adbPairCodeText = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text("6-Digit Pairing Code (user-entered)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onPairWirelessAdb(
                                adbHostText,
                                adbPortText.toIntOrNull() ?: 0,
                                adbPairCodeText
                            )
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Pair")
                    }
                    Button(
                        onClick = {
                            onConnectWirelessAdb(
                                adbHostText,
                                adbPortText.toIntOrNull() ?: 0
                            )
                        },
                        enabled = adbState.connectionState != AdbConnectionState.CONNECTED &&
                            adbState.connectionState != AdbConnectionState.CONNECTING,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ext.onlineGreen, contentColor = Color.White)
                    ) {
                        Text("Connect")
                    }
                    OutlinedButton(
                        onClick = onDisconnectWirelessAdb,
                        enabled = adbState.connectionState == AdbConnectionState.CONNECTED ||
                            adbState.connectionState == AdbConnectionState.DISCOVERING ||
                            adbState.connectionState == AdbConnectionState.CONNECTING,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Disconnect")
                    }
                }
            }
        }

        // Honest Android 12-16 Mechanism Capability Matrix
        RidePilotCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Android 12–16 Mechanism Audit",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                touchState.backendStatuses.forEachIndexed { index, status ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = status.backend.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (status.isAvailable) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (status.isAvailable) ext.onlineGreen else ext.warningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = status.statusSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status.isAvailable) ext.onlineGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Privilege: ${status.permissionRequirement} • Ordinary APK: ${if (status.worksInOrdinaryApk()) "Yes" else "No"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                        Text(
                            text = status.androidVersionNotes,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                    }
                }
            }
        }

        // RidePilot-owned Interactive Target Touch Pad
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.5.dp, Color(0xFF38BDF8))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "RidePilot Target Touch Pad",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(
                        text = "Hits: $padHitCount",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .background(Color(0xFF1E293B), RoundedCornerShape(14.dp))
                        .onGloballyPositioned { coords ->
                            val posInWindow = coords.positionInWindow()
                            val rootOnScreen = IntArray(2)
                            view.rootView.getLocationOnScreen(rootOnScreen)
                            val left = rootOnScreen[0] + posInWindow.x
                            val top = rootOnScreen[1] + posInWindow.y
                            padScreenBounds = RectF(
                                left,
                                top,
                                left + coords.size.width.toFloat(),
                                top + coords.size.height.toFloat()
                            )
                        }
                        .pointerInput(Unit) {
                            var downTimeMs = 0L
                            var downX = 0f
                            var downY = 0f
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: continue
                                    when (event.type) {
                                        PointerEventType.Press -> {
                                            downTimeMs = System.currentTimeMillis()
                                            downX = change.position.x
                                            downY = change.position.y
                                            padEventSummary = "DOWN at local (${downX.roundToInt()}, ${downY.roundToInt()})"
                                        }
                                        PointerEventType.Move -> {
                                            padEventSummary = "MOVE (${downX.roundToInt()},${downY.roundToInt()}) -> (${change.position.x.roundToInt()},${change.position.y.roundToInt()})"
                                        }
                                        PointerEventType.Release -> {
                                            val heldMs = (System.currentTimeMillis() - downTimeMs).coerceAtLeast(0L)
                                            padHitCount++
                                            padEventSummary = "UP at local (${change.position.x.roundToInt()}, ${change.position.y.roundToInt()}) • held ${heldMs}ms"
                                        }
                                    }
                                }
                            }
                        }
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val b = padScreenBounds
                        Text(
                            text = if (b != null) {
                                "Screen Bounds: (${b.left.roundToInt()}, ${b.top.roundToInt()}) -> (${b.right.roundToInt()}, ${b.bottom.roundToInt()})"
                            } else {
                                "Measuring screen bounds..."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8)
                        )
                        Text(
                            text = padEventSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF7DD3FC)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            padScreenBounds?.let { b ->
                                startXText = b.centerX().roundToInt().toString()
                                startYText = b.centerY().roundToInt().toString()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8))
                    ) {
                        Text("Fill Pad Tap", color = Color.White)
                    }
                    OutlinedButton(
                        onClick = {
                            padScreenBounds?.let { b ->
                                selectedGesture = GestureType.SWIPE
                                durationText = GestureRequest.DEFAULT_SWIPE_DURATION_MS.toString()
                                startXText = (b.left + b.width() * 0.18f).roundToInt().toString()
                                startYText = b.centerY().roundToInt().toString()
                                endXText = (b.left + b.width() * 0.82f).roundToInt().toString()
                                endYText = b.centerY().roundToInt().toString()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8))
                    ) {
                        Text("Fill Pad Swipe", color = Color.White)
                    }
                }
            }
        }

        // Gesture Configuration & Dispatch Card
        RidePilotCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Configure & Run Gesture",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Interaction Backend",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.mutedText
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TouchInteractionBackend.entries.forEach { b ->
                        FilterChip(
                            selected = selectedBackend == b,
                            onClick = { selectedBackend = b },
                            label = { Text(b.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF1D4ED8),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Text(
                    text = "Gesture Type",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.mutedText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GestureType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedGesture == type,
                            onClick = {
                                selectedGesture = type
                                durationText = when (type) {
                                    GestureType.TAP -> GestureRequest.DEFAULT_TAP_DURATION_MS.toString()
                                    GestureType.LONG_PRESS -> GestureRequest.DEFAULT_LONG_PRESS_DURATION_MS.toString()
                                    GestureType.SWIPE -> GestureRequest.DEFAULT_SWIPE_DURATION_MS.toString()
                                }
                            },
                            label = { Text(type.displayName) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = startXText,
                        onValueChange = { startXText = it },
                        label = { Text("Start X (px)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = startYText,
                        onValueChange = { startYText = it },
                        label = { Text("Start Y (px)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (selectedGesture == GestureType.SWIPE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = endXText,
                            onValueChange = { endXText = it },
                            label = { Text("End X (px)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endYText,
                            onValueChange = { endYText = it },
                            label = { Text("End Y (px)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it },
                    label = { Text("Duration (ms)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(45L, 250L, 650L, 1000L).forEach { presetMs ->
                        FilterChip(
                            selected = durationText == presetMs.toString(),
                            onClick = { durationText = presetMs.toString() },
                            label = { Text("${presetMs}ms") }
                        )
                    }
                }

                val isDispatching = touchState.state == TouchExecutionState.DISPATCHING
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onRunGesture(
                                selectedGesture,
                                selectedBackend,
                                startXText.toFloatOrNull() ?: -1f,
                                startYText.toFloatOrNull() ?: -1f,
                                endXText.toFloatOrNull() ?: -1f,
                                endYText.toFloatOrNull() ?: -1f,
                                durationText.toLongOrNull() ?: -1L
                            )
                        },
                        enabled = !isDispatching,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.onlineGreen,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isDispatching) "Executing..." else "Execute Gesture")
                    }
                    if (isDispatching) {
                        OutlinedButton(
                            onClick = onCancelActive,
                            modifier = Modifier.height(50.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel")
                        }
                    }
                }

                touchState.lastResult?.let { result ->
                    val ok = result.isConfirmedByApi
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = (if (ok) ext.onlineGreen else ext.dangerRed).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, if (ok) ext.onlineGreen else ext.dangerRed)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (ok) {
                                    "Confirmed by API (${result.latencyMs}ms)"
                                } else {
                                    "Not Confirmed • ${result.state.name} (${result.errorCode})"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (ok) ext.onlineGreen else ext.dangerRed
                            )
                            Text(
                                text = result.message,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Interaction Log Card
        RidePilotCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Interaction Log (${touchState.logs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onClearLogs) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
                if (touchState.logs.isEmpty()) {
                    Text(
                        text = "No touch execution events recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText
                    )
                } else {
                    touchState.logs.asReversed().take(25).forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "[${FormatUtils.formatTime(entry.timestampMillis)}] ${entry.state.name} • ${entry.actionSummary}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = when (entry.state) {
                                    TouchExecutionState.COMPLETED -> ext.onlineGreen
                                    TouchExecutionState.FAILED,
                                    TouchExecutionState.CANCELLED,
                                    TouchExecutionState.DISCONNECTED -> ext.dangerRed
                                    TouchExecutionState.DISPATCHING -> Color(0xFF2563EB)
                                    TouchExecutionState.IDLE -> ext.mutedText
                                }
                            )
                            if (entry.detail.isNotBlank()) {
                                Text(
                                    text = entry.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.mutedText
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        // Wireless ADB Event Log Card
        RidePilotCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Wireless ADB Log (${adbState.logs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onClearAdbLogs) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
                if (adbState.logs.isEmpty()) {
                    Text(
                        text = "No Wireless ADB events recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText
                    )
                } else {
                    adbState.logs.asReversed().take(20).forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "[${FormatUtils.formatTime(entry.timestampMillis)}] ${entry.state.name} • ${entry.title}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (entry.detail.isNotBlank()) {
                                Text(
                                    text = entry.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.mutedText
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
