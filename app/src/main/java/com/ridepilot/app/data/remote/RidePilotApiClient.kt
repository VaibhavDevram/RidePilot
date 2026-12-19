package com.ridepilot.app.data.remote

import com.ridepilot.app.domain.model.AppLanguage
import com.ridepilot.app.domain.model.PaymentOrder
import com.ridepilot.app.domain.model.PaymentStatus
import com.ridepilot.app.domain.model.SubscriptionPlanOption
import com.ridepilot.app.domain.model.SubscriptionTier
import com.ridepilot.app.domain.model.WorkingCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class RemoteDriverDto(
    val id: String,
    val phoneNumber: String,
    val linkedGmail: String,
    val fullName: String,
    val stateName: String,
    val cityName: String,
    val workingCategories: Set<WorkingCategory>,
    val preferredLanguage: AppLanguage,
    val subscriptionTier: SubscriptionTier,
    val subscriptionValidUntilMillis: Long
)

sealed class ApiResponse<out T> {
    data class Success<T>(val data: T) : ApiResponse<T>()
    data class Error(val code: Int, val message: String) : ApiResponse<Nothing>()
}

data class OtpChallengeResult(
    val sent: Boolean,
    val devOtp: String? = null
)

data class DualOtpChallengeResult(
    val sent: Boolean,
    val devOldOtp: String? = null,
    val devNewOtp: String? = null
)

data class AuthSessionResult(
    val token: String,
    val driver: RemoteDriverDto,
    val isExistingUser: Boolean
)

data class PaymentVerificationResult(
    val verified: Boolean,
    val driver: RemoteDriverDto
)

/**
 * REST client communicating with the RidePilot Node.js + PostgreSQL backend.
 */
class RidePilotApiClient {

    suspend fun requestOtp(baseUrl: String, phoneNumber: String): ApiResponse<OtpChallengeResult> {
        val body = JSONObject().put("phoneNumber", phoneNumber.trim())
        return postJson(baseUrl, "/v1/auth/request-otp", body, token = null) { json ->
            OtpChallengeResult(
                sent = json.optBoolean("sent", false),
                devOtp = json.optString("devOtp").takeIf { it.isNotBlank() }
            )
        }
    }

    suspend fun verifyOtp(
        baseUrl: String,
        phoneNumber: String,
        otp: String,
        language: AppLanguage
    ): ApiResponse<AuthSessionResult> {
        val body = JSONObject()
            .put("phoneNumber", phoneNumber.trim())
            .put("otp", otp.trim())
            .put("preferredLanguage", language.code)
        return postJson(baseUrl, "/v1/auth/verify-otp", body, token = null) { json ->
            AuthSessionResult(
                token = json.getString("token"),
                driver = parseDriver(json.getJSONObject("driver")),
                isExistingUser = json.optBoolean("isExistingUser", false)
            )
        }
    }

    suspend fun adminLogin(
        baseUrl: String,
        phoneNumber: String,
        passkey: String,
        language: AppLanguage
    ): ApiResponse<AuthSessionResult> {
        val body = JSONObject()
            .put("phoneNumber", phoneNumber.trim())
            .put("passkey", passkey.trim())
            .put("preferredLanguage", language.code)
        return postJson(baseUrl, "/v1/auth/admin-login", body, token = null) { json ->
            AuthSessionResult(
                token = json.getString("token"),
                driver = parseDriver(json.getJSONObject("driver")),
                isExistingUser = json.optBoolean("isExistingUser", true)
            )
        }
    }

    suspend fun linkGmail(
        baseUrl: String,
        token: String,
        gmail: String
    ): ApiResponse<RemoteDriverDto> {
        val body = JSONObject().put("gmail", gmail.trim())
        return postJson(baseUrl, "/v1/auth/link-gmail", body, token) { json ->
            parseDriver(json.getJSONObject("driver"))
        }
    }

    suspend fun fetchMe(baseUrl: String, token: String): ApiResponse<RemoteDriverDto> {
        return getJson(baseUrl, "/v1/driver/me", token) { json ->
            parseDriver(json.getJSONObject("driver"))
        }
    }

