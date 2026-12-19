package com.ridepilot.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ridepilot.app.RidePilotApplication
import com.ridepilot.app.service.touch.GestureRequest
import com.ridepilot.app.service.touch.TouchExecutionCallback
import com.ridepilot.app.service.touch.TouchExecutionResult
import com.ridepilot.app.service.touch.TouchInteractionBackend
import com.ridepilot.app.service.touch.TouchInteractionManager
import com.ridepilot.app.domain.filter.OfferUiMatcher
import com.ridepilot.app.domain.filter.PlatformOfferParser
import com.ridepilot.app.domain.filter.RideFilterEngine
import com.ridepilot.app.domain.model.RideSource
import com.ridepilot.app.domain.model.RideStatus
import com.ridepilot.app.domain.model.SupportedPlatform
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Low-latency Accessibility Assistant scoped strictly to supported driver/delivery partner
 * apps via ride_accessibility_config.xml (with android:canPerformGestures="true").
 */
class RideAccessibilityService : AccessibilityService() {

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val touchManager by lazy { TouchInteractionManager.getInstance() }

    @Volatile
    private var lastProcessedSignature: String = ""

    @Volatile
    private var lastProcessedAtMillis: Long = 0L

    @Volatile
    private var lastAutoAcceptAtMillis: Long = 0L

    @Volatile
    private var lastDumpAt: Long = 0L

    @Volatile
    private var activeVerifyInProgress: Boolean = false

    @Volatile
    private var activeAcceptedRideId: Long? = null

    @Volatile
    private var activeAcceptedPlatform: SupportedPlatform? = null

    @Volatile
    private var activeAcceptedAtMillis: Long = 0L

    @Volatile
    private var pendingConfirmRideId: Long? = null

    @Volatile
    private var pendingConfirmPlatform: SupportedPlatform? = null

    @Volatile
    private var pendingConfirmFare: Double = 0.0

    @Volatile
    private var pendingConfirmReason: String = ""

    @Volatile
    private var pendingConfirmAtMillis: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val app = applicationContext as? RidePilotApplication ?: return
        val prefs = app.container.preferencesRepository.current
        if (!prefs.isOnline || !prefs.assistantEnabled || !prefs.accessibilityAssistEnabled) {
            return
        }

        val eventStartNanos = System.nanoTime()
        val now = System.currentTimeMillis()
        val isWindowTransition = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        if (!isWindowTransition && now - lastProcessedAtMillis < CONTENT_EVENT_COOLDOWN_MILLIS) {
            return
        }

