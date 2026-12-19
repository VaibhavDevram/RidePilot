package com.ridepilot.app.domain.model

enum class AppLanguage(
    val code: String,
    val nativeName: String
) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी"),
    MARATHI("mr", "मराठी (Mix)")
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class WorkingCategory {
    CAB,
    AUTO,
    BIKE_TAXI,
    FOOD_DELIVERY,
    GROCERY_DELIVERY,
    PARCEL_LOGISTICS
}

enum class ServiceCategory {
    CAB,
    AUTO,
    BIKE_TAXI,
    FOOD_DELIVERY,
    QUICK_COMMERCE,
    PARCEL
}

enum class SupportedPlatform(
    val displayName: String,
    val defaultCategory: ServiceCategory,
    val packageNames: List<String>,
    val supportsAutoAccept: Boolean = true
) {
    UBER(
        displayName = "Uber",
        defaultCategory = ServiceCategory.CAB,
        packageNames = listOf("com.ubercab.driver")
    ),
    OLA(
        displayName = "Ola",
        defaultCategory = ServiceCategory.CAB,
        packageNames = listOf(
            "com.olacabs.oladriver",
            "com.ola.driver",
            "com.olacabs.olastars",
            "com.olacabs.freedom",
            "com.olacabs.driver"
        )
    ),
    RAPIDO(
        displayName = "Rapido",
        defaultCategory = ServiceCategory.AUTO,
        packageNames = listOf("com.rapido.rider", "com.rapido.captain")
    ),
    ZOMATO(
        displayName = "Zomato",
        defaultCategory = ServiceCategory.FOOD_DELIVERY,
        packageNames = listOf("com.zomato.delivery")
    ),
    SWIGGY(
        displayName = "Swiggy",
        defaultCategory = ServiceCategory.FOOD_DELIVERY,
        packageNames = listOf("in.swiggy.deliveryapp", "in.swiggy.partner")
    ),
    ZEPTO(
        displayName = "Zepto",
        defaultCategory = ServiceCategory.QUICK_COMMERCE,
        packageNames = listOf("com.zepto.rider", "com.zeptodelivery", "com.zeptonow.rider")
    ),
    BLINKIT(
        displayName = "Blinkit",
        defaultCategory = ServiceCategory.QUICK_COMMERCE,
        packageNames = listOf("com.grofers.delivery", "com.blinkit.delivery", "com.grofers.rider")
    ),
    INSTAMART(
        displayName = "Instamart",
        defaultCategory = ServiceCategory.QUICK_COMMERCE,
        packageNames = listOf("in.swiggy.instamart.partner", "in.swiggy.instamart.rider")
    ),
    FLIPKART_MINUTES(
        displayName = "Flipkart Minutes",
        defaultCategory = ServiceCategory.QUICK_COMMERCE,
        packageNames = listOf("com.flipkart.minutes.partner", "com.flipkart.delivery", "com.flipkart.partner")
    ),
    PORTER(
        displayName = "Porter",
        defaultCategory = ServiceCategory.PARCEL,
        packageNames = listOf("com.theporter.android.driverapp")
    ),
    OTHER(
        displayName = "Other",
        defaultCategory = ServiceCategory.PARCEL,
        packageNames = emptyList(),
        supportsAutoAccept = false
    );

    companion object {
        fun fromPackageName(pkg: String): SupportedPlatform? {
            return entries.firstOrNull { platform ->
                platform.packageNames.any { it.equals(pkg, ignoreCase = true) }
            }
        }
    }
}

enum class RideStatus {
    ACCEPTED,
    COMPLETED,
    CANCELLED,
    REJECTED_BY_FILTER,
    EXPIRED,
    UNKNOWN
}

enum class RideSource {
    NOTIFICATION,
    ACCESSIBILITY,
    SIMULATOR
}

enum class SyncStatus {
    PENDING,
    SYNCED,
    FAILED
}

data class RideRecord(
    val id: Long = 0L,
    val platform: SupportedPlatform,
    val serviceCategory: ServiceCategory = platform.defaultCategory,
    val fareRupees: Double,
    val distanceKm: Double,
    val pickupDistanceKm: Double = 0.0,
    val durationMinutes: Int = 0,
    val status: RideStatus = RideStatus.ACCEPTED,
    val pickupArea: String = "",
    val dropArea: String = "",
    val notes: String = "",
    val source: RideSource = RideSource.ACCESSIBILITY,
    val verifiedCapture: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val remoteId: String? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING
) {
    val rupeesPerKm: Double
        get() = if (distanceKm > 0.0) fareRupees / distanceKm else 0.0
}

enum class FilterProfilePreset(
    val defaultRule: FilterRule
) {
    NORMAL(
        FilterRule(
            minFareRupees = 45.0,
            minRupeesPerKm = 12.0,
            maxPickupDistanceKm = 3.5,
            maxTripDistanceKm = 25.0,
            alertOnGoodRide = true,
            autoAssistAccept = true
        )
    ),
    HIGH(
        FilterRule(
            minFareRupees = 120.0,
            minRupeesPerKm = 16.0,
            maxPickupDistanceKm = 2.5,
            maxTripDistanceKm = 30.0,
            alertOnGoodRide = true,
            autoAssistAccept = true
        )
    ),
    LITE(
        FilterRule(
            minFareRupees = 25.0,
            minRupeesPerKm = 9.0,
            maxPickupDistanceKm = 5.0,
            maxTripDistanceKm = 20.0,
            alertOnGoodRide = true,
            autoAssistAccept = true
        )
    )
}

