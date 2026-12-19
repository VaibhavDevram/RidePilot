package com.ridepilot.simulator

import androidx.compose.ui.graphics.Color

enum class SimPlatform(
    val displayName: String,
    val offerTitle: String,
    val routeHint: String,
    val accentColor: Color
) {
    OLA(
        displayName = "Ola",
        offerTitle = "New Ride Request",
        routeHint = "MG Road Metro → Koramangala 4th Block",
        accentColor = Color(0xFF1E293B)
    ),
    RAPIDO(
        displayName = "Rapido",
        offerTitle = "New Captain Ride",
        routeHint = "Indiranagar 100ft Rd → HSR Sector 2",
        accentColor = Color(0xFFEAB308)
    ),
    UBER(
        displayName = "Uber",
        offerTitle = "UberGo Trip Request",
        routeHint = "Whitefield Main Rd → Marathahalli",
        accentColor = Color(0xFF0F172A)
    ),
    ZOMATO(
        displayName = "Zomato",
        offerTitle = "New Food Delivery Order",
        routeHint = "Meghana Foods → BTM Layout Stage 2",
        accentColor = Color(0xFFE23744)
    ),
    SWIGGY(
        displayName = "Swiggy",
        offerTitle = "New Delivery Task",
        routeHint = "Empire Restaurant → Jayanagar 3rd Block",
        accentColor = Color(0xFFFC8019)
    ),
    ZEPTO(
        displayName = "Zepto",
        offerTitle = "10-Min Quick Order",
        routeHint = "Zepto Hub Bellandur → Green Glen Layout",
        accentColor = Color(0xFF7C3AED)
    ),
    BLINKIT(
        displayName = "Blinkit",
        offerTitle = "Blinkit Delivery Offer",
        routeHint = "Dark Store Hebbal → Sahakarnagar",
        accentColor = Color(0xFFCA8A04)
    ),
    INSTAMART(
        displayName = "Instamart",
        offerTitle = "Instamart Order Request",
        routeHint = "Instamart Pod JP Nagar → Bannerghatta Rd",
        accentColor = Color(0xFFEA580C)
    ),
    FLIPKART_MINUTES(
        displayName = "Flipkart Minutes",
        offerTitle = "Minutes Order Request",
        routeHint = "FK Hub Rajajinagar → Malleshwaram",
        accentColor = Color(0xFF2563EB)
    ),
    PORTER(
        displayName = "Porter",
        offerTitle = "Parcel Delivery Trip",
        routeHint = "Peenya Industrial Area → Yeshwanthpur",
        accentColor = Color(0xFF1D4ED8)
    )
}

enum class GestureStyle(
    val title: String,
    val subtitle: String
) {
    TAP_BUTTON(
        title = "Standard Button",
        subtitle = "Direct clickable button (ACTION_CLICK + gesture tap)"
    ),
    FARE_BUTTON(
        title = "Fare-Tagged Button",
        subtitle = "Button label shows rupee amount (tests prefix + regex)"
    ),
    NESTED_CLICK_TEXT(
        title = "Nested Non-Clickable Text",
        subtitle = "Label inside clickable container (tests ancestor hop & tap)"
    ),
    SWIPE_SLIDER_NORMAL(
        title = "Horizontal Slider (Normal)",
        subtitle = "Requires left-to-right drag >= 72% (taps ignored)"
    ),
    SWIPE_SLIDER_SLOW(
        title = "Horizontal Slider (Slow >= 400ms)",
        subtitle = "Rejects fast < 400ms drags so 550ms retry wins"
    ),
    DECLINE_TRAP_AND_ACCEPT(
        title = "Decline Trap + Positive Button",
        subtitle = "Places red Decline & Acceptance Rate 92% next to CTA"
    )
}

