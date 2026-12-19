package com.ridepilot.app

import com.ridepilot.app.domain.filter.RideFilterEngine
import com.ridepilot.app.domain.model.FilterRule
import com.ridepilot.app.domain.model.FilterVerdict
import com.ridepilot.app.domain.model.ParsedOffer
import com.ridepilot.app.domain.model.RideSource
import com.ridepilot.app.domain.model.SupportedPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RideFilterEngineTest {

    private val defaultRule = FilterRule(
        minFareRupees = 50.0,
        minRupeesPerKm = 12.0,
        maxPickupDistanceKm = 3.0,
        maxTripDistanceKm = 20.0
    )

    private val enabledAll = SupportedPlatform.entries.toSet()

    @Test
    fun matchesProfitableRide() {
        val offer = ParsedOffer(
            platform = SupportedPlatform.UBER,
            fareRupees = 180.0,
            tripDistanceKm = 10.0,
            pickupDistanceKm = 1.2,
            durationMinutes = 25,
            rawTitle = "Uber",
            rawBody = "₹180",
            source = RideSource.NOTIFICATION
        )

        val result = RideFilterEngine.evaluate(offer, defaultRule, enabledAll)
        assertTrue(result.isMatch)
        assertEquals(FilterVerdict.MATCH, result.verdict)
    }

    @Test
    fun rejectsLowFare() {
        val offer = ParsedOffer(
            platform = SupportedPlatform.RAPIDO,
            fareRupees = 32.0,
            tripDistanceKm = 2.0,
            pickupDistanceKm = 0.5,
            durationMinutes = 8,
            rawTitle = "Rapido",
            rawBody = "₹32",
            source = RideSource.NOTIFICATION
        )

        val result = RideFilterEngine.evaluate(offer, defaultRule, enabledAll)
        assertFalse(result.isMatch)
        assertEquals(FilterVerdict.LOW_FARE, result.verdict)
    }

    @Test
    fun rejectsLowRatePerKm() {
        val offer = ParsedOffer(
            platform = SupportedPlatform.OLA,
            fareRupees = 90.0,
            tripDistanceKm = 10.0,
            pickupDistanceKm = 1.0,
            durationMinutes = 24,
            rawTitle = "Ola",
            rawBody = "₹90",
            source = RideSource.NOTIFICATION
        )

        val result = RideFilterEngine.evaluate(offer, defaultRule, enabledAll)
        assertFalse(result.isMatch)
        assertEquals(FilterVerdict.LOW_RATE_PER_KM, result.verdict)
    }

    @Test
    fun rejectsFarPickup() {
        val offer = ParsedOffer(
            platform = SupportedPlatform.ZOMATO,
            fareRupees = 75.0,
            tripDistanceKm = 4.0,
            pickupDistanceKm = 4.5,
            durationMinutes = 20,
            rawTitle = "Zomato",
            rawBody = "₹75",
            source = RideSource.NOTIFICATION
        )

        val result = RideFilterEngine.evaluate(offer, defaultRule, enabledAll)
        assertFalse(result.isMatch)
        assertEquals(FilterVerdict.PICKUP_TOO_FAR, result.verdict)
    }

    @Test
    fun rejectsDisabledPlatform() {
        val offer = ParsedOffer(
            platform = SupportedPlatform.PORTER,
            fareRupees = 300.0,
            tripDistanceKm = 12.0,
            pickupDistanceKm = 1.0,
            durationMinutes = 30,
            rawTitle = "Porter",
            rawBody = "₹300",
            source = RideSource.NOTIFICATION
        )

        val result = RideFilterEngine.evaluate(
            offer,
            defaultRule,
            enabledPlatforms = setOf(SupportedPlatform.UBER, SupportedPlatform.OLA)
        )
        assertFalse(result.isMatch)
        assertEquals(FilterVerdict.PLATFORM_DISABLED, result.verdict)
    }

    @Test
    fun matchesPreferredAreasAndRejectsOutsideAreas() {
        val areaRule = defaultRule.copy(
            preferredAreas = listOf("Ambernath", "Ulhasnagar", "Kalyan")
        )

        val ambernathOffer = ParsedOffer(
            platform = SupportedPlatform.UBER,
            fareRupees = 210.0,
            tripDistanceKm = 10.0,
            pickupDistanceKm = 1.2,
            durationMinutes = 25,
            rawTitle = "Uber",
            rawBody = "₹210 • 10 km • Drop Ambernath East",
            source = RideSource.NOTIFICATION
        )
        val matchResult = RideFilterEngine.evaluate(ambernathOffer, areaRule, enabledAll)
        assertTrue(matchResult.isMatch)
        assertEquals(FilterVerdict.MATCH, matchResult.verdict)

        val outsideOffer = ambernathOffer.copy(
            rawBody = "₹210 • 10 km • Drop Panvel Station"
        )
        val rejectResult = RideFilterEngine.evaluate(outsideOffer, areaRule, enabledAll)
        assertFalse(rejectResult.isMatch)
        assertEquals(FilterVerdict.AREA_NOT_PREFERRED, rejectResult.verdict)
    }
}