        val isDebuggable = (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val candidateWindows = collectCandidateRootNodes(event.packageName?.toString(), isDebuggable)
        if (candidateWindows.isEmpty()) return

        for ((pkg, root) in candidateWindows) {
            val scan = scanWindowFast(root)
            val snapshot = scan.snapshot
            if (snapshot.length < 6) continue

            val platform = if (isDebuggable && pkg == SIMULATOR_PACKAGE) {
                resolveSimulatorPlatform(snapshot)
            } else {
                SupportedPlatform.fromPackageName(pkg)
            } ?: continue
            if (platform !in prefs.enabledPlatforms) continue

            checkActiveRideLifecycleTransition(app, platform, snapshot, now)

            // Fast skip on non-offer screens; defer diagnostic tree dump until after offer handling
            val initialSliderBounds = scan.sliderNode?.let { resolveSliderBounds(it) }
            val initialButtonTarget = scan.bestAcceptNode()?.let { resolveButtonTarget(it) }
            if (initialSliderBounds == null && initialButtonTarget == null) {
                if (isDebuggable && snapshot.contains('₹') && now - lastDumpAt > 2_000L) {
                    lastDumpAt = now
                    val header = "=== NO_CTA ${platform.displayName} pkg=$pkg windows=${candidateWindows.size} snapshot: $snapshot"
                    val treeText = buildTreeDumpString(root)
                    writeDebugTraceAsync(header + "\n" + treeText)
                }
                continue
            }

            val offer = PlatformOfferParser.parse(
                platform = platform,
                title = platform.displayName,
                body = snapshot,
                source = RideSource.ACCESSIBILITY,
                detectedAtMillis = now
            ) ?: continue

            val fare = offer.fareRupees ?: run {
                Log.w(TAG, "Offer UI found but fare unparsed: $snapshot")
                null
            } ?: continue

            val signature = "${platform.name}:$fare:${offer.pickupDistanceKm}:${offer.tripDistanceKm}"
            if (signature == lastProcessedSignature && now - lastProcessedAtMillis < SAME_CARD_COOLDOWN_MILLIS) {
                continue
            }

            val evaluation = RideFilterEngine.evaluate(
                offer = offer,
                rule = prefs.filterRule,
                enabledPlatforms = prefs.enabledPlatforms
            )

            if (!evaluation.isMatch) {
                lastProcessedSignature = signature
                lastProcessedAtMillis = now
                app.container.rideRepository.publishOfferEvaluation(evaluation)
                ioScope.launch {
                    app.container.rideRepository.insertDetectedOfferIfNotDuplicate(
                        platform = platform,
                        fareRupees = fare,
                        distanceKm = offer.tripDistanceKm ?: 0.0,
                        pickupDistanceKm = offer.pickupDistanceKm ?: 0.0,
                        durationMinutes = offer.durationMinutes ?: 0,
                        status = RideStatus.REJECTED_BY_FILTER,
                        source = RideSource.ACCESSIBILITY,
                        notes = evaluation.reasonSummary,
                        nowMillis = now
                    )
                }
                return
            }

            if (!prefs.filterRule.autoAssistAccept) {
                lastProcessedSignature = signature
                lastProcessedAtMillis = now
                app.container.rideRepository.publishOfferEvaluation(evaluation)
                ioScope.launch {
                    app.container.rideRepository.insertDetectedOfferIfNotDuplicate(
                        platform = platform,
                        fareRupees = fare,
                        distanceKm = offer.tripDistanceKm ?: 0.0,
                        pickupDistanceKm = offer.pickupDistanceKm ?: 0.0,
                        durationMinutes = offer.durationMinutes ?: 0,
                        status = RideStatus.UNKNOWN,
                        source = RideSource.ACCESSIBILITY,
                        notes = "Alert Only (Auto-Accept OFF) • ${evaluation.reasonSummary}",
                        nowMillis = now
                    )
                }
                if (prefs.filterRule.alertOnGoodRide) {
                    RideNotificationListenerService.postGoodRideAlert(this, evaluation)
                }
                return
            }

            if (activeVerifyInProgress || now - lastAutoAcceptAtMillis < AUTO_ACCEPT_COOLDOWN_MILLIS) {
                return
            }

            lastAutoAcceptAtMillis = now
            activeVerifyInProgress = true

            // ZERO-OVERHEAD FAST PATH: Fire Attempt #0 synchronously before DB writes or logging!
            var fastAttempt0Fired = false
            var fastAttempt0Succeeded = false
            var fastGestureDeferred: CompletableDeferred<Boolean>? = null

            if (initialSliderBounds != null) {
                fastAttempt0Fired = true
                fastGestureDeferred = queueHorizontalSwipeNonBlocking(initialSliderBounds, 320L)
            } else if (initialButtonTarget != null) {
                if (!isCountdownLockedTarget(initialButtonTarget)) {
                    fastAttempt0Fired = true
                    val clicked = clickNodeOrDescendantsOrAncestors(initialButtonTarget)
                    if (clicked) {
                        fastAttempt0Succeeded = true
                    } else {
                        fastGestureDeferred = queueTapNonBlocking(
                            initialButtonTarget.bounds.exactCenterX(),
                            initialButtonTarget.bounds.exactCenterY()
                        )
                    }
                }
            }

            val fastLatencyMs = (System.nanoTime() - eventStartNanos) / 1_000_000.0
            Log.i(TAG, "FastAttempt #0 on ${platform.displayName} in ${"%.2f".format(Locale.US, fastLatencyMs)}ms click=$fastAttempt0Succeeded slider=${initialSliderBounds != null}")

            app.container.rideRepository.publishOfferEvaluation(evaluation)

            if (isDebuggable && now - lastDumpAt > 1_000L) {
                lastDumpAt = now
                val winSummary = buildWindowMetadataSummary(pkg)
                val header = "=== ${platform.displayName} fastMs=${"%.2f".format(Locale.US, fastLatencyMs)} click0=$fastAttempt0Succeeded windows=${candidateWindows.size} $winSummary snapshot: $snapshot"
                val treeText = buildTreeDumpString(root)
                writeDebugTraceAsync(header + "\n" + treeText)
            }

            // Write pending DB row concurrently on IO after Attempt #0 has already fired
            val pendingRowDeferred = ioScope.async {
                app.container.rideRepository.insertDetectedOfferIfNotDuplicate(
                    platform = platform,
                    fareRupees = fare,
                    distanceKm = offer.tripDistanceKm ?: 0.0,
                    pickupDistanceKm = offer.pickupDistanceKm ?: 0.0,
                    durationMinutes = offer.durationMinutes ?: 0,
                    status = RideStatus.UNKNOWN,
                    source = RideSource.ACCESSIBILITY,
                    notes = "Accepting on ${platform.displayName}…",
                    nowMillis = now
                )
            }

            mainScope.launch {
                try {
                    val outcome = acceptWithRetries(
                        pkg = pkg,
                        platform = platform,
                        firstRoot = root,
                        allowSimulator = isDebuggable,
                        fastAttempt0Fired = fastAttempt0Fired,
                        fastAttempt0Succeeded = fastAttempt0Succeeded,
                        fastGestureDeferred = fastGestureDeferred
                    )
                    val pendingRideId = pendingRowDeferred.await()

                    when (outcome) {
                        AcceptOutcome.CONFIRMED_ACCEPTED -> {
                            // Lock signature only after confirmed acceptance so missed offers can retry immediately
                            lastProcessedSignature = signature
                            lastProcessedAtMillis = System.currentTimeMillis()
                            pendingConfirmRideId = null
                            pendingConfirmPlatform = null

                            val verifiedNote = "Auto-accepted (Verified) • ${evaluation.reasonSummary}"
                            val confirmedId = if (pendingRideId != null) {
                                app.container.rideRepository.updateRideStatus(
                                    pendingRideId,
                                    RideStatus.ACCEPTED,
                                    verifiedNote
                                )
                                pendingRideId
                            } else {
                                app.container.rideRepository.promoteRecentUnknownOffer(
                                    platform = platform,
                                    fareRupees = fare,
                                    newStatus = RideStatus.ACCEPTED,
                                    notes = verifiedNote
                                )
                            }
                            if (confirmedId != null) {
                                activeAcceptedRideId = confirmedId
                                activeAcceptedPlatform = platform
                                activeAcceptedAtMillis = System.currentTimeMillis()
                            }
                            if (prefs.filterRule.alertOnGoodRide) {
                                RideNotificationListenerService.postGoodRideAlert(
                                    this@RideAccessibilityService,
                                    evaluation
                                )
                                RideAlertAudioPlayer.playAcceptedAlert(
                                    context = this@RideAccessibilityService,
                                    language = prefs.language,
                                    fareRupees = fare
                                )
                            }
                        }

                        AcceptOutcome.EXPIRED_OR_MISSED -> {
                            lastProcessedSignature = signature
                            lastProcessedAtMillis = System.currentTimeMillis()
                            pendingConfirmRideId = null
                            pendingConfirmPlatform = null
                            val expiredNote = "Expired / Taken by another rider • ${evaluation.reasonSummary}"
                            if (pendingRideId != null) {
                                app.container.rideRepository.updateRideStatus(
                                    pendingRideId,
                                    RideStatus.EXPIRED,
                                    expiredNote
                                )
                            }
                            Log.i(TAG, "Offer expired/missed on ${platform.displayName} (status=EXPIRED)")
                        }

                        AcceptOutcome.UNCONFIRMED -> {
                            if (pendingRideId != null) {
                                pendingConfirmRideId = pendingRideId
                                pendingConfirmPlatform = platform
                                pendingConfirmFare = fare
                                pendingConfirmReason = evaluation.reasonSummary
                                pendingConfirmAtMillis = System.currentTimeMillis()
                            }
                            val unconfirmedNote =
                                "Matched • Could not confirm auto-accept on ${platform.displayName} (${evaluation.reasonSummary})"
                            if (pendingRideId != null) {
                                app.container.rideRepository.updateRideStatus(
                                    pendingRideId,
                                    RideStatus.UNKNOWN,
                                    unconfirmedNote
                                )
                            }
                            Log.w(TAG, "Accept retries exhausted without confirming on ${platform.displayName}")
                        }
                    }
                } finally {
                    activeVerifyInProgress = false
                }
            }
            return
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        touchManager.attachAccessibilityService(this)
    }

    override fun onInterrupt() {
        activeVerifyInProgress = false
        touchManager.notifyServiceInterrupted()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        touchManager.detachAccessibilityService(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        touchManager.detachAccessibilityService(this)
        mainScope.cancel()
        ioScope.cancel()
        super.onDestroy()
    }

    private enum class AcceptOutcome {
        CONFIRMED_ACCEPTED,
        EXPIRED_OR_MISSED,
        UNCONFIRMED
    }

    private data class ButtonTarget(
        val node: AccessibilityNodeInfo,
        val candidate: AccessibilityNodeInfo,
        val bounds: Rect
    )

    private suspend fun acceptWithRetries(
        pkg: String,
        platform: SupportedPlatform,
        firstRoot: AccessibilityNodeInfo,
        allowSimulator: Boolean,
        fastAttempt0Fired: Boolean = false,
        fastAttempt0Succeeded: Boolean = false,
        fastGestureDeferred: CompletableDeferred<Boolean>? = null
    ): AcceptOutcome {
        val deadline = System.currentTimeMillis() + ACCEPT_BUDGET_MS
        var root: AccessibilityNodeInfo? = firstRoot
        var attempt = 0
        var swipeAttempt = 0
        var anyActionSucceeded = fastAttempt0Succeeded
        val swipeDurations = longArrayOf(320L, 550L, 250L, 700L)

        if (fastAttempt0Fired) {
            if (fastGestureDeferred != null) {
                val timedResult = withTimeoutOrNull(1_500L) { fastGestureDeferred.await() }
                if (timedResult == null) {
                    touchManager.cancelActiveGesture("FastAttempt #0 wait timed out")
                } else if (timedResult) {
                    anyActionSucceeded = true
                }
                swipeAttempt = if (findSliderTrackBounds(firstRoot) != null) 1 else 0
            }
            delay(AFTER_ACTION_MS)
            val pkgRoots = collectCandidateRootNodes(pkg, allowSimulator)
                .filter { it.first == pkg }
                .map { it.second }
            val stillOpenRoot = findOfferRootInList(pkgRoots)
            if (stillOpenRoot == null) {
                val outcome = verifyPostOfferOutcome(pkg, allowSimulator, anyActionSucceeded, deadline)
                writeDebugTraceAsync("Post-FastAttempt #0 pkgWindows=${pkgRoots.size} actionOk=$anyActionSucceeded outcome=$outcome")
                return outcome
            }
            writeDebugTraceAsync("Post-FastAttempt #0 offer STILL_OPEN pkgWindows=${pkgRoots.size}")
            root = stillOpenRoot
            attempt = 1
        } else {
            // Button is currently in a countdown lock (e.g. Ola "ACCEPT IN 1"): poll every 15ms and fire the instant it unlocks
            var unlockTarget = findAcceptButtonTarget(firstRoot)
            if (unlockTarget != null) {
                val waitDeadline = minOf(deadline, System.currentTimeMillis() + 1_650L)
                var unlockedFired = false
                while (System.currentTimeMillis() < waitDeadline) {
                    val refreshed = unlockTarget!!.candidate.refresh()
                    if (!refreshed) {
                        val pkgRoots = collectCandidateRootNodes(pkg, allowSimulator)
                            .filter { it.first == pkg }
                            .map { it.second }
                        val reRoot = findOfferRootInList(pkgRoots) ?: break
                        unlockTarget = findAcceptButtonTarget(reRoot) ?: break
                    }
                    if (!isCountdownLockedTarget(unlockTarget) && unlockTarget.candidate.isEnabled) {
                        val t0 = System.nanoTime()
                        val clicked = clickNodeOrDescendantsOrAncestors(unlockTarget)
                        val unlockClickMs = (System.nanoTime() - t0) / 1_000_000.0
                        writeDebugTraceAsync("Countdown unlocked -> ACTION_CLICK=$clicked in ${"%.2f".format(Locale.US, unlockClickMs)}ms label=${unlockTarget.candidate.text}")
                        if (clicked) {
                            anyActionSucceeded = true
                        } else if (dispatchTapAt(unlockTarget.bounds.exactCenterX(), unlockTarget.bounds.exactCenterY(), microMove = true)) {
                            anyActionSucceeded = true
                        }
                        unlockedFired = true
                        break
                    }
                    delay(15L)
                }
                if (unlockedFired) {
                    delay(AFTER_ACTION_MS)
                    val pkgRoots = collectCandidateRootNodes(pkg, allowSimulator)
                        .filter { it.first == pkg }
                        .map { it.second }
                    val stillOpenRoot = findOfferRootInList(pkgRoots)
                    if (stillOpenRoot == null) {
                        val outcome = verifyPostOfferOutcome(pkg, allowSimulator, anyActionSucceeded, deadline)
                        writeDebugTraceAsync("Post-UnlockClick pkgWindows=${pkgRoots.size} actionOk=$anyActionSucceeded outcome=$outcome")
                        return outcome
                    }
                    root = stillOpenRoot
                    attempt = 1
                }
            }
        }

        while (attempt < MAX_ATTEMPTS && System.currentTimeMillis() < deadline) {
            val r = root ?: return AcceptOutcome.UNCONFIRMED
            val slider = findSliderTrackBounds(r)
            val button = findAcceptButtonTarget(r)
            if (slider == null && button == null) {
                return verifyPostOfferOutcome(pkg, allowSimulator, anyActionSucceeded, deadline)
            }

            val useSlider = slider != null && (button == null || attempt % 2 == 0)
            if (useSlider) {
                val dur = swipeDurations[swipeAttempt % swipeDurations.size]
                swipeAttempt++
                val msg = "Attempt #$attempt SWIPE ($dur ms) on ${platform.displayName} track=$slider"
                Log.i(TAG, msg)
                writeDebugTraceAsync(msg)
                if (dispatchHorizontalSwipe(slider!!, dur)) {
                    anyActionSucceeded = true
                }
            } else {
                val b = button!!
                val msg = "Attempt #$attempt CLICK/TAP on ${platform.displayName} cls=${b.candidate.className} label=${b.candidate.text ?: b.candidate.contentDescription} id=${b.candidate.viewIdResourceName} bounds=${b.bounds}"
                Log.i(TAG, msg)
                writeDebugTraceAsync(msg)
                if (attempt % 2 == 0) {
                    val clicked = clickNodeOrDescendantsOrAncestors(b)
                    writeDebugTraceAsync("Attempt #$attempt ACTION_CLICK=$clicked")
                    if (clicked) {
                        anyActionSucceeded = true
                    } else {
                        val tapped = dispatchTapAt(b.bounds.exactCenterX(), b.bounds.exactCenterY(), microMove = true)
                        writeDebugTraceAsync("Attempt #$attempt fallbackTap=$tapped")
                        if (tapped) anyActionSucceeded = true
                    }
                } else {
                    val tapX = if (attempt >= 3) b.bounds.exactCenterX() + 8f else b.bounds.exactCenterX()
                    val tapY = if (attempt >= 3) b.bounds.exactCenterY() - 4f else b.bounds.exactCenterY()
                    val tapped = dispatchTapAt(tapX, tapY, microMove = true)
                    writeDebugTraceAsync("Attempt #$attempt microMoveTap=$tapped ($tapX,$tapY)")
                    if (tapped) anyActionSucceeded = true
                }
            }

            delay(AFTER_ACTION_MS)
            val pkgRoots = collectCandidateRootNodes(pkg, allowSimulator)
                .filter { it.first == pkg }
                .map { it.second }
            val stillOpenRoot = findOfferRootInList(pkgRoots)
            if (stillOpenRoot == null) {
                val outcome = verifyPostOfferOutcome(pkg, allowSimulator, anyActionSucceeded, deadline)
                writeDebugTraceAsync("Post-Attempt #$attempt pkgWindows=${pkgRoots.size} actionOk=$anyActionSucceeded outcome=$outcome")
                return outcome
            } else {
                writeDebugTraceAsync("Post-Attempt #$attempt offer STILL_OPEN pkgWindows=${pkgRoots.size}")
                root = stillOpenRoot
            }
            attempt++
        }

        val finalPkgRoots = collectCandidateRootNodes(pkg, allowSimulator)
            .filter { it.first == pkg }
            .map { it.second }
        if (finalPkgRoots.isEmpty() || findOfferRootInList(finalPkgRoots) != null) {
            writeDebugTraceAsync("Final check: offer still open or window missing -> UNCONFIRMED")
            return AcceptOutcome.UNCONFIRMED
        }
        val finalOutcome = verifyPostOfferOutcome(pkg, allowSimulator, anyActionSucceeded, deadline)
        writeDebugTraceAsync("Final check pkgWindows=${finalPkgRoots.size} actionOk=$anyActionSucceeded outcome=$finalOutcome")
        return finalOutcome
    }

    private fun clickNodeOrDescendantsOrAncestors(target: ButtonTarget): Boolean {
        val maxButtonHeightPx = (resources.displayMetrics.density * 150f).toInt().coerceAtLeast(210)
        // Check target.node and candidate directly first, then clickable descendants, then ancestors
        val directNodes = listOf(target.node, target.candidate).distinct()
        for (n in directNodes) {
            val rect = Rect()
            n.getBoundsInScreen(rect)
            if (rect.height() in 24..maxButtonHeightPx && n.isEnabled && n.isClickable) {
                if (n.isFocusable && !n.isFocused) {
                    n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                }
                if (n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
        }
        val clickableChild = findClickableDescendant(target.candidate, maxButtonHeightPx, depth = 0)
        if (clickableChild != null) {
            if (clickableChild.isFocusable && !clickableChild.isFocused) {
                clickableChild.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            }
            if (clickableChild.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
        }
        var node: AccessibilityNodeInfo? = target.candidate.parent
        var hops = 0
        while (node != null && hops < 6) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.height() in 24..maxButtonHeightPx &&
                node.isEnabled &&
                node.isClickable
            ) {
                if (node.isFocusable && !node.isFocused) {
                    node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                }
                if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            node = node.parent
            hops++
        }
        return false
    }

    private fun findClickableDescendant(
        node: AccessibilityNodeInfo,
        maxButtonHeightPx: Int,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (depth > 3) return null
        val count = node.childCount
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            val rect = Rect()
            child.getBoundsInScreen(rect)
            if (child.isVisibleToUser &&
                child.isEnabled &&
                child.isClickable &&
                rect.height() in 24..maxButtonHeightPx &&
                !OfferUiMatcher.isRejectedControl(
                    child.text?.toString() ?: child.contentDescription?.toString(),
                    child.viewIdResourceName
                )
            ) {
                return child
            }
            val nested = findClickableDescendant(child, maxButtonHeightPx, depth + 1)
            if (nested != null) return nested
        }
        return null
    }

    private fun findOfferRootInList(roots: List<AccessibilityNodeInfo>): AccessibilityNodeInfo? {
        return roots.firstOrNull { r ->
            findSliderTrackBounds(r) != null || findAcceptButtonTarget(r) != null
        }
    }

    private suspend fun verifyPostOfferOutcome(
        expectedPkg: String,
        allowSimulator: Boolean,
        anyActionSucceeded: Boolean,
        deadlineMs: Long
    ): AcceptOutcome {
        // Give partner app up to 700ms (2 quick checks) to finish transitioning to pickup/OTP screen
        for (check in 0..2) {
            val pkgRoots = collectCandidateRootNodes(expectedPkg, allowSimulator)
                .filter { it.first == expectedPkg }
                .map { it.second }
            if (pkgRoots.isEmpty()) {
                return if (check == 2) AcceptOutcome.UNCONFIRMED else {
                    if (System.currentTimeMillis() + 350L >= deadlineMs) return AcceptOutcome.UNCONFIRMED
                    delay(350L)
                    continue
                }
            }
            if (findOfferRootInList(pkgRoots) != null) {
                return AcceptOutcome.UNCONFIRMED
            }

            var sawIdleOrExpired = false
            val combinedPostSnap = StringBuilder()
            for (r in pkgRoots) {
                val textBuf = StringBuilder()
                collectNodeText(r, textBuf, 0, intArrayOf(MAX_NODES_TO_READ))
                val snap = textBuf.toString().trim()
                if (snap.isNotEmpty()) {
                    if (combinedPostSnap.isNotEmpty()) combinedPostSnap.append(" | ")
                    combinedPostSnap.append(snap)
                }
                if (OfferUiMatcher.isPostAcceptNavigationScreen(snap)) {
                    writeDebugTraceAsync("PostOffer check=$check CONFIRMED_ACCEPTED postSnap=$snap")
                    return AcceptOutcome.CONFIRMED_ACCEPTED
                }
                if (OfferUiMatcher.isIdleOrExpiredScreen(snap)) {
                    sawIdleOrExpired = true
                }
            }

            if (sawIdleOrExpired || !anyActionSucceeded) {
                writeDebugTraceAsync("PostOffer check=$check EXPIRED_OR_MISSED actionOk=$anyActionSucceeded postSnap=$combinedPostSnap")
                return AcceptOutcome.EXPIRED_OR_MISSED
            }
            if (check < 2 && System.currentTimeMillis() + 350L < deadlineMs) {
                delay(350L)
            } else if (check == 2) {
                writeDebugTraceAsync("PostOffer check=$check UNCONFIRMED postSnap=$combinedPostSnap")
            }
        }
        return AcceptOutcome.UNCONFIRMED
    }

    private fun buildWindowMetadataSummary(targetPkg: String): String {
        val sb = StringBuilder()
        runCatching {
            windows?.forEachIndexed { idx, w ->
                val pkg = w.root?.packageName?.toString().orEmpty()
                if (pkg == targetPkg) {
                    val b = Rect()
                    w.getBoundsInScreen(b)
                    sb.append("[w").append(idx)
                        .append(" type=").append(w.type)
                        .append(" active=").append(w.isActive)
                        .append(" focused=").append(w.isFocused)
                        .append(" layer=").append(w.layer)
                        .append(" title=").append(w.title)
                        .append(" ").append(b)
                        .append("]")
                }
            }
        }
        return sb.toString()
    }

    private fun buildTreeDumpString(
        node: AccessibilityNodeInfo,
        depth: Int = 0,
        budget: IntArray = intArrayOf(600),
        out: StringBuilder = StringBuilder()
    ): String {
        if (budget[0]-- <= 0 || depth > MAX_TREE_DEPTH) return out.toString()
        val r = Rect()
        node.getBoundsInScreen(r)
        val viewId = node.viewIdResourceName
        val sensitiveFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            node.isAccessibilityDataSensitive
        } else {
            false
        }
        val showActions = node.isClickable ||
            (viewId != null && (viewId.contains("accept") || viewId.contains("fade") || viewId.contains("overlay")))
        val acts = if (showActions) {
            node.actionList.joinToString(",") { it.id.toString() }
        } else {
            ""
        }
        out.append("  ".repeat(depth))
            .append(node.className)
            .append(" id=").append(viewId)
            .append(" t=").append(node.text)
            .append(" d=").append(node.contentDescription)
            .append(" click=").append(node.isClickable)
            .append(" en=").append(node.isEnabled)
            .append(" focus=").append(node.isFocusable)
            .append(" vis=").append(node.isVisibleToUser)
            .append(" sens=").append(sensitiveFlag)
            .apply { if (acts.isNotEmpty()) append(" acts=[").append(acts).append(']') }
            .append(' ').append(r).append('\n')
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { buildTreeDumpString(it, depth + 1, budget, out) }
        }
        return out.toString()
    }

    private fun writeDebugTraceAsync(entry: String) {
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) return
        ioScope.launch {
            runCatching {
                val file = File(filesDir, DEBUG_TRACE_FILE)
                if (file.exists() && file.length() > MAX_TRACE_BYTES) {
                    val tail = file.readText().takeLast(MAX_TRACE_BYTES / 2)
                    file.writeText(tail)
                }
                val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
                file.appendText("[$ts] $entry\n")
            }
        }
    }

