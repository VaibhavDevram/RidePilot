package com.ridepilot.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import com.ridepilot.app.data.remote.RemoteDriverDto
import com.ridepilot.app.domain.model.AppLanguage
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.FilterProfilePreset
import com.ridepilot.app.domain.model.FilterRule
import com.ridepilot.app.domain.model.SubscriptionTier
import com.ridepilot.app.domain.model.SupportedPlatform
import com.ridepilot.app.domain.model.ThemeMode
import com.ridepilot.app.domain.model.WorkingCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Synchronous-init, reactive preferences repository backed by SharedPreferences.
 */
class DriverPreferencesRepository(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _preferences = MutableStateFlow(loadPreferences())
    val preferences: StateFlow<DriverPreferences> = _preferences.asStateFlow()

    val current: DriverPreferences
        get() = _preferences.value

    fun setLanguage(language: AppLanguage) {
        prefs.edit()
            .putString(KEY_LANGUAGE, language.code)
            .putBoolean(KEY_HAS_SELECTED_LANGUAGE, true)
            .apply()
        _preferences.value = _preferences.value.copy(
            language = language,
            hasSelectedLanguage = true
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _preferences.value = _preferences.value.copy(themeMode = mode)
    }

    fun applyAuthSession(token: String, driver: RemoteDriverDto) {
        val hasProfile = driver.fullName.isNotBlank() &&
            driver.stateName.isNotBlank() &&
            driver.cityName.isNotBlank()

        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .putString(KEY_AUTH_TOKEN, token)
            .putString(KEY_PHONE_NUMBER, driver.phoneNumber)
            .putString(KEY_LINKED_GMAIL, driver.linkedGmail)
            .putString(KEY_DRIVER_NAME, driver.fullName)
            .putString(KEY_STATE_NAME, driver.stateName)
            .putString(KEY_CITY, driver.cityName)
            .putStringSet(KEY_WORKING_CATEGORIES, driver.workingCategories.map { it.name }.toSet())
            .putString(KEY_SUBSCRIPTION_TIER, driver.subscriptionTier.name)
            .putLong(KEY_SUBSCRIPTION_EXPIRY, driver.subscriptionValidUntilMillis)
            .putBoolean(KEY_HAS_COMPLETED_ONBOARDING, hasProfile)
            .apply()

        _preferences.value = _preferences.value.copy(
            isLoggedIn = true,
            authToken = token,
            phoneNumber = driver.phoneNumber,
            linkedGmail = driver.linkedGmail,
            driverName = driver.fullName,
            stateName = driver.stateName,
            city = driver.cityName,
            workingCategories = driver.workingCategories,
            subscriptionTier = driver.subscriptionTier,
            subscriptionValidUntilMillis = driver.subscriptionValidUntilMillis,
            hasCompletedOnboarding = hasProfile
        )
    }

    fun updateFromRemoteDriver(driver: RemoteDriverDto, updatedToken: String? = null) {
        val nextToken = updatedToken ?: _preferences.value.authToken
        val hasProfile = driver.fullName.isNotBlank() &&
            driver.stateName.isNotBlank() &&
            driver.cityName.isNotBlank()

        prefs.edit()
            .putString(KEY_AUTH_TOKEN, nextToken)
            .putString(KEY_PHONE_NUMBER, driver.phoneNumber)
            .putString(KEY_LINKED_GMAIL, driver.linkedGmail)
            .putString(KEY_DRIVER_NAME, driver.fullName)
            .putString(KEY_STATE_NAME, driver.stateName)
            .putString(KEY_CITY, driver.cityName)
            .putStringSet(KEY_WORKING_CATEGORIES, driver.workingCategories.map { it.name }.toSet())
            .putString(KEY_SUBSCRIPTION_TIER, driver.subscriptionTier.name)
            .putLong(KEY_SUBSCRIPTION_EXPIRY, driver.subscriptionValidUntilMillis)
            .putBoolean(KEY_HAS_COMPLETED_ONBOARDING, hasProfile)
            .apply()

        _preferences.value = _preferences.value.copy(
            authToken = nextToken,
            phoneNumber = driver.phoneNumber,
            linkedGmail = driver.linkedGmail,
            driverName = driver.fullName,
            stateName = driver.stateName,
            city = driver.cityName,
            workingCategories = driver.workingCategories,
            subscriptionTier = driver.subscriptionTier,
            subscriptionValidUntilMillis = driver.subscriptionValidUntilMillis,
            hasCompletedOnboarding = hasProfile
        )
    }

    fun completeOnboardingProfile(
        name: String,
        stateName: String,
        city: String,
        categories: Set<WorkingCategory>
    ) {
        val cleanName = name.trim()
        val cleanState = stateName.trim()
        val cleanCity = city.trim()
        val safeCategories = categories.ifEmpty { setOf(WorkingCategory.AUTO) }
        prefs.edit()
            .putBoolean(KEY_HAS_COMPLETED_ONBOARDING, true)
            .putString(KEY_DRIVER_NAME, cleanName)
            .putString(KEY_STATE_NAME, cleanState)
            .putString(KEY_CITY, cleanCity)
            .putStringSet(KEY_WORKING_CATEGORIES, safeCategories.map { it.name }.toSet())
            .apply()

        _preferences.value = _preferences.value.copy(
            hasCompletedOnboarding = true,
            driverName = cleanName,
            stateName = cleanState,
            city = cleanCity,
            workingCategories = safeCategories
        )
    }

    fun logout() {
        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .putBoolean(KEY_IS_ONLINE, false)
            .putBoolean(KEY_HAS_COMPLETED_ONBOARDING, false)
            .putString(KEY_AUTH_TOKEN, "")
            .putString(KEY_PHONE_NUMBER, "")
            .putString(KEY_LINKED_GMAIL, "")
            .putString(KEY_DRIVER_NAME, "")
            .putString(KEY_STATE_NAME, "")
            .putString(KEY_CITY, "")
            .putString(KEY_SUBSCRIPTION_TIER, SubscriptionTier.NONE.name)
            .putLong(KEY_SUBSCRIPTION_EXPIRY, 0L)
            .apply()
        _preferences.value = _preferences.value.copy(
            isLoggedIn = false,
            isOnline = false,
            hasCompletedOnboarding = false,
            authToken = "",
            phoneNumber = "",
            linkedGmail = "",
            driverName = "",
            stateName = "",
            city = "",
            subscriptionTier = SubscriptionTier.NONE,
            subscriptionValidUntilMillis = 0L
        )
    }

    fun setOnline(isOnline: Boolean) {
        prefs.edit().putBoolean(KEY_IS_ONLINE, isOnline).apply()
        _preferences.value = _preferences.value.copy(isOnline = isOnline)
    }

    fun markAutoPausedDueToPermission() {
        prefs.edit().putBoolean(KEY_AUTO_PAUSED_PERM, true).apply()
    }

    fun consumeAutoPausedDueToPermission(): Boolean {
        val flag = prefs.getBoolean(KEY_AUTO_PAUSED_PERM, false)
        if (flag) {
            prefs.edit().putBoolean(KEY_AUTO_PAUSED_PERM, false).apply()
        }
        return flag
    }

    fun applyFilterProfile(preset: FilterProfilePreset) {
        val currentPreferred = _preferences.value.filterRule.preferredAreas
        val rule = preset.defaultRule.copy(
            preferredAreas = currentPreferred
        )
        prefs.edit()
            .putString(KEY_FILTER_PROFILE, preset.name)
            .putFloat(KEY_MIN_FARE, rule.minFareRupees.toFloat())
            .putFloat(KEY_MIN_RS_PER_KM, rule.minRupeesPerKm.toFloat())
            .putFloat(KEY_MAX_PICKUP_KM, rule.maxPickupDistanceKm.toFloat())
            .putFloat(KEY_MAX_TRIP_KM, rule.maxTripDistanceKm.toFloat())
            .putBoolean(KEY_ALERT_GOOD_RIDE, rule.alertOnGoodRide)
            .putBoolean(KEY_AUTO_ASSIST_ACCEPT, rule.autoAssistAccept)
            .apply()

        _preferences.value = _preferences.value.copy(
            activeFilterProfile = preset,
            filterRule = rule
        )
    }

    fun setAssistantConfig(
        assistantEnabled: Boolean,
        autoLogFromNotifications: Boolean,
        accessibilityAssistEnabled: Boolean,
        filterRule: FilterRule
    ) {
        val cleanedAreas = filterRule.preferredAreas
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val normalizedRule = filterRule.copy(
            preferredAreas = cleanedAreas
        )
        prefs.edit()
            .putBoolean(KEY_ASSISTANT_ENABLED, assistantEnabled)
            .putBoolean(KEY_AUTO_LOG_NOTIFS, autoLogFromNotifications)
            .putBoolean(KEY_ACCESSIBILITY_ASSIST, accessibilityAssistEnabled)
            .putFloat(KEY_MIN_FARE, normalizedRule.minFareRupees.toFloat())
            .putFloat(KEY_MIN_RS_PER_KM, normalizedRule.minRupeesPerKm.toFloat())
            .putFloat(KEY_MAX_PICKUP_KM, normalizedRule.maxPickupDistanceKm.toFloat())
            .putFloat(KEY_MAX_TRIP_KM, normalizedRule.maxTripDistanceKm.toFloat())
            .putStringSet(KEY_PREFERRED_AREAS, cleanedAreas.toSet())
            .putBoolean(KEY_ALERT_GOOD_RIDE, normalizedRule.alertOnGoodRide)
            .putBoolean(KEY_AUTO_ASSIST_ACCEPT, normalizedRule.autoAssistAccept)
            .apply()

        _preferences.value = _preferences.value.copy(
            assistantEnabled = assistantEnabled,
            autoLogFromNotifications = autoLogFromNotifications,
            accessibilityAssistEnabled = accessibilityAssistEnabled,
            filterRule = normalizedRule
        )
    }

    fun markNotificationsRead(ids: Collection<String>) {
        val updated = (_preferences.value.readNotificationIds + ids).toSet()
        prefs.edit().putStringSet(KEY_READ_NOTIFICATIONS, updated).apply()
        _preferences.value = _preferences.value.copy(readNotificationIds = updated)
    }

    fun togglePlatform(platform: SupportedPlatform) {
        val updated = _preferences.value.enabledPlatforms.toMutableSet()
        if (platform in updated) {
            updated.remove(platform)
        } else {
            updated.add(platform)
        }
        prefs.edit()
            .putStringSet(KEY_ENABLED_PLATFORMS, updated.map { it.name }.toSet())
            .apply()
        _preferences.value = _preferences.value.copy(enabledPlatforms = updated)
    }

    fun setPostgresSyncUrl(url: String) {
        val cleaned = url.trim()
        prefs.edit().putString(KEY_POSTGRES_SYNC_URL, cleaned).apply()
        _preferences.value = _preferences.value.copy(postgresSyncUrl = cleaned)
    }

    private fun loadPreferences(): DriverPreferences {
        val langCode = prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code)
        val language = AppLanguage.entries.firstOrNull { it.code == langCode }
            ?: AppLanguage.ENGLISH

        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.LIGHT.name)
        val themeMode = runCatching { ThemeMode.valueOf(themeName ?: "") }
            .getOrDefault(ThemeMode.LIGHT)

        val savedCats = prefs.getStringSet(KEY_WORKING_CATEGORIES, setOf(WorkingCategory.AUTO.name))
            ?: setOf(WorkingCategory.AUTO.name)
        val workingCategories = savedCats.mapNotNull { name ->
            runCatching { WorkingCategory.valueOf(name) }.getOrNull()
        }.toSet().ifEmpty { setOf(WorkingCategory.AUTO) }

        val defaultPlatforms = setOf(
            SupportedPlatform.OLA.name,
            SupportedPlatform.UBER.name,
            SupportedPlatform.RAPIDO.name,
            SupportedPlatform.ZOMATO.name,
            SupportedPlatform.SWIGGY.name,
            SupportedPlatform.ZEPTO.name,
            SupportedPlatform.BLINKIT.name
        )
        val savedPlatformNames = prefs.getStringSet(KEY_ENABLED_PLATFORMS, defaultPlatforms)
            ?: defaultPlatforms
        val enabledPlatforms = savedPlatformNames.mapNotNull { name ->
            runCatching { SupportedPlatform.valueOf(name) }.getOrNull()
        }.toSet()

        val filterProfileName = prefs.getString(
            KEY_FILTER_PROFILE,
            FilterProfilePreset.NORMAL.name
        )
        val filterProfile = runCatching { FilterProfilePreset.valueOf(filterProfileName ?: "") }
            .getOrDefault(FilterProfilePreset.NORMAL)

        val savedAreas = prefs.getStringSet(KEY_PREFERRED_AREAS, emptySet())
            ?.toList()
            ?.sorted()
            ?: emptyList()

        val filterRule = FilterRule(
            minFareRupees = prefs.getFloat(KEY_MIN_FARE, 45f).toDouble(),
            minRupeesPerKm = prefs.getFloat(KEY_MIN_RS_PER_KM, 12f).toDouble(),
            maxPickupDistanceKm = prefs.getFloat(KEY_MAX_PICKUP_KM, 3.5f).toDouble(),
            maxTripDistanceKm = prefs.getFloat(KEY_MAX_TRIP_KM, 25f).toDouble(),
            preferredAreas = savedAreas,
            alertOnGoodRide = prefs.getBoolean(KEY_ALERT_GOOD_RIDE, true),
            autoAssistAccept = prefs.getBoolean(KEY_AUTO_ASSIST_ACCEPT, true)
        )

        val readNotifications = prefs.getStringSet(KEY_READ_NOTIFICATIONS, emptySet()) ?: emptySet()

        val tierName = prefs.getString(KEY_SUBSCRIPTION_TIER, SubscriptionTier.NONE.name)
        val subscriptionTier = runCatching { SubscriptionTier.valueOf(tierName ?: "") }
            .getOrDefault(SubscriptionTier.NONE)

        val isDebugBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val defaultApiUrl = if (isDebugBuild) "http://127.0.0.1:4000" else ""
        val storedUrl = prefs.getString(KEY_POSTGRES_SYNC_URL, null)
        val resolvedUrl = if (storedUrl.isNullOrBlank()) defaultApiUrl else storedUrl

        return DriverPreferences(
            hasCompletedOnboarding = prefs.getBoolean(KEY_HAS_COMPLETED_ONBOARDING, false),
            hasSelectedLanguage = prefs.getBoolean(KEY_HAS_SELECTED_LANGUAGE, false),
            isLoggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false),
            authToken = prefs.getString(KEY_AUTH_TOKEN, "") ?: "",
            phoneNumber = prefs.getString(KEY_PHONE_NUMBER, "") ?: "",
            linkedGmail = prefs.getString(KEY_LINKED_GMAIL, "") ?: "",
            subscriptionTier = subscriptionTier,
            subscriptionValidUntilMillis = prefs.getLong(KEY_SUBSCRIPTION_EXPIRY, 0L),
            driverName = prefs.getString(KEY_DRIVER_NAME, "") ?: "",
            stateName = prefs.getString(KEY_STATE_NAME, "") ?: "",
            city = prefs.getString(KEY_CITY, "") ?: "",
            workingCategories = workingCategories,
            language = language,
            themeMode = themeMode,
            isOnline = prefs.getBoolean(KEY_IS_ONLINE, false),
            assistantEnabled = prefs.getBoolean(KEY_ASSISTANT_ENABLED, false),
            autoLogFromNotifications = prefs.getBoolean(KEY_AUTO_LOG_NOTIFS, true),
            accessibilityAssistEnabled = prefs.getBoolean(KEY_ACCESSIBILITY_ASSIST, false),
            activeFilterProfile = filterProfile,
            enabledPlatforms = enabledPlatforms,
            filterRule = filterRule,
            readNotificationIds = readNotifications,
            postgresSyncUrl = resolvedUrl
        )
    }

    companion object {
        private const val PREFS_NAME = "ridepilot_driver_prefs"

        private const val KEY_HAS_COMPLETED_ONBOARDING = "has_completed_onboarding"
        private const val KEY_HAS_SELECTED_LANGUAGE = "has_selected_language"
        private const val KEY_LANGUAGE = "language_code"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DRIVER_NAME = "driver_name"
        private const val KEY_STATE_NAME = "state_name"
        private const val KEY_CITY = "city"
        private const val KEY_WORKING_CATEGORIES = "working_categories"
        private const val KEY_IS_ONLINE = "is_online"
        private const val KEY_ASSISTANT_ENABLED = "assistant_enabled"
        private const val KEY_AUTO_LOG_NOTIFS = "auto_log_notifs"
        private const val KEY_ACCESSIBILITY_ASSIST = "accessibility_assist"
        private const val KEY_FILTER_PROFILE = "filter_profile"
        private const val KEY_ENABLED_PLATFORMS = "enabled_platforms"
        private const val KEY_MIN_FARE = "filter_min_fare"
        private const val KEY_MIN_RS_PER_KM = "filter_min_rs_per_km"
        private const val KEY_MAX_PICKUP_KM = "filter_max_pickup_km"
        private const val KEY_MAX_TRIP_KM = "filter_max_trip_km"
        private const val KEY_PREFERRED_AREAS = "filter_preferred_areas"
        private const val KEY_READ_NOTIFICATIONS = "read_notifications"
        private const val KEY_ALERT_GOOD_RIDE = "filter_alert_good_ride"
        private const val KEY_AUTO_ASSIST_ACCEPT = "filter_auto_assist_accept"
        private const val KEY_POSTGRES_SYNC_URL = "postgres_sync_url"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_PHONE_NUMBER = "phone_number"
        private const val KEY_LINKED_GMAIL = "linked_gmail"
        private const val KEY_SUBSCRIPTION_TIER = "subscription_tier"
        private const val KEY_SUBSCRIPTION_EXPIRY = "subscription_expiry"
        private const val KEY_AUTO_PAUSED_PERM = "auto_paused_due_to_permission"

        fun readSavedLanguageSync(context: Context): AppLanguage {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val code = prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code)
            return AppLanguage.entries.firstOrNull { it.code == code } ?: AppLanguage.ENGLISH
        }
    }
}
