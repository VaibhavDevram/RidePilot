package com.ridepilot.simulator

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun OfferCardContent(
    config: SimScenarioConfig,
    remainingSeconds: Int,
    attemptHint: String,
    launchedAtMs: Long,
    onAttemptHint: (String) -> Unit,
    onAccepted: (String) -> Unit,
    onDeclined: () -> Unit
) {
    val fareDisplay = formatSimDigits(config.fareRupees().toString(), config.useDevanagariDigits)
    val pickupDisplay = formatSimDigits(config.pickupKm().toString(), config.useDevanagariDigits)
    val tripDisplay = formatSimDigits(config.tripKm().toString(), config.useDevanagariDigits)
    val durationDisplay = formatSimDigits(config.durationMin().toString(), config.useDevanagariDigits)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(2.dp, config.platform.accentColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = config.platform.accentColor,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "${config.platform.displayName} • [SIM:${config.platform.name}]",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                if (config.includeLiveTimer) {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "Expires in ${remainingSeconds}s",
                            color = Color(0xFFB45309),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Text(
                text = config.platform.offerTitle,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )

            Text(
                text = if (config.useDevanagariDigits) {
                    "भाडे ₹$fareDisplay • Pickup $pickupDisplay km • Drop $tripDisplay km • $durationDisplay min"
                } else {
                    "Fare ₹$fareDisplay • Pickup $pickupDisplay km away • Drop $tripDisplay km • $durationDisplay min"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF047857)
            )

            Text(
                text = config.platform.routeHint,
                fontSize = 13.sp,
                color = Color(0xFF475569)
            )

            if (config.includePromoClutter) {
                Text(
                    text = "Complete 10 rides for ₹300 bonus • Documents & KYC verified",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            when (config.gestureStyle) {
                GestureStyle.TAP_BUTTON -> {
                    val label = if (config.useDevanagariDigits) "स्वीकार" else "Accept"
                    Button(
                        onClick = {
                            val elapsed = SystemClock.elapsedRealtime() - launchedAtMs
                            onAccepted("Tapped '$label' in ${elapsed}ms")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                GestureStyle.FARE_BUTTON -> {
                    val label = "Accept ₹$fareDisplay"
                    Button(
                        onClick = {
                            val elapsed = SystemClock.elapsedRealtime() - launchedAtMs
                            onAccepted("Tapped '$label' in ${elapsed}ms")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                GestureStyle.NESTED_CLICK_TEXT -> {
                    // Inner Text is non-clickable inside a clickable Box so RidePilot tests ancestor click & gesture tap
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF16A34A))
                            .clickable {
                                val elapsed = SystemClock.elapsedRealtime() - launchedAtMs
                                onAccepted("Ancestor Click / Gesture Tap in ${elapsed}ms")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tap to Accept",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                GestureStyle.SWIPE_SLIDER_NORMAL -> {
                    SwipeToAcceptBar(
                        label = "Slide to Accept",
                        minDragDurationMs = 120L,
                        accentColor = config.platform.accentColor,
                        onAttemptFeedback = onAttemptHint,
                        onAccepted = onAccepted
                    )
                }

                GestureStyle.SWIPE_SLIDER_SLOW -> {
                    SwipeToAcceptBar(
                        label = "Swipe to Accept",
                        minDragDurationMs = 400L,
                        accentColor = config.platform.accentColor,
                        onAttemptFeedback = onAttemptHint,
                        onAccepted = onAccepted
                    )
                }

                GestureStyle.DECLINE_TRAP_AND_ACCEPT -> {
                    Text(
                        text = "Acceptance Rate: 92% • Pass unused",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onDeclined,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                        ) {
                            Text("Decline", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Button(
                            onClick = {
                                val elapsed = SystemClock.elapsedRealtime() - launchedAtMs
                                onAccepted("Avoided Decline Trap, Accepted in ${elapsed}ms")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                        ) {
                            Text("Accept", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            Text(
                text = attemptHint,
                fontSize = 12.sp,
                color = Color(0xFF334155),
                maxLines = 1
            )

            TextButton(
                onClick = onDeclined,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Dismiss Offer", color = Color(0xFF64748B))
            }
        }
    }
}

@Composable
fun SwipeToAcceptBar(
    label: String,
    minDragDurationMs: Long,
    accentColor: Color,
    onAttemptFeedback: (String) -> Unit,
    onAccepted: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thumbSizeDp = 48.dp
    val thumbSizePx = with(density) { thumbSizeDp.toPx() }
    val paddingPx = with(density) { 4.dp.toPx() }

    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val offsetX = remember { Animatable(0f) }
    var dragStartMs by remember { mutableStateOf(0L) }
    var startedNearThumb by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFFDCFCE7))
            .border(2.dp, Color(0xFF16A34A), RoundedCornerShape(28.dp))
            .semantics { contentDescription = label }
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .pointerInput(minDragDurationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        dragStartMs = SystemClock.elapsedRealtime()
                        startedNearThumb = startOffset.x <= (trackWidthPx * 0.48f)
                        if (!startedNearThumb) {
                            onAttemptFeedback("Drag didn't start on left thumb")
                        }
                    },
                    onDragCancel = {
                        scope.launch { offsetX.animateTo(0f, tween(150)) }
                    },
                    onDragEnd = {
                        val maxOffset = (trackWidthPx - thumbSizePx - paddingPx * 2f).coerceAtLeast(1f)
                        val progress = (offsetX.value / maxOffset).coerceIn(0f, 1f)
                        val elapsed = (SystemClock.elapsedRealtime() - dragStartMs).coerceAtLeast(1L)

                        if (startedNearThumb && progress >= 0.72f && elapsed >= minDragDurationMs) {
                            onAccepted("Compose Swipe ${(progress * 100).toInt()}% in ${elapsed}ms")
                        } else {
                            val reason = when {
                                !startedNearThumb -> "Start outside thumb ignored"
                                progress < 0.72f -> "Short swipe ${(progress * 100).toInt()}% (<72%)"
                                else -> "Too fast (${elapsed}ms < ${minDragDurationMs}ms) — waiting for retry"
                            }
                            onAttemptFeedback(reason)
                            scope.launch { offsetX.animateTo(0f, tween(160)) }
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        if (startedNearThumb) {
                            val maxOffset = (trackWidthPx - thumbSizePx - paddingPx * 2f).coerceAtLeast(1f)
                            val target = (offsetX.value + dragAmount).coerceIn(0f, maxOffset)
                            scope.launch { offsetX.snapTo(target) }
                        }
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = if (minDragDurationMs >= 400L) "$label (≥400ms)" else label,
            color = Color(0xFF166534),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Box(
            modifier = Modifier
                .padding(start = 4.dp)
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(accentColor),
            contentAlignment = Alignment.Center
        ) {
            Text("➜", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}