    private fun isCandidatePackage(pkg: String, allowSimulator: Boolean): Boolean {
        return SupportedPlatform.fromPackageName(pkg) != null || (allowSimulator && pkg == SIMULATOR_PACKAGE)
    }

    private fun resolveSimulatorPlatform(snapshot: String): SupportedPlatform? {
        val marker = Regex("""\[SIM:([A-Z_]+)]""").find(snapshot)?.groupValues?.getOrNull(1)
        if (marker != null) {
            SupportedPlatform.entries.firstOrNull { it.name == marker && it != SupportedPlatform.OTHER }?.let {
                return it
            }
        }
        return SupportedPlatform.entries
            .firstOrNull { it != SupportedPlatform.OTHER && snapshot.contains(it.displayName, ignoreCase = true) }
            ?: SupportedPlatform.RAPIDO
    }

    private fun isCountdownLockedTarget(target: ButtonTarget): Boolean {
        val label = target.candidate.text?.toString()?.trim().orEmpty()
        if (COUNTDOWN_BUTTON_REGEX.containsMatchIn(label)) return true
        return !target.candidate.isEnabled && !target.node.isEnabled
    }

    private fun collectCandidateRootNodes(
        eventPkg: String?,
        allowSimulator: Boolean
    ): List<Pair<String, AccessibilityNodeInfo>> {
        val results = mutableListOf<Pair<String, AccessibilityNodeInfo>>()
        val seenRoots = HashSet<Int>()

        // Check top-most floating overlay windows first (reversed Z-order)
        runCatching {
            windows?.asReversed()?.forEach { window ->
                val root = window.root ?: return@forEach
                val pkg = root.packageName?.toString().orEmpty()
                if (isCandidatePackage(pkg, allowSimulator)) {
                    val identity = System.identityHashCode(root)
                    if (seenRoots.add(identity)) {
                        results.add(pkg to root)
                    }
                }
            }
        }

        val activeRoot = rootInActiveWindow
        if (activeRoot != null) {
            val activePkg = activeRoot.packageName?.toString() ?: eventPkg.orEmpty()
            if (isCandidatePackage(activePkg, allowSimulator)) {
                val identity = System.identityHashCode(activeRoot)
                if (seenRoots.add(identity)) {
                    results.add(activePkg to activeRoot)
                }
            }
        }

        return results
    }

