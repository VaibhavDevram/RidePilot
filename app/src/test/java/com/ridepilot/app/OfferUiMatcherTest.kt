package com.ridepilot.app

import com.ridepilot.app.domain.filter.OfferUiMatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfferUiMatcherTest {

    @Test
    fun matchesAcceptButtonsIncludingCountdownsHindiAndViewIds() {
        assertTrue(OfferUiMatcher.isAcceptButton("Accept", null))
        assertTrue(OfferUiMatcher.isAcceptButton("ACCEPT IN 1", "com.olacabs.oladriver:id/btn_accept"))
        assertFalse(OfferUiMatcher.isAcceptButton(null, "com.olacabs.oladriver:id/btn_accept_lyt"))
        assertFalse(OfferUiMatcher.isAcceptButton(null, "com.olacabs.oladriver:id/progress_timer_accept_btn"))
        assertTrue(OfferUiMatcher.isAcceptButton("Accept (12s)", null))
        assertTrue(OfferUiMatcher.isAcceptButton("Accept ₹87", null))
        assertTrue(OfferUiMatcher.isAcceptButton("Accept Order • ₹85", null))
        assertTrue(OfferUiMatcher.isAcceptButton("Accept passenger", null))
        assertTrue(OfferUiMatcher.isAcceptButton("स्वीकार करें", null))
        assertTrue(OfferUiMatcher.isAcceptButton(null, "com.rapido.rider:id/btn_accept_order"))
        assertTrue(OfferUiMatcher.isAcceptButton("", "com.ubercab.driver:id/accept_button"))
    }

    @Test
    fun neverMatchesDeclineSkipOrCancelControls() {
        assertFalse(OfferUiMatcher.isAcceptButton("Decline", null))
        assertFalse(OfferUiMatcher.isAcceptButton("Skip Ride", null))
        assertFalse(OfferUiMatcher.isAcceptButton("Cancel Order", null))
        assertFalse(OfferUiMatcher.isAcceptButton("Accept?", "com.ola.driver:id/btn_decline"))
        assertFalse(OfferUiMatcher.isAcceptButton("Auto-Accept ON", null))
        assertFalse(OfferUiMatcher.isAcceptButton("Accepted", null))
        assertFalse(OfferUiMatcher.isAcceptButton("Accept Rate 92%", null))
        assertFalse(OfferUiMatcher.isSwipeSlider("Swipe to go offline", null))
        assertFalse(OfferUiMatcher.isNotificationAcceptAction("Dismiss"))
        assertTrue(OfferUiMatcher.isPostAcceptNavigationScreen("Navigate to pickup • Enter OTP 4812"))
        assertTrue(OfferUiMatcher.isIdleOrExpiredScreen("Live 1 Available 0 OFF DUTY ON DUTY GO TO Google Map"))
        assertFalse(OfferUiMatcher.isIdleOrExpiredScreen("ON DUTY • Head to pickup • Enter OTP 1234"))
    }

    @Test
    fun matchesSwipeSlidersAndNotificationActions() {
        assertTrue(OfferUiMatcher.isSwipeSlider("Swipe to Accept", null))
        assertTrue(OfferUiMatcher.isSwipeSlider("Swipe to Accept (≥400ms)", null))
        assertFalse(OfferUiMatcher.isAcceptButton("Swipe to Accept (≥400ms)", null))
        assertFalse(OfferUiMatcher.isAcceptButton("Slide to Accept", null))
        assertTrue(OfferUiMatcher.isSwipeSlider("Slide right to confirm", null))
        assertTrue(OfferUiMatcher.isSwipeSlider(null, "com.zomato.delivery:id/swipe_to_accept"))
        assertTrue(OfferUiMatcher.isNotificationAcceptAction("Accept Ride"))
        assertTrue(OfferUiMatcher.isNotificationAcceptAction("Confirm"))
    }
}