    suspend fun updateProfile(
        baseUrl: String,
        token: String,
        fullName: String,
        stateName: String,
        cityName: String,
        categories: Set<WorkingCategory>,
        language: AppLanguage
    ): ApiResponse<RemoteDriverDto> {
        val body = JSONObject()
            .put("fullName", fullName.trim())
            .put("stateName", stateName.trim())
            .put("cityName", cityName.trim())
            .put("workingCategories", JSONArray(categories.map { it.name }))
            .put("preferredLanguage", language.code)
        return requestJson("PUT", baseUrl, "/v1/driver/profile", body, token) { json ->
            parseDriver(json.getJSONObject("driver"))
        }
    }

    suspend fun requestPhoneChange(
        baseUrl: String,
        token: String,
        newPhoneNumber: String
    ): ApiResponse<DualOtpChallengeResult> {
        val body = JSONObject().put("newPhoneNumber", newPhoneNumber.trim())
        return postJson(baseUrl, "/v1/account/request-phone-change", body, token) { json ->
            DualOtpChallengeResult(
                sent = json.optBoolean("sent", false),
                devOldOtp = json.optString("devOldOtp").takeIf { it.isNotBlank() },
                devNewOtp = json.optString("devNewOtp").takeIf { it.isNotBlank() }
            )
        }
    }

    suspend fun confirmPhoneChange(
        baseUrl: String,
        token: String,
        newPhoneNumber: String,
        oldOtp: String,
        newOtp: String
    ): ApiResponse<Pair<RemoteDriverDto, String>> {
        val body = JSONObject()
            .put("newPhoneNumber", newPhoneNumber.trim())
            .put("oldOtp", oldOtp.trim())
            .put("newOtp", newOtp.trim())
        return postJson(baseUrl, "/v1/account/confirm-phone-change", body, token) { json ->
            parseDriver(json.getJSONObject("driver")) to json.getString("token")
        }
    }

    suspend fun requestEmailChange(
        baseUrl: String,
        token: String,
        newGmail: String
    ): ApiResponse<DualOtpChallengeResult> {
        val body = JSONObject().put("newGmail", newGmail.trim())
        return postJson(baseUrl, "/v1/account/request-email-change", body, token) { json ->
            DualOtpChallengeResult(
                sent = json.optBoolean("sent", false),
                devOldOtp = json.optString("devOldOtp").takeIf { it.isNotBlank() },
                devNewOtp = json.optString("devNewOtp").takeIf { it.isNotBlank() }
            )
        }
    }

    suspend fun confirmEmailChange(
        baseUrl: String,
        token: String,
        newGmail: String,
        oldOtp: String,
        newOtp: String
    ): ApiResponse<RemoteDriverDto> {
        val body = JSONObject()
            .put("newGmail", newGmail.trim())
            .put("oldOtp", oldOtp.trim())
            .put("newOtp", newOtp.trim())
        return postJson(baseUrl, "/v1/account/confirm-email-change", body, token) { json ->
            parseDriver(json.getJSONObject("driver"))
        }
    }