    private fun checkActiveRideLifecycleTransition(
        app: RidePilotApplication,
        platform: SupportedPlatform,
        snapshot: String,
        nowMillis: Long
    ) {
        val pendingId = pendingConfirmRideId
        if (pendingId != null &&
            pendingConfirmPlatform == platform &&
            nowMillis - pendingConfirmAtMillis <= 12_000L &&
            OfferUiMatcher.isPostAcceptNavigationScreen(snapshot)
        ) {
            val note = "Auto-accepted (Verified late) • $pendingConfirmReason"
            pendingConfirmRideId = null
            pendingConfirmPlatform = null
            activeAcceptedRideId = pendingId
            activeAcceptedPlatform = platform
            activeAcceptedAtMillis = nowMillis
            ioScope.launch {
                app.container.rideRepository.updateRideStatus(pendingId, RideStatus.ACCEPTED, note)
            }
            return
        }

        val rideId = activeAcceptedRideId ?: return
        if (activeAcceptedPlatform != platform) return

        if (OfferUiMatcher.isTripCancelledText(snapshot) && nowMillis - activeAcceptedAtMillis > 3_000L) {
            activeAcceptedRideId = null
            activeAcceptedPlatform = null
            ioScope.launch {
                app.container.rideRepository.updateRideStatus(rideId, RideStatus.CANCELLED)
            }
            return
        }

        if (OfferUiMatcher.isTripCompletedText(snapshot) && nowMillis - activeAcceptedAtMillis > 25_000L) {
            activeAcceptedRideId = null
            activeAcceptedPlatform = null
            ioScope.launch {
                app.container.rideRepository.updateRideStatus(rideId, RideStatus.COMPLETED)
            }
        }
    }

