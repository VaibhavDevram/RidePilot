package com.ridepilot.app.data.payment

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.ridepilot.app.data.remote.ApiResponse
import com.ridepilot.app.data.remote.RidePilotApiClient
import com.ridepilot.app.domain.model.InstalledUpiApp
import com.ridepilot.app.domain.model.PaymentOrder
import com.ridepilot.app.domain.model.SubscriptionPlanOption
import com.ridepilot.app.domain.model.SubscriptionTier

/**
 * Gateway-independent subscription & Indian UPI Intent payment abstraction.
 * Discovers installed UPI apps on the device and delegates order creation and
 * verification to the RidePilot backend.
 */
interface PaymentGateway {
    suspend fun fetchPlans(backendUrl: String): List<SubscriptionPlanOption>
    suspend fun createOrder(
        backendUrl: String,
        authToken: String,
        tier: SubscriptionTier,
        upiAppPackage: String
    ): ApiResponse<PaymentOrder>
}

class BackendUpiPaymentGateway(
    private val apiClient: RidePilotApiClient
) : PaymentGateway {

    override suspend fun fetchPlans(backendUrl: String): List<SubscriptionPlanOption> {
        val res = apiClient.fetchPlans(backendUrl)
        if (res is ApiResponse.Success && res.data.isNotEmpty()) {
            return res.data
        }
        return listOf(
            SubscriptionPlanOption(SubscriptionTier.PASS_24H, "24 Hours Pass", 29, 24),
            SubscriptionPlanOption(SubscriptionTier.WEEKLY, "Weekly Pass (7 Days)", 99, 168),
            SubscriptionPlanOption(SubscriptionTier.MONTHLY, "Monthly Pass (30 Days)", 299, 720)
        )
    }

    override suspend fun createOrder(
        backendUrl: String,
        authToken: String,
        tier: SubscriptionTier,
        upiAppPackage: String
    ): ApiResponse<PaymentOrder> {
        return apiClient.createPaymentOrder(
            baseUrl = backendUrl,
            token = authToken,
            tier = tier,
            upiAppPackage = upiAppPackage
        )
    }

    companion object {
        fun discoverInstalledUpiApps(context: Context): List<InstalledUpiApp> {
            val pm = context.packageManager
            val probeUri = Uri.parse("upi://pay?pa=test@upi&pn=RidePilot&am=1.00&cu=INR")
            val intent = Intent(Intent.ACTION_VIEW, probeUri)

            val resolveList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }

            return resolveList
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                    InstalledUpiApp(packageName = pkg, appName = label)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appName }
        }

        fun buildUpiIntent(upiIntentUri: String, targetPackage: String?): Intent {
            return Intent(Intent.ACTION_VIEW, Uri.parse(upiIntentUri)).apply {
                if (!targetPackage.isNullOrBlank()) {
                    setPackage(targetPackage)
                }
            }
        }
    }
}
