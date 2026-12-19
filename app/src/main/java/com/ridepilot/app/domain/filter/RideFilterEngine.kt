package com.ridepilot.app.domain.filter

import com.ridepilot.app.domain.model.FilterRule
import com.ridepilot.app.domain.model.FilterVerdict
import com.ridepilot.app.domain.model.OfferEvaluation
import com.ridepilot.app.domain.model.ParsedOffer
import com.ridepilot.app.domain.model.SupportedPlatform
import java.util.Locale

/**
 * Evaluates a parsed ride/delivery offer against the driver's configured filter rules
 * and enabled platform list.
 */
object RideFilterEngine {

    fun evaluate(
        offer: ParsedOffer,
        rule: FilterRule,
        enabledPlatforms: Set<SupportedPlatform>
    ): OfferEvaluation {
        if (offer.platform !in enabledPlatforms) {
            return OfferEvaluation(
                offer = offer,
                verdict = FilterVerdict.PLATFORM_DISABLED,
                isMatch = false,
                reasonSummary = "${offer.platform.displayName} is disabled in your platforms"
            )
        }

        val fare = offer.fareRupees
        if (fare == null) {
            return OfferEvaluation(
                offer = offer,
                verdict = FilterVerdict.INSUFFICIENT_DATA,
                isMatch = false,
                reasonSummary = "Fare unknown — cannot auto-accept safely"
            )
        }

        if (fare < rule.minFareRupees) {
            return OfferEvaluation(
                offer = offer,
                verdict = FilterVerdict.LOW_FARE,
                isMatch = false,
                reasonSummary = "Fare ₹${formatNum(fare)} below min ₹${formatNum(rule.minFareRupees)}"
            )
        }

        val pickupKm = offer.pickupDistanceKm
        if (pickupKm != null && rule.maxPickupDistanceKm > 0.0 && pickupKm > rule.maxPickupDistanceKm) {
            return OfferEvaluation(
                offer = offer,
                verdict = FilterVerdict.PICKUP_TOO_FAR,
                isMatch = false,
                reasonSummary = "Pickup ${formatNum(pickupKm)} km exceeds max ${formatNum(rule.maxPickupDistanceKm)} km"
            )
        }

        val tripKm = offer.tripDistanceKm
        if (tripKm != null && rule.maxTripDistanceKm > 0.0 && tripKm > rule.maxTripDistanceKm) {
            return OfferEvaluation(
                offer = offer,
                verdict = FilterVerdict.TRIP_TOO_LONG,
                isMatch = false,
                reasonSummary = "Trip ${formatNum(tripKm)} km exceeds max ${formatNum(rule.maxTripDistanceKm)} km"
            )
        }

        val ratePerKm = offer.rupeesPerKm
        if (ratePerKm != null && rule.minRupeesPerKm > 0.0 && ratePerKm < rule.minRupeesPerKm) {
            return OfferEvaluation(
                offer = offer,
                verdict = FilterVerdict.LOW_RATE_PER_KM,
                isMatch = false,
                reasonSummary = "Rate ₹${formatNum(ratePerKm)}/km below min ₹${formatNum(rule.minRupeesPerKm)}/km"
            )
        }

        val cleanedAreas = rule.preferredAreas.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanedAreas.isNotEmpty()) {
            val searchable = listOf(
                offer.dropArea,
                offer.pickupArea,
                offer.rawTitle,
                offer.rawBody
            ).joinToString(" ").lowercase()
            val matchedArea = cleanedAreas.firstOrNull { area ->
                searchable.contains(area.lowercase())
            }
            if (matchedArea == null) {
                return OfferEvaluation(
                    offer = offer,
                    verdict = FilterVerdict.AREA_NOT_PREFERRED,
                    isMatch = false,
                    reasonSummary = "Area outside preferred zones (${cleanedAreas.joinToString(", ")})"
                )
            }
        }

        val rateText = ratePerKm?.let { " • ₹${formatNum(it)}/km" }.orEmpty()
        val distText = tripKm?.let { " • ${formatNum(it)} km" }.orEmpty()
        return OfferEvaluation(
            offer = offer,
            verdict = FilterVerdict.MATCH,
            isMatch = true,
            reasonSummary = "Good ride: ₹${formatNum(fare)}$distText$rateText"
        )
    }

    private fun formatNum(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", value)
        }
    }
}