    private class FastWindowScan {
        val textOut = StringBuilder()
        var sliderNode: AccessibilityNodeInfo? = null
        var clickableAcceptNode: AccessibilityNodeInfo? = null
        var fallbackAcceptNode: AccessibilityNodeInfo? = null

        val snapshot: String
            get() = textOut.toString().trim()

        fun bestAcceptNode(): AccessibilityNodeInfo? = clickableAcceptNode ?: fallbackAcceptNode
    }

    private fun scanWindowFast(root: AccessibilityNodeInfo): FastWindowScan {
        val scan = FastWindowScan()
        scanRecursive(root, depth = 0, remainingNodes = intArrayOf(MAX_NODES_TO_READ), scan = scan)
        return scan
    }

    private fun scanRecursive(
        node: AccessibilityNodeInfo,
        depth: Int,
        remainingNodes: IntArray,
        scan: FastWindowScan
    ) {
        if (depth > MAX_TREE_DEPTH || remainingNodes[0] <= 0) return
        remainingNodes[0]--

        val rawText = node.text?.toString()?.trim()
        val rawDesc = if (rawText.isNullOrEmpty()) node.contentDescription?.toString()?.trim() else null
        val hasTextOrDesc = !rawText.isNullOrEmpty() || !rawDesc.isNullOrEmpty()
        if (!rawText.isNullOrEmpty()) {
            scan.textOut.append(rawText).append(' ')
        } else if (!rawDesc.isNullOrEmpty()) {
            scan.textOut.append(rawDesc).append(' ')
        }

        // Skip expensive Binder IPC calls (isVisibleToUser, viewIdResourceName) on empty non-clickable containers
        val clickable = node.isClickable
        if ((hasTextOrDesc || clickable) && node.isVisibleToUser) {
            val label = rawText ?: rawDesc
            val viewId = node.viewIdResourceName
            if (scan.sliderNode == null && OfferUiMatcher.isSwipeSlider(label, viewId)) {
                scan.sliderNode = node
            } else if (OfferUiMatcher.isAcceptButton(label, viewId)) {
                if (clickable && node.isEnabled) {
                    if (scan.clickableAcceptNode == null) {
                        scan.clickableAcceptNode = node
                    }
                } else if (clickable) {
                    // Prefer clickable button even while disabled/locked over unclickable wrapper
                    scan.fallbackAcceptNode = node
                } else if (scan.fallbackAcceptNode == null) {
                    scan.fallbackAcceptNode = node
                }
            }
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (remainingNodes[0] <= 0) break
            val child = node.getChild(i) ?: continue
            scanRecursive(child, depth + 1, remainingNodes, scan)
        }
    }