enum class PopupWindowMode(
    val title: String,
    val subtitle: String
) {
    BOTTOM_SHEET("In-App Sheet", "Compose modal card inside Simulator"),
    DIALOG_WINDOW("Dialog Window", "Separate Android Dialog window"),
    SYSTEM_OVERLAY("System Overlay", "Native Android View overlay on top of any app")
}

data class SimScenarioConfig(
    val platform: SimPlatform = SimPlatform.OLA,
    val gestureStyle: GestureStyle = GestureStyle.TAP_BUTTON,
    val windowMode: PopupWindowMode = PopupWindowMode.DIALOG_WINDOW,
    val fareText: String = "145",
    val pickupKmText: String = "1.2",
    val tripKmText: String = "4.8",
    val durationMinText: String = "16",
    val countdownSecText: String = "12",
    val includePromoClutter: Boolean = true,
    val includeLiveTimer: Boolean = true,
    val useDevanagariDigits: Boolean = false,
    val delayThreeSeconds: Boolean = false
) {
    fun fareRupees(): Int = fareText.toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: 145
    fun pickupKm(): Double = pickupKmText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 1.2
    fun tripKm(): Double = tripKmText.toDoubleOrNull()?.coerceAtLeast(0.1) ?: 4.8
    fun durationMin(): Int = durationMinText.toIntOrNull()?.coerceAtLeast(1) ?: 16
    fun countdownSec(): Int = countdownSecText.toIntOrNull()?.coerceIn(3, 60) ?: 12
}

data class SimOutcome(
    val accepted: Boolean?,
    val title: String,
    val detail: String
)

enum class SuiteCaseStatus {
    PENDING,
    RUNNING,
    PASSED,
    FAILED
}

data class SuiteTestCase(
    val id: Int,
    val label: String,
    val expectMatch: Boolean,
    val config: SimScenarioConfig,
    val status: SuiteCaseStatus = SuiteCaseStatus.PENDING,
    val resultDetail: String = "Pending"
)

