package com.ridepilot.app.domain.filter

/**
 * Pure Kotlin classifier for partner app UI buttons, sliders, and trip-lifecycle keywords.
 * Used by RideAccessibilityService and covered directly by unit tests.
 */
object OfferUiMatcher {

    private val acceptExactLabels = setOf(
        "accept",
        "confirm",
        "accept ride",
        "accept trip",
        "accept order",
        "accept task",
        "accept request",
        "accept booking",
        "confirm ride",
        "confirm order",
        "confirm booking",
        "take ride",
        "take order",
        "tap to accept",
        "ok accept",
        "i accept",
        "स्वीकार",
        "स्वीकार करें",
        "स्वीकारा"
    )

    private val acceptContainsKeywords = listOf(
        "accept ride",
        "accept trip",
        "accept order",
        "accept request",
        "accept task",
        "accept booking",
        "tap to accept",
        "click to accept",
        "accept now",
        "confirm order",
        "confirm ride",
        "confirm booking",
        "accept (",
        "accept •",
        "accept ₹",
        "स्वीकार"
    )

    private val acceptViewIdHints = listOf(
        "btn_accept",
        "accept_btn",
        "accept_button",
        "acceptride",
        "accept_ride",
        "acceptorder",
        "accept_order",
        "accept_trip",
        "accept_booking",
        "booking_accept",
        "button_accept",
        "tv_accept",
        "confirm_order",
        "confirm_ride",
        "confirm_booking"
    )

    private val swipeKeywords = listOf(
        "swipe to accept",
        "slide to accept",
        "swipe right",
        "slide right",
        "swipe to confirm",
        "slide to confirm",
        "drag to accept",
        "swipe accept",
        "slide accept"
    )

    private val swipeViewIdHints = listOf(
        "swipe_accept",
        "accept_slider",
        "slider_accept",
        "slide_to_accept",
        "swipe_to_accept",
        "swipe_btn",
        "swipe_button",
        "seekbar_accept",
        "slider_track"
    )

    private val rejectWordRegex = Regex(
        """\b(decline|reject|cancel|skip|dismiss|ignore|offline|pass|no thanks|deny|accepted|accepting|auto-accept|auto accept|acceptance|accept rate)\b"""
    )

    private val rejectIdHints = listOf(
        "btn_reject",
        "btn_decline",
        "btn_cancel",
        "cancel_btn",
        "reject_btn",
        "decline_btn",
        "decline",
        "reject",
        "dismiss",
        "skip",
        "progress_timer",
        "progressbar"
    )

    private val containerIdSuffixes = listOf(
        "_lyt",
        "_layout",
        "_container",
        "_wrapper",
        "_holder",
        "_root",
        "_timer",
        "_progress"
    )

    private val startsWithAccept = Regex("""^accept\b""")

    private val acceptedScreenHints = listOf(
        "navigate",
        "go to pickup",
        "head to pickup",
        "way to pickup",
        "pickup location",
        "start ride",
        "start trip",
        "start order",
        "enter otp",
        "share otp",
        "ask otp",
        "arrived",
        "reach pickup",
        "call customer",
        "call passenger",
        "pickup otp",
        "reached pickup",
        "ride confirmed",
        "booking confirmed",
        "trip started",
        "slide to start",
        "swipe to start"
    )

    private val idleOrExpiredHints = listOf(
        "off duty",
        "on duty",
        "offer expired",
        "ride expired",
        "booking expired",
        "no longer available",
        "accepted by another",
        "taken by another",
        "already taken",
        "finding rides",
        "looking for rides",
        "searching for rides",
        "waiting for orders",
        "go online",
        "online for orders"
    )

    private val completionKeywords = listOf(
        "trip completed",
        "ride completed",
        "order delivered",
        "delivered successfully",
        "collect cash",
        "ride ended",
        "rate your"
    )

    private val cancelKeywords = listOf(
        "ride cancelled",
        "trip cancelled",
        "order cancelled",
        "rider cancelled",
        "customer cancelled"
    )

    private fun norm(s: String?): String {
        return s.orEmpty().replace(Regex("\\s+"), " ").trim().lowercase()
    }

    fun isRejectedControl(label: String?, viewId: String?): Boolean {
        val text = norm(label)
        val id = norm(viewId)
        return (text.isNotEmpty() && rejectWordRegex.containsMatchIn(text)) ||
            (id.isNotEmpty() && rejectIdHints.any { id.contains(it) })
    }

    fun isAcceptButton(label: String?, viewId: String?): Boolean {
        if (isSwipeSlider(label, viewId)) return false
        val text = norm(label)
        val id = norm(viewId)
        if (id.isNotEmpty() && rejectIdHints.any { id.contains(it) }) return false

        if (text.isNotEmpty()) {
            if (text in acceptExactLabels) return true
            if (!rejectWordRegex.containsMatchIn(text)) {
                if (acceptContainsKeywords.any { text.contains(it) }) return true
                if (text.length <= 24 && startsWithAccept.containsMatchIn(text)) return true
            }
        }
        if (id.isNotEmpty() &&
            containerIdSuffixes.none { id.endsWith(it) } &&
            acceptViewIdHints.any { id.contains(it) }
        ) {
            return true
        }
        return false
    }

    fun isSwipeSlider(label: String?, viewId: String?): Boolean {
        val text = norm(label)
        val id = norm(viewId)
        if (id.isNotEmpty() && rejectIdHints.any { id.contains(it) }) return false

        if (text.isNotEmpty() && !rejectWordRegex.containsMatchIn(text) && swipeKeywords.any { text.contains(it) }) {
            return true
        }
        if (id.isNotEmpty() &&
            containerIdSuffixes.none { id.endsWith(it) } &&
            swipeViewIdHints.any { id.contains(it) }
        ) {
            return true
        }
        return false
    }

    fun isNotificationAcceptAction(actionTitle: String?): Boolean {
        val text = norm(actionTitle)
        if (text.isEmpty() || isRejectedControl(text, null)) return false
        return text == "accept" ||
            text == "confirm" ||
            text.contains("accept") ||
            text.contains("confirm") ||
            text == "take ride" ||
            text == "take order" ||
            text.contains("स्वीकार")
    }

    fun isPostAcceptNavigationScreen(snapshot: String): Boolean {
        val lower = snapshot.lowercase()
        return acceptedScreenHints.any { lower.contains(it) }
    }

    fun isIdleOrExpiredScreen(snapshot: String): Boolean {
        val lower = snapshot.lowercase()
        if (acceptedScreenHints.any { lower.contains(it) }) return false
        return idleOrExpiredHints.any { lower.contains(it) }
    }

    fun isTripCancelledText(snapshot: String): Boolean {
        val lower = snapshot.lowercase()
        return cancelKeywords.any { lower.contains(it) }
    }

    fun isTripCompletedText(snapshot: String): Boolean {
        val lower = snapshot.lowercase()
        return completionKeywords.any { lower.contains(it) }
    }
}