    private fun resolveButtonTarget(candidate: AccessibilityNodeInfo): ButtonTarget? {
        val maxButtonHeightPx = (resources.displayMetrics.density * 150f).toInt().coerceAtLeast(210)
        var target: AccessibilityNodeInfo = candidate
        if (!candidate.isClickable) {
            var parent: AccessibilityNodeInfo? = candidate.parent
            var hops = 0
            while (parent != null && hops < 4) {
                val parentBounds = Rect()
                parent.getBoundsInScreen(parentBounds)
                if (parent.isClickable && parentBounds.height() in 24..maxButtonHeightPx) {
                    target = parent
                    break
                }
                parent = parent.parent
                hops++
            }
        }
        val bounds = Rect()
        target.getBoundsInScreen(bounds)
        if (bounds.width() < 24 || bounds.height() < 24 || bounds.height() > maxButtonHeightPx * 2) {
            candidate.getBoundsInScreen(bounds)
        }
        if (bounds.width() < 24 || bounds.height() < 24) return null
        return ButtonTarget(node = target, candidate = candidate, bounds = bounds)
    }

    private fun resolveSliderBounds(sliderNode: AccessibilityNodeInfo): Rect? {
        val trackBounds = Rect()
        sliderNode.getBoundsInScreen(trackBounds)

        val maxSliderHeightPx = (resources.displayMetrics.density * 150f).toInt().coerceAtLeast(210)
        var parent: AccessibilityNodeInfo? = sliderNode.parent
        var hops = 0
        while (parent != null && hops < 5) {
            val parentBounds = Rect()
            parent.getBoundsInScreen(parentBounds)
            if (parentBounds.width() > trackBounds.width() && parentBounds.height() in 40..maxSliderHeightPx) {
                trackBounds.set(parentBounds)
            }
            parent = parent.parent
            hops++
        }
        return if (trackBounds.width() >= 140 && trackBounds.height() > 0) trackBounds else null
    }