data class FilterRule(
    val minFareRupees: Double = 45.0,
    val minRupeesPerKm: Double = 12.0,
    val maxPickupDistanceKm: Double = 3.5,
    val maxTripDistanceKm: Double = 25.0,
    val preferredAreas: List<String> = emptyList(),
    val alertOnGoodRide: Boolean = true,
    val autoAssistAccept: Boolean = true
)

enum class SubscriptionTier {
    NONE,
    PASS_24H,
    WEEKLY,
    MONTHLY
}

data class SubscriptionPlanOption(
    val tier: SubscriptionTier,
    val title: String,
    val priceRupees: Int,
    val durationHours: Int
)

enum class PaymentStatus {
    INITIATED,
    PENDING,
    VERIFIED,
    FAILED
}

data class PaymentOrder(
    val orderId: String,
    val tier: SubscriptionTier,
    val amountRupees: Int,
    val durationHours: Int,
    val upiIntentUri: String,
    val status: PaymentStatus,
    val isSandboxMode: Boolean = true,
    val gatewayProvider: String = "SANDBOX"
)

data class InstalledUpiApp(
    val packageName: String,
    val appName: String
)

data class DriverPreferences(
    val hasCompletedOnboarding: Boolean = false,
    val hasSelectedLanguage: Boolean = false,
    val isLoggedIn: Boolean = false,
    val authToken: String = "",
    val phoneNumber: String = "",
    val linkedGmail: String = "",
    val subscriptionTier: SubscriptionTier = SubscriptionTier.NONE,
    val subscriptionValidUntilMillis: Long = 0L,
    val driverName: String = "",
    val stateName: String = "",
    val city: String = "",
    val workingCategories: Set<WorkingCategory> = setOf(WorkingCategory.AUTO),
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val isOnline: Boolean = false,
    val assistantEnabled: Boolean = false,
    val autoLogFromNotifications: Boolean = true,
    val accessibilityAssistEnabled: Boolean = false,
    val activeFilterProfile: FilterProfilePreset = FilterProfilePreset.NORMAL,
    val enabledPlatforms: Set<SupportedPlatform> = setOf(
        SupportedPlatform.OLA,
        SupportedPlatform.UBER,
        SupportedPlatform.RAPIDO,
        SupportedPlatform.ZOMATO,
        SupportedPlatform.SWIGGY,
        SupportedPlatform.ZEPTO,
        SupportedPlatform.BLINKIT
    ),
    val filterRule: FilterRule = FilterRule(),
    val readNotificationIds: Set<String> = emptySet(),
    val postgresSyncUrl: String = ""
) {
    val hasActiveSubscription: Boolean
        get() = isSubscriptionActiveAt(System.currentTimeMillis())

    fun isSubscriptionActiveAt(nowMillis: Long): Boolean {
        return subscriptionTier != SubscriptionTier.NONE && subscriptionValidUntilMillis > nowMillis
    }

    fun remainingTimeMillis(nowMillis: Long): Long {
        return (subscriptionValidUntilMillis - nowMillis).coerceAtLeast(0L)
    }
}

data class ParsedOffer(
    val platform: SupportedPlatform,
    val fareRupees: Double?,
    val tripDistanceKm: Double?,
    val pickupDistanceKm: Double?,
    val durationMinutes: Int?,
    val pickupArea: String = "",
    val dropArea: String = "",
    val rawTitle: String,
    val rawBody: String,
    val source: RideSource,
    val detectedAtMillis: Long = System.currentTimeMillis()
) {
    val rupeesPerKm: Double?
        get() = if (fareRupees != null && tripDistanceKm != null && tripDistanceKm > 0.0) {
            fareRupees / tripDistanceKm
        } else {
            null
        }
}

enum class FilterVerdict {
    MATCH,
    PLATFORM_DISABLED,
    LOW_FARE,
    LOW_RATE_PER_KM,
    PICKUP_TOO_FAR,
    TRIP_TOO_LONG,
    AREA_NOT_PREFERRED,
    INSUFFICIENT_DATA
}

data class AppNotificationItem(
    val id: String,
    val title: String,
    val message: String,
    val category: AppNotificationCategory,
    val timestampLabel: String,
    val isActionableSetup: Boolean = false
)

enum class AppNotificationCategory {
    UPDATE,
    FEATURE,
    OFFER,
    SYSTEM
}

data class OfferEvaluation(
    val offer: ParsedOffer,
    val verdict: FilterVerdict,
    val isMatch: Boolean,
    val reasonSummary: String
)

data class EarningsSummary(
    val grossEarnings: Double = 0.0,
    val acceptedRides: Int = 0,
    val completedRides: Int = 0,
    val cancelledOrSkippedRides: Int = 0,
    val totalDistanceKm: Double = 0.0,
    val activeMinutes: Int = 0
) {
    val averageEarningPerRide: Double
        get() = if (acceptedRides > 0) grossEarnings / acceptedRides else 0.0
}

data class DailyChartPoint(
    val label: String,
    val earnings: Double
)

data class PlatformBreakdown(
    val platform: SupportedPlatform,
    val rideCount: Int,
    val grossEarnings: Double,
    val totalDistanceKm: Double
)

data class PermissionSnapshot(
    val postNotificationsGranted: Boolean,
    val notificationListenerEnabled: Boolean,
    val accessibilityServiceEnabled: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val overlayPermissionGranted: Boolean
) {
    val coreAutomationReady: Boolean
        get() = notificationListenerEnabled || accessibilityServiceEnabled

    val allRecommendedReady: Boolean
        get() = postNotificationsGranted &&
            notificationListenerEnabled &&
            accessibilityServiceEnabled &&
            ignoringBatteryOptimizations
}

enum class AutomationStatusState {
    ACTIVE,
    READY,
    PAUSED,
    PERMISSION_REQUIRED
}
