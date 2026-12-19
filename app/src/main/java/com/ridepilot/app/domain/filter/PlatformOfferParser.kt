package com.ridepilot.app.domain.filter

import com.ridepilot.app.domain.model.ParsedOffer
import com.ridepilot.app.domain.model.RideSource
import com.ridepilot.app.domain.model.SupportedPlatform

/**
 * Pure Kotlin parser that extracts fare, pickup distance, trip distance, and duration
 * from ride-hailing and delivery partner notifications or accessibility text snapshots.
 */
object PlatformOfferParser {

    private val promoIgnoreKeywords = listOf(
        "weekly payout",
        "payout credited",
        "bonus unlocked",
        "complete 10",
        "refer a friend",
        "training",
        "kyc",
        "document",
        "rating updated",
        "settled to bank",
        "incentive scheme"
    )

    private val offerHintKeywords = listOf(
        "ride",
        "trip",
        "order",
        "pickup",
        "drop",
        "delivery",
        "request",
        "accept",
        "away",
        "km",
        "est",
        "earn",
        "fare",
        "payout",
        "customer",
        "restaurant",
        "swipe",
        "slide",
        "कमाई",
        "भाडे",
        "राइड",
        "ऑर्डर"
    )

    private val rupeeRegex = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9]+(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val keywordFareRegex = Regex(
        """(?:fare|earn|payout|est\.?|estimated|total|price|pay)\s*[:\-]?\s*([0-9]+(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?)\b""",
        RegexOption.IGNORE_CASE
    )

    private val pickupDistanceRegex = Regex(
        """(?:pickup|pick\s*up|away|from\s*you)\s*[:\-]?\s*([0-9]+(?:\.[0-9]+)?)\s*(km|m|kms)\b|([0-9]+(?:\.[0-9]+)?)\s*(km|m|kms)\s*(?:away|to\s*pickup)""",
        RegexOption.IGNORE_CASE
    )

    private val tripDistanceRegex = Regex(
        """(?:drop|trip|ride|distance|total|delivery)\s*[:\-]?\s*([0-9]+(?:\.[0-9]+)?)\s*(km|m|kms)\b""",
        RegexOption.IGNORE_CASE
    )

    private val genericDistanceRegex = Regex(
        """([0-9]+(?:\.[0-9]+)?)\s*(km|m|kms)\b""",
        RegexOption.IGNORE_CASE
    )

    private val durationRegex = Regex(
        """([0-9]+)\s*(?:min|mins|minute|minutes)\b""",
        RegexOption.IGNORE_CASE
    )

    private val devanagariDigits = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val idx = devanagariDigits.indexOf(ch)
            sb.append(if (idx >= 0) ('0' + idx) else ch)
        }
        return sb.toString()
    }

    fun parseFromPackage(
        packageName: String,
        title: String,
        body: String,
        source: RideSource,
        detectedAtMillis: Long = System.currentTimeMillis()
    ): ParsedOffer? {
        val platform = SupportedPlatform.fromPackageName(packageName) ?: return null
        return parse(
            platform = platform,
            title = title,
            body = body,
            source = source,
            detectedAtMillis = detectedAtMillis
        )
    }

    fun parse(
        platform: SupportedPlatform,
        title: String,
        body: String,
        source: RideSource,
        detectedAtMillis: Long = System.currentTimeMillis(),
        applyPromoFilter: Boolean = source != RideSource.ACCESSIBILITY
    ): ParsedOffer? {
        val rawCombined = listOf(title.trim(), body.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" • ")

        if (rawCombined.isBlank()) return null
        val combined = normalizeDigits(rawCombined)
        val lower = combined.lowercase()

        if (applyPromoFilter && promoIgnoreKeywords.any { lower.contains(it) }) {
            return null
        }

        val fare = extractFare(combined)
        val pickupKm = extractPickupDistanceKm(combined)
        val tripKm = extractTripDistanceKm(combined, pickupKm)
        val durationMin = extractDurationMinutes(combined)

        val hasOfferHint = offerHintKeywords.any { lower.contains(it) }
        if (fare == null && tripKm == null && !hasOfferHint) {
            return null
        }

        return ParsedOffer(
            platform = platform,
            fareRupees = fare,
            tripDistanceKm = tripKm,
            pickupDistanceKm = pickupKm,
            durationMinutes = durationMin,
            rawTitle = title.trim(),
            rawBody = body.trim(),
            source = source,
            detectedAtMillis = detectedAtMillis
        )
    }

    private fun extractFare(text: String): Double? {
        val currencyMatch = rupeeRegex.findAll(text)
            .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }
            .firstOrNull { it in 5.0..25000.0 }
        if (currencyMatch != null) return currencyMatch

        return keywordFareRegex.findAll(text)
            .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }
            .firstOrNull { it in 10.0..25000.0 }
    }

    private fun extractPickupDistanceKm(text: String): Double? {
        val match = pickupDistanceRegex.find(text) ?: return null
        val numStr = match.groupValues[1].ifEmpty { match.groupValues[3] }
        val unit = match.groupValues[2].ifEmpty { match.groupValues[4] }
        return convertToKm(numStr, unit)
    }

    private fun extractTripDistanceKm(text: String, pickupKm: Double?): Double? {
        val explicitTrip = tripDistanceRegex.find(text)
        if (explicitTrip != null) {
            return convertToKm(explicitTrip.groupValues[1], explicitTrip.groupValues[2])
        }

        val allDistances = genericDistanceRegex.findAll(text)
            .mapNotNull { convertToKm(it.groupValues[1], it.groupValues[2]) }
            .toList()

        if (allDistances.isEmpty()) return null
        if (pickupKm != null && allDistances.size >= 2) {
            return allDistances.firstOrNull { kotlin.math.abs(it - pickupKm) > 0.01 }
                ?: allDistances.last()
        }
        return if (pickupKm == null) allDistances.first() else null
    }

    private fun extractDurationMinutes(text: String): Int? {
        return durationRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun convertToKm(numberStr: String, unit: String): Double? {
        val value = numberStr.toDoubleOrNull() ?: return null
        return when (unit.lowercase()) {
            "km", "kms" -> value
            "m" -> value / 1000.0
            else -> null
        }
    }
}
