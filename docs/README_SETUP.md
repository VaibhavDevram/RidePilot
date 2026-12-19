# RidePilot — Architecture, Setup & Testing Guide

## 1. Dependencies
In `gradle/libs.versions.toml` and `app/build.gradle.kts`:
- `androidx.compose.material:material-icons-extended` (managed by `compose-bom:2026.02.01`)
- `androidx.lifecycle:lifecycle-viewmodel-compose` (`2.6.1`, matching `lifecycle-runtime-ktx`)

No Shizuku, root access, or paid third-party SDKs are required.

## 2. Database & Backend Architecture
- **On-device offline cache (`RidePilotDatabaseHelper`):** Stores `rides` (automatically captured via NotificationListener, AccessibilityService, or Simulator) and `shift_sessions` in local SQLite (`ridepilot.db`) with `sync_status` (`PENDING`, `SYNCED`, `FAILED`). No manual ride or fuel expense entry is present.
- **PostgreSQL Backend Sync (`HttpPostgresSyncGateway`):** Sends batched JSON payloads over HTTPS to `POST <your-api-url>/v1/sync/batch` when configured in **Profile -> PostgreSQL Backend Sync**.
- **PostgreSQL Schema (`docs/postgres_schema.sql`):** PostgreSQL 15+ DDL for `drivers` (phone, linked Gmail, working categories, subscription tier), `filter_rules`, `rides`, `payment_transactions`, and `shift_sessions`.
- **UPI Payment Abstraction (`UpiPaymentGateway`):** Gateway-independent `PaymentGateway` interface ready for NestJS + Cashfree/UPI Intent order creation and server-side webhook verification. When no backend URL is configured, it surfaces a clear development-mode notice rather than activating paid plans client-side.

## 3. Supported Platforms
- **Passenger:** Uber (`com.ubercab.driver`), Ola (`com.olacabs.oladriver`, `com.ola.driver`), Rapido (`com.rapido.rider`)
- **Food & Quick-Commerce:** Zomato (`com.zomato.delivery`), Swiggy (`in.swiggy.deliveryapp`), Zepto (`com.zepto.rider`, `com.zeptodelivery`), Blinkit (`com.grofers.delivery`, `com.blinkit.delivery`), Instamart (`in.swiggy.instamart.partner`, `in.swiggy.instamart.rider`), Flipkart Minutes (`com.flipkart.minutes.partner`, `com.flipkart.delivery`)
- **Logistics:** Porter (`com.theporter.android.driverapp`), plus `Other`

## 4. Testing in Android Studio & Realme 15 Pro (RMX5101)
1. **Sync & Unit Tests:**
   - Click **File -> Sync Project with Gradle Files** in Android Studio.
   - Run `.\gradlew.bat testDebugUnitTest` (executes `PlatformOfferParserTest`, `RideFilterEngineTest`, and `ExampleUnitTest`).
2. **Device Verification (`Run 'app'`):**
   - Complete the 4-step onboarding: **Welcome -> Language (EN / HI / Marathi-English) -> Mobile + OTP + Gmail Picker -> Working Categories**.
   - Activate **Accessibility Service** and **Notification Access** under **Home -> Activate Setup** (use **Open App Info -> 3 dots -> Allow restricted settings** on Android 13–16 if sideloaded).
   - Test automatic logging & earnings updates via **Home -> Filter Rules -> Test & Auto-Log**, then check **Home**, **History**, and **Earnings** (including the daily bar chart).