fun buildAllConditionsSuite(
    platform: SimPlatform,
    baseGoodFare: Int,
    basePickupKm: Double,
    baseTripKm: Double,
    lowFareTrap: Int,
    farPickupTrapKm: Double,
    overlayAllowed: Boolean
): List<SuiteTestCase> {
    val overlayOrDialog = if (overlayAllowed) PopupWindowMode.SYSTEM_OVERLAY else PopupWindowMode.DIALOG_WINDOW
    val overlayTag = if (overlayAllowed) "Overlay" else "Dialog"

    return listOf(
        SuiteTestCase(
            id = 1,
            label = "1. Standard CTA • Dialog • ₹$baseGoodFare",
            expectMatch = true,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.TAP_BUTTON,
                windowMode = PopupWindowMode.DIALOG_WINDOW,
                fareText = baseGoodFare.toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = baseTripKm.toString(),
                durationMinText = "16",
                countdownSecText = "8",
                includePromoClutter = false,
                includeLiveTimer = true
            )
        ),
        SuiteTestCase(
            id = 2,
            label = "2. Fare CTA • In-App Sheet • ₹${baseGoodFare + 15}",
            expectMatch = true,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.FARE_BUTTON,
                windowMode = PopupWindowMode.BOTTOM_SHEET,
                fareText = (baseGoodFare + 15).toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = (baseTripKm + 0.4).toString(),
                durationMinText = "17",
                countdownSecText = "8",
                includePromoClutter = true,
                includeLiveTimer = true
            )
        ),
        SuiteTestCase(
            id = 3,
            label = "3. Nested Box Tap • $overlayTag • ₹${baseGoodFare + 8}",
            expectMatch = true,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.NESTED_CLICK_TEXT,
                windowMode = overlayOrDialog,
                fareText = (baseGoodFare + 8).toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = baseTripKm.toString(),
                durationMinText = "15",
                countdownSecText = "8",
                includePromoClutter = true,
                includeLiveTimer = true
            )
        ),
        SuiteTestCase(
            id = 4,
            label = "4. Slider Drag • Dialog + Promo + Timer • ₹${baseGoodFare + 20}",
            expectMatch = true,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.SWIPE_SLIDER_NORMAL,
                windowMode = PopupWindowMode.DIALOG_WINDOW,
                fareText = (baseGoodFare + 20).toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = (baseTripKm + 0.6).toString(),
                durationMinText = "19",
                countdownSecText = "8",
                includePromoClutter = true,
                includeLiveTimer = true
            )
        ),
        SuiteTestCase(
            id = 5,
            label = "5. Slow Slider (>=400ms Retry) • Sheet • ₹${baseGoodFare + 25}",
            expectMatch = true,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.SWIPE_SLIDER_SLOW,
                windowMode = PopupWindowMode.BOTTOM_SHEET,
                fareText = (baseGoodFare + 25).toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = baseTripKm.toString(),
                durationMinText = "18",
                countdownSecText = "9",
                includePromoClutter = true,
                includeLiveTimer = true
            )
        ),
        SuiteTestCase(
            id = 6,
            label = "6. Slider Drag • $overlayTag • ₹${baseGoodFare + 12}",
            expectMatch = true,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.SWIPE_SLIDER_NORMAL,
                windowMode = overlayOrDialog,
                fareText = (baseGoodFare + 12).toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = (baseTripKm + 0.3).toString(),
                durationMinText = "16",
                countdownSecText = "8",
                includePromoClutter = false,
                includeLiveTimer = true
            )
        ),
        SuiteTestCase(
            id = 7,
            label = "7. Red Decline Trap + CTA • Dialog • ₹${baseGoodFare + 30}",
            expectMatch = true,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.DECLINE_TRAP_AND_ACCEPT,
                windowMode = PopupWindowMode.DIALOG_WINDOW,
                fareText = (baseGoodFare + 30).toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = baseTripKm.toString(),
                durationMinText = "20",
                countdownSecText = "8",
                includePromoClutter = true,
                includeLiveTimer = true
            )
        ),
        SuiteTestCase(
            id = 8,
            label = "8. Hindi/Marathi Digits • Sheet • ₹${baseGoodFare + 5}",
            expectMatch = true,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.TAP_BUTTON,
                windowMode = PopupWindowMode.BOTTOM_SHEET,
                fareText = (baseGoodFare + 5).toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = baseTripKm.toString(),
                durationMinText = "14",
                countdownSecText = "8",
                includePromoClutter = false,
                includeLiveTimer = true,
                useDevanagariDigits = true
            )
        ),
        SuiteTestCase(
            id = 9,
            label = "9. Filter Block Check: Low Fare ₹$lowFareTrap",
            expectMatch = false,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.TAP_BUTTON,
                windowMode = PopupWindowMode.DIALOG_WINDOW,
                fareText = lowFareTrap.toString(),
                pickupKmText = basePickupKm.toString(),
                tripKmText = "5.0",
                durationMinText = "16",
                countdownSecText = "4",
                includePromoClutter = false,
                includeLiveTimer = true
            )
        ),
        SuiteTestCase(
            id = 10,
            label = "10. Filter Block Check: Far Pickup ${farPickupTrapKm}km",
            expectMatch = false,
            config = SimScenarioConfig(
                platform = platform,
                gestureStyle = GestureStyle.SWIPE_SLIDER_NORMAL,
                windowMode = PopupWindowMode.BOTTOM_SHEET,
                fareText = (baseGoodFare + 18).toString(),
                pickupKmText = farPickupTrapKm.toString(),
                tripKmText = "4.0",
                durationMinText = "24",
                countdownSecText = "4",
                includePromoClutter = false,
                includeLiveTimer = true
            )
        )
    )
}

fun formatSimDigits(raw: String, devanagari: Boolean): String {
    if (!devanagari) return raw
    val map = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
        if (ch in '0'..'9') {
            sb.append(map[ch - '0'])
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}
