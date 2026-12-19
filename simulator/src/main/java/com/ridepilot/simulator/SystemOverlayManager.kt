package com.ridepilot.simulator

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewPropertyAnimator
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb

class SystemOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var timerRunnable: Runnable? = null
    private var dismissRunnable: Runnable? = null
    private var activeAnimator: ViewPropertyAnimator? = null
    private var lastTouchProbeLine: String = "No touch event (ACTION_CLICK)"

    fun dismiss() {
        timerRunnable?.let { mainHandler.removeCallbacks(it) }
        timerRunnable = null
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
        activeAnimator?.cancel()
        activeAnimator = null

        val view = currentView ?: return
        currentView = null
        view.visibility = View.GONE
        mainHandler.post {
            runCatching { windowManager.removeViewImmediate(view) }
        }
    }

    private fun transitionOverlayToAccepted(
        rootContainer: View,
        offerPanel: View,
        acceptedPanel: View,
        acceptedInfoView: TextView,
        methodDetail: String
    ) {
        timerRunnable?.let { mainHandler.removeCallbacks(it) }
        timerRunnable = null
        activeAnimator?.cancel()
        activeAnimator = null

        rootContainer.post {
            if (currentView !== rootContainer) return@post
            offerPanel.visibility = View.GONE
            acceptedInfoView.text = methodDetail
            acceptedPanel.visibility = View.VISIBLE

            val pendingDismiss = Runnable { dismiss() }
            dismissRunnable = pendingDismiss
            mainHandler.postDelayed(pendingDismiss, 1200L)
        }
    }

    @SuppressLint("SetTextI18n", "ClickableViewAccessibility")
    fun showOfferOverlay(
        config: SimScenarioConfig,
        launchedAtMs: Long,
        onAttemptHint: (String) -> Unit,
        onAccepted: (method: String) -> Unit,
        onDeclined: () -> Unit,
        onExpired: () -> Unit
    ) {
        dismiss()

        lastTouchProbeLine = "No touch event (ACTION_CLICK)"
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val accentInt = config.platform.accentColor.toArgb()
        val fareDisplay = formatSimDigits(config.fareRupees().toString(), config.useDevanagariDigits)
        val pickupDisplay = formatSimDigits(config.pickupKm().toString(), config.useDevanagariDigits)
        val tripDisplay = formatSimDigits(config.tripKm().toString(), config.useDevanagariDigits)
        val durationDisplay = formatSimDigits(config.durationMin().toString(), config.useDevanagariDigits)

        val rootContainer = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#88000000"))
            setPadding(dp(18), dp(24), dp(18), dp(24))
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(20).toFloat()
                setStroke(dp(2), accentInt)
            }
            setPadding(dp(18), dp(18), dp(18), dp(18))
            elevation = dp(12).toFloat()
        }

        // Pre-built post-accept panel (swapped via visibility instead of removeAllViews to prevent ViewGroup dispatchDraw NPE)
        val acceptedPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val acceptedBadge = TextView(context).apply {
            text = "${config.platform.displayName} • [SIM:${config.platform.name}]"
            setTextColor(Color.parseColor("#475569"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        val acceptedTitle = TextView(context).apply {
            text = "Head to Pickup • Enter OTP"
            setTextColor(Color.parseColor("#15803D"))
            setTypeface(null, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(0, dp(6), 0, dp(4))
        }
        val acceptedInfoView = TextView(context).apply {
            setTextColor(Color.parseColor("#334155"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        acceptedPanel.addView(acceptedBadge)
        acceptedPanel.addView(acceptedTitle)
        acceptedPanel.addView(acceptedInfoView)

        // Pre-built offer panel
        val offerPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headerBadge = TextView(context).apply {
            text = "${config.platform.displayName} • [SIM:${config.platform.name}]"
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            background = GradientDrawable().apply {
                setColor(accentInt)
                cornerRadius = dp(10).toFloat()
            }
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }

        val titleView = TextView(context).apply {
            text = "${config.platform.offerTitle} (Overlay)"
            setTextColor(Color.parseColor("#0F172A"))
            setTypeface(null, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(0, dp(10), 0, dp(4))
        }

        val fareView = TextView(context).apply {
            text = if (config.useDevanagariDigits) {
                "भाडे ₹$fareDisplay • Pickup $pickupDisplay km • Drop $tripDisplay km • $durationDisplay min"
            } else {
                "Fare ₹$fareDisplay • Pickup $pickupDisplay km away • Drop $tripDisplay km • $durationDisplay min"
            }
            setTextColor(Color.parseColor("#047857"))
            setTypeface(null, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(0, dp(4), 0, dp(4))
        }

        val routeView = TextView(context).apply {
            text = config.platform.routeHint
            setTextColor(Color.parseColor("#475569"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(2), 0, dp(6))
        }

        offerPanel.addView(headerBadge, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        offerPanel.addView(titleView)
        offerPanel.addView(fareView)
        offerPanel.addView(routeView)

        if (config.includePromoClutter) {
            val promoView = TextView(context).apply {
                text = "Complete 10 rides for ₹300 bonus • Documents & KYC verified"
                setTextColor(Color.parseColor("#64748B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(2), 0, dp(6))
            }
            offerPanel.addView(promoView)
        }

        var remaining = config.countdownSec()
        val timerView = TextView(context).apply {
            text = if (config.includeLiveTimer) "Expires in ${remaining}s" else "Manual offer • Tap or swipe to respond"
            setTextColor(Color.parseColor("#B45309"))
            setTypeface(null, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(2), 0, dp(8))
        }
        offerPanel.addView(timerView)

        val feedbackView = TextView(context).apply {
            text = "Waiting for RidePilot Accessibility…"
            setTextColor(Color.parseColor("#334155"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            setPadding(0, dp(6), 0, dp(2))
        }

        var responded = false

        when (config.gestureStyle) {
            GestureStyle.SWIPE_SLIDER_NORMAL,
            GestureStyle.SWIPE_SLIDER_SLOW -> {
                val minMs = if (config.gestureStyle == GestureStyle.SWIPE_SLIDER_SLOW) 400L else 120L
                val sliderView = buildNativeSwipeSlider(
                    accentInt = accentInt,
                    minDurationMs = minMs,
                    density = density,
                    onFeedback = { msg ->
                        feedbackView.text = msg
                        onAttemptHint(msg)
                    },
                    onSwiped = { msg ->
                        if (responded) return@buildNativeSwipeSlider
                        responded = true
                        val fullMsg = "$msg\n$lastTouchProbeLine"
                        transitionOverlayToAccepted(rootContainer, offerPanel, acceptedPanel, acceptedInfoView, fullMsg)
                        onAccepted(fullMsg)
                    }
                )
                offerPanel.addView(sliderView, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(56)
                ))
            }

            else -> {
                if (config.gestureStyle == GestureStyle.DECLINE_TRAP_AND_ACCEPT) {
                    val trapHint = TextView(context).apply {
                        text = "Acceptance Rate: 92% • Bonus Active"
                        setTextColor(Color.parseColor("#475569"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(0, 0, 0, dp(8))
                    }
                    offerPanel.addView(trapHint)

                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    val declineBtn = Button(context).apply {
                        id = R.id.btn_decline
                        text = "Decline"
                        setTextColor(Color.WHITE)
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#DC2626"))
                            cornerRadius = dp(12).toFloat()
                        }
                        setOnClickListener {
                            if (responded) return@setOnClickListener
                            responded = true
                            dismiss()
                            onDeclined()
                        }
                    }
                    val acceptBtn = Button(context).apply {
                        id = R.id.btn_accept
                        text = "Accept"
                        setTextColor(Color.WHITE)
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#16A34A"))
                            cornerRadius = dp(12).toFloat()
                        }
                        setOnTouchListener { _, e ->
                            logTouchProbe("DeclineTrapAccept", e)
                            false
                        }
                        setOnClickListener {
                            if (responded) return@setOnClickListener
                            responded = true
                            val elapsed = SystemClock.elapsedRealtime() - launchedAtMs
                            val msg = "Native Button Click in ${elapsed}ms\n$lastTouchProbeLine"
                            transitionOverlayToAccepted(rootContainer, offerPanel, acceptedPanel, acceptedInfoView, msg)
                            onAccepted(msg)
                        }
                    }
                    row.addView(declineBtn, LinearLayout.LayoutParams(0, dp(52), 1f).apply {
                        marginEnd = dp(8)
                    })
                    row.addView(acceptBtn, LinearLayout.LayoutParams(0, dp(52), 1f))
                    offerPanel.addView(row)
                } else if (config.gestureStyle == GestureStyle.NESTED_CLICK_TEXT) {
                    val container = FrameLayout(context).apply {
                        isClickable = true
                        isFocusable = true
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#16A34A"))
                            cornerRadius = dp(12).toFloat()
                        }
                        setOnClickListener {
                            if (responded) return@setOnClickListener
                            responded = true
                            val elapsed = SystemClock.elapsedRealtime() - launchedAtMs
                            val msg = "Nested Non-Clickable Text -> Parent Click in ${elapsed}ms"
                            transitionOverlayToAccepted(rootContainer, offerPanel, acceptedPanel, acceptedInfoView, msg)
                            onAccepted(msg)
                        }
                    }
                    val innerText = TextView(context).apply {
                        isClickable = false
                        text = "Tap to Accept"
                        gravity = Gravity.CENTER
                        setTextColor(Color.WHITE)
                        setTypeface(null, Typeface.BOLD)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    }
                    container.addView(innerText, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    ))
                    offerPanel.addView(container, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(52)
                    ))
                } else {
                    val acceptLabel = when {
                        config.useDevanagariDigits -> "स्वीकार"
                        config.gestureStyle == GestureStyle.FARE_BUTTON -> "Accept ₹$fareDisplay"
                        else -> "Accept"
                    }
                    val acceptBtn = Button(context).apply {
                        id = R.id.btn_accept
                        text = acceptLabel
                        setTextColor(Color.WHITE)
                        setTypeface(null, Typeface.BOLD)
                        background = GradientDrawable().apply {
                            setColor(Color.parseColor("#16A34A"))
                            cornerRadius = dp(12).toFloat()
                        }
                        setOnTouchListener { _, e ->
                            logTouchProbe("SingleAccept", e)
                            false
                        }
                        setOnClickListener {
                            if (responded) return@setOnClickListener
                            responded = true
                            val elapsed = SystemClock.elapsedRealtime() - launchedAtMs
                            val msg = "Native Button '$acceptLabel' in ${elapsed}ms\n$lastTouchProbeLine"
                            transitionOverlayToAccepted(rootContainer, offerPanel, acceptedPanel, acceptedInfoView, msg)
                            onAccepted(msg)
                        }
                    }
                    offerPanel.addView(acceptBtn, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(52)
                    ))
                }
            }
        }

        offerPanel.addView(feedbackView)

        val closeBtn = TextView(context).apply {
            text = "Close Overlay"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(10), 0, dp(4))
            setOnClickListener {
                if (responded) return@setOnClickListener
                responded = true
                dismiss()
                onDeclined()
            }
        }
        offerPanel.addView(closeBtn)

        card.addView(offerPanel)
        card.addView(acceptedPanel)

        val cardParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )
        rootContainer.addView(card, cardParams)

        val windowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )

        currentView = rootContainer
        windowManager.addView(rootContainer, windowParams)

        if (config.includeLiveTimer) {
            val tick = object : Runnable {
                override fun run() {
                    if (currentView !== rootContainer || responded) return
                    remaining -= 1
                    if (remaining <= 0) {
                        responded = true
                        dismiss()
                        onExpired()
                    } else {
                        timerView.text = "Expires in ${remaining}s"
                        mainHandler.postDelayed(this, 1000L)
                    }
                }
            }
            timerRunnable = tick
            mainHandler.postDelayed(tick, 1000L)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildNativeSwipeSlider(
        accentInt: Int,
        minDurationMs: Long,
        density: Float,
        onFeedback: (String) -> Unit,
        onSwiped: (String) -> Unit
    ): View {
        fun dp(v: Int): Int = (v * density).toInt()

        val track = FrameLayout(context).apply {
            id = R.id.swipe_accept
            contentDescription = "Slide to Accept"
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DCFCE7"))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(2), Color.parseColor("#16A34A"))
            }
        }

        val label = TextView(context).apply {
            text = if (minDurationMs >= 400L) "Slide Slowly to Accept (≥400ms)" else "Slide to Accept"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#166534"))
            setTypeface(null, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        track.addView(label, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val thumbSize = dp(48)
        val thumb = TextView(context).apply {
            text = "➜"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            background = GradientDrawable().apply {
                setColor(accentInt)
                cornerRadius = dp(24).toFloat()
            }
        }
        val thumbParams = FrameLayout.LayoutParams(thumbSize, thumbSize, Gravity.CENTER_VERTICAL or Gravity.START).apply {
            marginStart = dp(4)
        }
        track.addView(thumb, thumbParams)

        var downX = 0f
        var downTime = 0L
        var maxOffset = 1f
        var validStart = false

        track.setOnTouchListener { v, event ->
            logTouchProbe("OverlaySlider", event)
            maxOffset = (v.width - thumbSize - dp(8)).coerceAtLeast(1).toFloat()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activeAnimator?.cancel()
                    downX = event.x
                    downTime = SystemClock.elapsedRealtime()
                    validStart = downX <= v.width * 0.48f
                    if (!validStart) {
                        onFeedback("Tap/start outside thumb ignored")
                    }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (validStart) {
                        val delta = (event.x - downX).coerceIn(0f, maxOffset)
                        thumb.translationX = delta
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val elapsed = (SystemClock.elapsedRealtime() - downTime).coerceAtLeast(1L)
                    val progress = (thumb.translationX / maxOffset).coerceIn(0f, 1f)
                    if (validStart && progress >= 0.72f && elapsed >= minDurationMs) {
                        onSwiped("Native Overlay Swipe ${(progress * 100).toInt()}% in ${elapsed}ms")
                    } else {
                        val reason = when {
                            !validStart -> "Did not start at thumb"
                            progress < 0.72f -> "Short swipe ${(progress * 100).toInt()}% (<72%)"
                            else -> "Too fast (${elapsed}ms < ${minDurationMs}ms) — waiting for retry"
                        }
                        onFeedback(reason)
                        activeAnimator = thumb.animate().translationX(0f).setDuration(150L).also { it.start() }
                    }
                    true
                }

                else -> false
            }
        }

        return track
    }

    private fun logTouchProbe(tagName: String, e: MotionEvent) {
        val masked = e.actionMasked
        if (masked == MotionEvent.ACTION_MOVE) return
        val line = "Probe[$tagName] act=$masked flags=0x${Integer.toHexString(e.flags)} src=0x${Integer.toHexString(e.source)} " +
            "dev=${e.deviceId} tool=${e.getToolType(0)} p=${e.pressure} size=${e.size} " +
            "obscured=${(e.flags and MotionEvent.FLAG_WINDOW_IS_OBSCURED) != 0}"
        if (masked == MotionEvent.ACTION_DOWN || lastTouchProbeLine.startsWith("No touch")) {
            lastTouchProbeLine = line
        }
        Log.i("TouchProbe", line)
    }
}