    private fun findAcceptButtonTarget(root: AccessibilityNodeInfo): ButtonTarget? {
        val scan = FastWindowScan()
        // Reuses clickable-first preference across tree
        findAcceptOnlyRecursive(root, 0, intArrayOf(MAX_NODES_TO_READ), scan)
        val candidate = scan.bestAcceptNode() ?: return null
        return resolveButtonTarget(candidate)
    }

    private fun findAcceptOnlyRecursive(
        node: AccessibilityNodeInfo,
        depth: Int,
        remainingNodes: IntArray,
        scan: FastWindowScan
    ) {
        if (depth > MAX_TREE_DEPTH || remainingNodes[0] <= 0 || scan.clickableAcceptNode != null) return
        remainingNodes[0]--

        if (node.isVisibleToUser) {
            val label = node.text?.toString()?.trim() ?: node.contentDescription?.toString()?.trim()
            if (OfferUiMatcher.isAcceptButton(label, node.viewIdResourceName)) {
                if (node.isClickable && node.isEnabled) {
                    scan.clickableAcceptNode = node
                    return
                } else if (scan.fallbackAcceptNode == null) {
                    scan.fallbackAcceptNode = node
                }
            }
        }
        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (remainingNodes[0] <= 0 || scan.clickableAcceptNode != null) break
            val child = node.getChild(i) ?: continue
            findAcceptOnlyRecursive(child, depth + 1, remainingNodes, scan)
        }
    }

    private fun findSliderTrackBounds(root: AccessibilityNodeInfo): Rect? {
        val sliderNode = findMatchingNode(
            node = root,
            depth = 0,
            remainingNodes = intArrayOf(MAX_NODES_TO_READ),
            swipeOnly = true
        ) ?: return null
        return resolveSliderBounds(sliderNode)
    }

    private fun queueTapNonBlocking(
        x: Float,
        y: Float,
        microMove: Boolean = false
    ): CompletableDeferred<Boolean>? {
        if (x <= 0f || y <= 0f) return null
        val duration = if (microMove) 65L else TAP_DURATION_MS
        val request = GestureRequest.tap(x, y, duration, microMove, "OfferTap")
        return queueRequestViaTouchManager(request)
    }

    private fun queueHorizontalSwipeNonBlocking(bounds: Rect, durationMs: Long): CompletableDeferred<Boolean>? {
        val minEdgeSafeX = if (bounds.left < 40) 72f else bounds.left.toFloat()
        val startX = (bounds.left + (bounds.height() * 0.6f).coerceAtLeast(36f)).coerceAtLeast(minEdgeSafeX)
        val endX = bounds.right - 6f
        if (endX <= startX + 60f) return null
        val centerY = bounds.exactCenterY()

        val request = GestureRequest.swipe(startX, centerY, endX, centerY, durationMs, "OfferSwipe")
        return queueRequestViaTouchManager(request)
    }

    private fun queueRequestViaTouchManager(request: GestureRequest): CompletableDeferred<Boolean> {
        touchManager.attachAccessibilityService(this)
        val deferred = CompletableDeferred<Boolean>()
        touchManager.execute(
            applicationContext,
            request,
            TouchInteractionBackend.ACCESSIBILITY_DISPATCH_GESTURE,
            object : TouchExecutionCallback {
                override fun onCompleted(result: TouchExecutionResult) {
                    deferred.complete(result.isConfirmedByApi)
                }

                override fun onError(errorResult: TouchExecutionResult) {
                    deferred.complete(false)
                }
            }
        )
        return deferred
    }

    private suspend fun dispatchTapAt(x: Float, y: Float, microMove: Boolean = false): Boolean {
        val deferred = queueTapNonBlocking(x, y, microMove) ?: return false
        val result = withTimeoutOrNull(1_500L) { deferred.await() }
        if (result == null) {
            touchManager.cancelActiveGesture("Tap wait timed out")
            return false
        }
        return result
    }

    private suspend fun dispatchHorizontalSwipe(bounds: Rect, durationMs: Long): Boolean {
        val deferred = queueHorizontalSwipeNonBlocking(bounds, durationMs) ?: return false
        val result = withTimeoutOrNull(1_500L) { deferred.await() }
        if (result == null) {
            touchManager.cancelActiveGesture("Swipe wait timed out")
            return false
        }
        return result
    }

    private fun dumpTree(
        node: AccessibilityNodeInfo,
        depth: Int = 0,
        budget: IntArray = intArrayOf(800)
    ) {
        if (budget[0]-- <= 0 || depth > MAX_TREE_DEPTH) return
        val r = Rect()
        node.getBoundsInScreen(r)
        Log.d(
            DUMP_TAG,
            "${"  ".repeat(depth)}${node.className} id=${node.viewIdResourceName} " +
                "t=${node.text} d=${node.contentDescription} click=${node.isClickable} vis=${node.isVisibleToUser} $r"
        )
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { dumpTree(it, depth + 1, budget) }
        }
    }

    private fun findMatchingNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        remainingNodes: IntArray,
        swipeOnly: Boolean
    ): AccessibilityNodeInfo? {
        if (depth > MAX_TREE_DEPTH || remainingNodes[0] <= 0) return null
        remainingNodes[0]--

        val label = node.text?.toString() ?: node.contentDescription?.toString()
        val viewId = node.viewIdResourceName

        val matched = if (swipeOnly) {
            OfferUiMatcher.isSwipeSlider(label, viewId)
        } else {
            OfferUiMatcher.isAcceptButton(label, viewId)
        }
        if (matched && node.isVisibleToUser) {
            return node
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (remainingNodes[0] <= 0) break
            val child = node.getChild(i) ?: continue
            val match = findMatchingNode(child, depth + 1, remainingNodes, swipeOnly)
            if (match != null) return match
        }
        return null
    }

    private fun collectNodeText(
        node: AccessibilityNodeInfo,
        out: StringBuilder,
        depth: Int,
        remainingNodes: IntArray
    ) {
        if (depth > MAX_TREE_DEPTH || remainingNodes[0] <= 0) return
        remainingNodes[0]--

        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty()) {
            out.append(text).append(' ')
        } else {
            val contentDesc = node.contentDescription?.toString()?.trim()
            if (!contentDesc.isNullOrEmpty()) {
                out.append(contentDesc).append(' ')
            }
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (remainingNodes[0] <= 0) break
            val child = node.getChild(i) ?: continue
            collectNodeText(child, out, depth + 1, remainingNodes)
        }
    }

    companion object {
        private const val TAG = "RideAccessibilitySvc"
        private const val DUMP_TAG = "RPDump"
        private const val DEBUG_TRACE_FILE = "last_offer_debug.txt"
        private const val MAX_TRACE_BYTES = 64_000
        private const val SIMULATOR_PACKAGE = "com.ridepilot.simulator"
        private const val CONTENT_EVENT_COOLDOWN_MILLIS = 10L
        private const val SAME_CARD_COOLDOWN_MILLIS = 10_000L
        private const val AUTO_ACCEPT_COOLDOWN_MILLIS = 1_500L
        private const val TAP_DURATION_MS = 45L
        private const val AFTER_ACTION_MS = 350L
        private const val ACCEPT_BUDGET_MS = 7_000L
        private const val MAX_ATTEMPTS = 4
        private const val MAX_TREE_DEPTH = 60
        private const val MAX_NODES_TO_READ = 1500
        private val COUNTDOWN_BUTTON_REGEX = Regex("""^(?:accept|confirm)\s+in\s+\d+$""", RegexOption.IGNORE_CASE)
    }
}