    suspend fun fetchPlans(baseUrl: String): ApiResponse<List<SubscriptionPlanOption>> {
        return getJson(baseUrl, "/v1/subscriptions/plans", token = null) { json ->
            val arr = json.getJSONArray("plans")
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val tier = runCatching { SubscriptionTier.valueOf(obj.getString("tier")) }
                    .getOrDefault(SubscriptionTier.PASS_24H)
                SubscriptionPlanOption(
                    tier = tier,
                    title = obj.getString("title"),
                    priceRupees = obj.getInt("priceRupees"),
                    durationHours = obj.getInt("durationHours")
                )
            }
        }
    }

    suspend fun createPaymentOrder(
        baseUrl: String,
        token: String,
        tier: SubscriptionTier,
        upiAppPackage: String
    ): ApiResponse<PaymentOrder> {
        val body = JSONObject()
            .put("tier", tier.name)
            .put("upiAppPackage", upiAppPackage)
        return postJson(baseUrl, "/v1/payments/create-order", body, token) { json ->
            PaymentOrder(
                orderId = json.getString("orderId"),
                tier = tier,
                amountRupees = json.getInt("amountRupees"),
                durationHours = json.getInt("durationHours"),
                upiIntentUri = json.getString("upiIntentUri"),
                status = PaymentStatus.INITIATED,
                isSandboxMode = json.optBoolean("isSandboxMode", false),
                gatewayProvider = json.optString("gatewayProvider", "SANDBOX")
            )
        }
    }

    suspend fun verifyPayment(
        baseUrl: String,
        token: String,
        orderId: String,
        devSimulateSuccess: Boolean,
        upiResponseRaw: String? = null,
        gatewayReferenceId: String? = null
    ): ApiResponse<PaymentVerificationResult> {
        val body = JSONObject()
            .put("orderId", orderId)
            .put("devSimulateSuccess", devSimulateSuccess)
        if (!upiResponseRaw.isNullOrBlank()) {
            body.put("upiResponseRaw", upiResponseRaw)
        }
        if (!gatewayReferenceId.isNullOrBlank()) {
            body.put("gatewayReferenceId", gatewayReferenceId)
        }
        return postJson(baseUrl, "/v1/payments/verify", body, token) { json ->
            PaymentVerificationResult(
                verified = json.optBoolean("verified", false),
                driver = parseDriver(json.getJSONObject("driver"))
            )
        }
    }

    private suspend fun <T> getJson(
        baseUrl: String,
        path: String,
        token: String?,
        parser: (JSONObject) -> T
    ): ApiResponse<T> = requestJson("GET", baseUrl, path, body = null, token = token, parser = parser)

    private suspend fun <T> postJson(
        baseUrl: String,
        path: String,
        body: JSONObject,
        token: String?,
        parser: (JSONObject) -> T
    ): ApiResponse<T> = requestJson("POST", baseUrl, path, body = body, token = token, parser = parser)

    private suspend fun <T> requestJson(
        method: String,
        baseUrl: String,
        path: String,
        body: JSONObject?,
        token: String?,
        parser: (JSONObject) -> T
    ): ApiResponse<T> = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty()) {
            return@withContext ApiResponse.Error(0, "Backend URL is not configured")
        }

        runCatching {
            val conn = (URL("$cleanBase$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (body != null) {
                    doOutput = true
                }
            }

            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body.toString())
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawText = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            val json = if (rawText.isNotBlank()) JSONObject(rawText) else JSONObject()

            if (code in 200..299) {
                ApiResponse.Success(parser(json))
            } else {
                val msg = json.optString("error").ifBlank { "Server error ($code)" }
                ApiResponse.Error(code, msg)
            }
        }.getOrElse { ex ->
            ApiResponse.Error(-1, ex.message ?: "Unable to connect to RidePilot server")
        }
    }

    private fun parseDriver(obj: JSONObject): RemoteDriverDto {
        val catsArr = obj.optJSONArray("workingCategories") ?: JSONArray()
        val cats = (0 until catsArr.length()).mapNotNull { idx ->
            runCatching { WorkingCategory.valueOf(catsArr.getString(idx)) }.getOrNull()
        }.toSet().ifEmpty { setOf(WorkingCategory.AUTO) }

        val langCode = obj.optString("preferredLanguage", "en")
        val lang = AppLanguage.entries.firstOrNull { it.code == langCode } ?: AppLanguage.ENGLISH
        val tier = runCatching {
            SubscriptionTier.valueOf(obj.optString("subscriptionTier", "NONE"))
        }.getOrDefault(SubscriptionTier.NONE)

        return RemoteDriverDto(
            id = obj.optString("id"),
            phoneNumber = obj.optString("phoneNumber"),
            linkedGmail = obj.optString("linkedGmail").let { if (it == "null") "" else it },
            fullName = obj.optString("fullName"),
            stateName = obj.optString("stateName"),
            cityName = obj.optString("cityName"),
            workingCategories = cats,
            preferredLanguage = lang,
            subscriptionTier = tier,
            subscriptionValidUntilMillis = obj.optLong("subscriptionValidUntilMillis", 0L)
        )
    }
}
