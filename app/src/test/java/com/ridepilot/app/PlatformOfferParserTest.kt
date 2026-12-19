package com.ridepilot.app

import com.ridepilot.app.domain.filter.PlatformOfferParser
import com.ridepilot.app.domain.model.RideSource
import com.ridepilot.app.domain.model.SupportedPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlatformOfferParserTest {

    @Test
    fun parsesUberOfferWithPickupAndTripDistance() {
        val offer = PlatformOfferParser.parseFromPackage(
            packageName = "com.ubercab.driver",
            title = "UberGo Request",
            body = "Est. ₹245 • Pickup 1.4 km away • Trip 11.2 km • 26 mins",
            source = RideSource.NOTIFICATION
        )

        assertNotNull(offer)
        assertEquals(SupportedPlatform.UBER, offer!!.platform)
        assertEquals(245.0, offer.fareRupees!!, 0.01)
        assertEquals(1.4, offer.pickupDistanceKm!!, 0.01)
        assertEquals(11.2, offer.tripDistanceKm!!, 0.01)
        assertEquals(26, offer.durationMinutes)
    }

    @Test
    fun parsesOlaAndRapidoOffersCorrectly() {
        val olaOffer = PlatformOfferParser.parseFromPackage(
            packageName = "com.olacabs.oladriver",
            title = "New Ola Auto Ride",
            body = "Fare Rs. 95 • 4.5 km • 14 min",
            source = RideSource.ACCESSIBILITY
        )
        assertNotNull(olaOffer)
        assertEquals(SupportedPlatform.OLA, olaOffer!!.platform)
        assertEquals(95.0, olaOffer.fareRupees!!, 0.01)
        assertEquals(4.5, olaOffer.tripDistanceKm!!, 0.01)

        val rapidoOffer = PlatformOfferParser.parseFromPackage(
            packageName = "com.rapido.rider",
            title = "Rapido Captain Order",
            body = "Earn ₹68 • Pickup 800 m • Drop 3.4 km",
            source = RideSource.NOTIFICATION
        )
        assertNotNull(rapidoOffer)
        assertEquals(SupportedPlatform.RAPIDO, rapidoOffer!!.platform)
        assertEquals(68.0, rapidoOffer.fareRupees!!, 0.01)
        assertEquals(0.8, rapidoOffer.pickupDistanceKm!!, 0.01)
        assertEquals(3.4, rapidoOffer.tripDistanceKm!!, 0.01)
    }

    @Test
    fun parsesDeliveryPartnerOffers() {
        val zomatoOffer = PlatformOfferParser.parseFromPackage(
            packageName = "com.zomato.delivery",
            title = "New Zomato Order",
            body = "Payout ₹55 • 3.2 km total • 18 mins",
            source = RideSource.NOTIFICATION
        )
        assertNotNull(zomatoOffer)
        assertEquals(SupportedPlatform.ZOMATO, zomatoOffer!!.platform)
        assertEquals(55.0, zomatoOffer.fareRupees!!, 0.01)
        assertEquals(3.2, zomatoOffer.tripDistanceKm!!, 0.01)

        val porterOffer = PlatformOfferParser.parseFromPackage(
            packageName = "com.theporter.android.driverapp",
            title = "Porter Trip Request",
            body = "INR 340 • Pickup 2.1 km • Trip 14 km",
            source = RideSource.NOTIFICATION
        )
        assertNotNull(porterOffer)
        assertEquals(SupportedPlatform.PORTER, porterOffer!!.platform)
        assertEquals(340.0, porterOffer.fareRupees!!, 0.01)
        assertEquals(2.1, porterOffer.pickupDistanceKm!!, 0.01)
        assertEquals(14.0, porterOffer.tripDistanceKm!!, 0.01)

        val instamartOffer = PlatformOfferParser.parseFromPackage(
            packageName = "in.swiggy.instamart.partner",
            title = "Instamart Order",
            body = "Earn ₹48 • Pickup 600 m • Drop 2.4 km",
            source = RideSource.NOTIFICATION
        )
        assertNotNull(instamartOffer)
        assertEquals(SupportedPlatform.INSTAMART, instamartOffer!!.platform)
        assertEquals(48.0, instamartOffer.fareRupees!!, 0.01)
        assertEquals(0.6, instamartOffer.pickupDistanceKm!!, 0.01)
        assertEquals(2.4, instamartOffer.tripDistanceKm!!, 0.01)

        val flipkartOffer = PlatformOfferParser.parseFromPackage(
            packageName = "com.flipkart.minutes.partner",
            title = "Flipkart Minutes",
            body = "Payout ₹52 • 2.8 km",
            source = RideSource.NOTIFICATION
        )
        assertNotNull(flipkartOffer)
        assertEquals(SupportedPlatform.FLIPKART_MINUTES, flipkartOffer!!.platform)
        assertEquals(52.0, flipkartOffer.fareRupees!!, 0.01)
    }

    @Test
    fun ignoresNonOfferPromotionalNotifications() {
        val promo = PlatformOfferParser.parseFromPackage(
            packageName = "in.swiggy.deliveryapp",
            title = "Weekly Payout Credited",
            body = "Your weekly payout of ₹4,250 has been settled to bank.",
            source = RideSource.NOTIFICATION
        )
        assertNull(promo)
    }

    @Test
    fun parsesKeywordFaresWithoutRupeeSymbolAndDevanagariDigits() {
        val noSymbol = PlatformOfferParser.parseFromPackage(
            packageName = "com.olacabs.olastars",
            title = "Ola Trip",
            body = "Payout: 165 • Pickup 1.2 kms • Drop 6.5 kms",
            source = RideSource.ACCESSIBILITY
        )
        assertNotNull(noSymbol)
        assertEquals(SupportedPlatform.OLA, noSymbol!!.platform)
        assertEquals(165.0, noSymbol.fareRupees!!, 0.01)
        assertEquals(1.2, noSymbol.pickupDistanceKm!!, 0.01)
        assertEquals(6.5, noSymbol.tripDistanceKm!!, 0.01)

        val hindiDigits = PlatformOfferParser.parseFromPackage(
            packageName = "com.rapido.rider",
            title = "नई राइड",
            body = "कमाई ₹१२५ • ४.५ km",
            source = RideSource.ACCESSIBILITY
        )
        assertNotNull(hindiDigits)
        assertEquals(125.0, hindiDigits!!.fareRupees!!, 0.01)
        assertEquals(4.5, hindiDigits.tripDistanceKm!!, 0.01)

        val accessibilityWithBanner = PlatformOfferParser.parseFromPackage(
            packageName = "com.olacabs.oladriver",
            title = "Ola",
            body = "Complete 10 rides bonus • Documents verified • New Trip ₹92 • 3.8 km • Accept",
            source = RideSource.ACCESSIBILITY
        )
        assertNotNull(accessibilityWithBanner)
        assertEquals(92.0, accessibilityWithBanner!!.fareRupees!!, 0.01)
    }
}
