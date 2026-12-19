package com.ridepilot.app.ui.screens

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.ridepilot.app.R
import com.ridepilot.app.core.i18n.appString
import com.ridepilot.app.data.payment.BackendUpiPaymentGateway
import com.ridepilot.app.domain.model.DriverPreferences
import com.ridepilot.app.domain.model.InstalledUpiApp
import com.ridepilot.app.domain.model.PaymentOrder
import com.ridepilot.app.domain.model.SubscriptionPlanOption
import com.ridepilot.app.domain.model.SubscriptionTier
import com.ridepilot.app.ui.components.RidePilotCard
import com.ridepilot.app.ui.components.RidePilotLogo
import com.ridepilot.app.ui.components.SectionHeading
import com.ridepilot.app.ui.components.workingCategoryLabel
import com.ridepilot.app.ui.theme.LocalRidePilotColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubscriptionPaywallScreen(
    preferences: DriverPreferences,
    plans: List<SubscriptionPlanOption>,
    selectedTier: SubscriptionTier,
    onSelectTier: (SubscriptionTier) -> Unit,
    onProceedToCheckout: () -> Unit,
    onLogout: () -> Unit,
    isAdminBusy: Boolean = false,
    adminError: String? = null,
    onAdminLogin: (passkey: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val ext = LocalRidePilotColors.current
    var showAdminDialog by remember { mutableStateOf(false) }
    var adminPinInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                RidePilotLogo(size = 44.dp)
                Column {
                    Text(
                        text = appString(R.string.paywall_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            TextButton(onClick = onLogout) {
                Text(appString(R.string.logout_button), color = ext.dangerRed)
            }
        }

        Text(
            text = appString(R.string.paywall_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = ext.mutedText
        )

        // Driver Account Details Card
        RidePilotCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 18) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = preferences.driverName.ifBlank { appString(R.string.greeting_default) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = appString(R.string.linked_mobile_label, preferences.phoneNumber),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (preferences.linkedGmail.isNotBlank()) {
                    Text(
                        text = appString(R.string.linked_gmail_label, preferences.linkedGmail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.mutedText
                    )
                }
                if (preferences.city.isNotBlank() || preferences.stateName.isNotBlank()) {
                    Text(
                        text = listOf(preferences.city, preferences.stateName)
                            .filter { it.isNotBlank() }
                            .joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.mutedText
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    preferences.workingCategories.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ext.onlineTint
                        ) {
                            Text(
                                text = workingCategoryLabel(cat),
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.onlineGreen,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3 Subscription Plan Cards: 24h ₹29, Weekly ₹99, Monthly ₹299
        plans.forEach { plan ->
            val isSelected = selectedTier == plan.tier
            val label = planDisplayName(plan.tier)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTier(plan.tier) },
                shape = RoundedCornerShape(18.dp),
                color = if (isSelected) ext.onlineTint else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) ext.onlineGreen else ext.cardBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isSelected) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.RadioButtonUnchecked
                            },
                            contentDescription = null,
                            tint = if (isSelected) ext.onlineGreen else ext.mutedText
                        )
                        Column {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${plan.durationHours} hrs validity",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.mutedText
                            )
                        }
                    }

                    Text(
                        text = "₹${plan.priceRupees}",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isSelected) ext.onlineGreen else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Button(
            onClick = onProceedToCheckout,
            enabled = selectedTier != SubscriptionTier.NONE,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ext.onlineGreen,
                contentColor = Color.White
            )
        ) {
            Text(
                text = appString(R.string.proceed_button),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (!adminError.isNullOrBlank()) {
            Text(
                text = adminError,
                style = MaterialTheme.typography.bodyMedium,
                color = ext.dangerRed,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (isDebuggable) {
            OutlinedButton(
                onClick = {
                    adminPinInput = ""
                    showAdminDialog = true
                },
                enabled = !isAdminBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (isAdminBusy) "Signing in..." else "Admin / Developer Unlock")
            }
        }
    }

    if (showAdminDialog && isDebuggable) {
        AlertDialog(
            onDismissRequest = { showAdminDialog = false },
            title = { Text("Admin / Developer Login") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter Admin PIN (dev default: 202600) to activate a developer test subscription.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText
                    )
                    OutlinedTextField(
                        value = adminPinInput,
                        onValueChange = { adminPinInput = it.filter { c -> c.isDigit() || c.isLetter() || c == '-' }.take(24) },
                        label = { Text("Admin PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAdminDialog = false
                        onAdminLogin(adminPinInput)
                    }
                ) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdminDialog = false }) {
                    Text(appString(R.string.cancel))
                }
            }
        )
    }
}

@Composable
fun UpiCheckoutScreen(
    preferences: DriverPreferences,
    selectedPlan: SubscriptionPlanOption,
    activeOrder: PaymentOrder?,
    isBusy: Boolean,
    errorMessage: String?,
    onCreateOrder: (SubscriptionTier, String) -> Unit,
    onVerifyOrder: (orderId: String, devSimulate: Boolean, upiResponseRaw: String?, gatewayRefId: String?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalRidePilotColors.current

    val upiApps = remember { BackendUpiPaymentGateway.discoverInstalledUpiApps(context) }
    var selectedApp by remember(upiApps) { mutableStateOf(upiApps.firstOrNull()) }
    var launchedUpiForOrderId by remember { mutableStateOf<String?>(null) }
    var localUpiNotice by remember { mutableStateOf<String?>(null) }
    var showQrSection by remember { mutableStateOf(false) }
    var qrUtrInput by remember { mutableStateOf("") }
    val utrInvalidMsg = appString(R.string.utr_invalid_error)

    val upiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val order = activeOrder ?: return@rememberLauncherForActivityResult
        val data = result.data
        val rawResponse = data?.getStringExtra("response").orEmpty().ifBlank {
            listOfNotNull(
                data?.getStringExtra("Status")?.let { "Status=$it" },
                data?.getStringExtra("txnId")?.let { "txnId=$it" },
                data?.getStringExtra("txnRef")?.let { "txnRef=$it" },
                data?.getStringExtra("ApprovalRefNo")?.let { "ApprovalRefNo=$it" },
                data?.getStringExtra("responseCode")?.let { "responseCode=$it" }
            ).joinToString("&")
        }
        val refId = data?.getStringExtra("ApprovalRefNo")?.takeIf { it.isNotBlank() }
            ?: data?.getStringExtra("txnId")?.takeIf { it.isNotBlank() }

        if (result.resultCode == Activity.RESULT_CANCELED && rawResponse.isBlank()) {
            localUpiNotice = "UPI app closed before completion. Retry or tap Verify if amount was debited."
            return@rememberLauncherForActivityResult
        }
        localUpiNotice = null
        onVerifyOrder(order.orderId, false, rawResponse.ifBlank { null }, refId)
    }

    // Automatically launch the chosen UPI app once backend creates a live order (skip when paying by QR from another phone)
    LaunchedEffect(activeOrder?.orderId) {
        val order = activeOrder ?: return@LaunchedEffect
        localUpiNotice = null
        if (!showQrSection && order.orderId != launchedUpiForOrderId && order.upiIntentUri.isNotBlank() && !order.isSandboxMode) {
            launchedUpiForOrderId = order.orderId
            val intent = BackendUpiPaymentGateway.buildUpiIntent(
                upiIntentUri = order.upiIntentUri,
                targetPackage = selectedApp?.packageName
            )
            runCatching { upiLauncher.launch(intent) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = appString(R.string.back)
                )
            }
            SectionHeading(text = appString(R.string.checkout_title))
        }

        // Selected Plan & Linked Account Summary Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = ext.onlineTint,
            border = BorderStroke(1.5.dp, ext.onlineGreen)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            tint = ext.onlineGreen
                        )
                        Text(
                            text = appString(R.string.selected_plan_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.onlineGreen
                        )
                    }
                    Text(
                        text = "₹${selectedPlan.priceRupees}",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ext.onlineGreen
                    )
                }

                Text(
                    text = planDisplayName(selectedPlan.tier),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${appString(R.string.paying_with_account)}: +91 ${preferences.phoneNumber} • ${preferences.linkedGmail}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Installed UPI Apps List (Zepto / Flipkart Checkout Style)
        RidePilotCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 18) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalance,
                        contentDescription = null,
                        tint = ext.onlineGreen
                    )
                    Text(
                        text = appString(R.string.choose_upi_app_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (upiApps.isEmpty()) {
                    Text(
                        text = appString(R.string.no_upi_apps_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.mutedText
                    )
                } else {
                    upiApps.forEach { appInfo ->
                        val isChosen = selectedApp?.packageName == appInfo.packageName
                        UpiAppRow(
                            appInfo = appInfo,
                            selected = isChosen,
                            onSelect = { selectedApp = appInfo }
                        )
                    }
                }
            }
        }

        val displayError = localUpiNotice ?: errorMessage
        if (!displayError.isNullOrBlank()) {
            Text(
                text = displayError,
                style = MaterialTheme.typography.bodyMedium,
                color = ext.dangerRed,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (isBusy) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text(appString(R.string.verifying_payment))
            }
        }

        val payLabel = if (selectedApp != null) {
            "Pay ₹${selectedPlan.priceRupees} via ${selectedApp!!.appName}"
        } else {
            appString(R.string.pay_amount_button, selectedPlan.priceRupees)
        }

        if (!showQrSection) {
            if (activeOrder == null) {
                Button(
                    onClick = {
                        localUpiNotice = null
                        onCreateOrder(selectedPlan.tier, selectedApp?.packageName.orEmpty())
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.onlineGreen,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = payLabel,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Text(
                    text = "Order: ${activeOrder.orderId} • Gateway: ${activeOrder.gatewayProvider}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.mutedText
                )

                if (!activeOrder.isSandboxMode) {
                    if (upiApps.isNotEmpty() && activeOrder.upiIntentUri.isNotBlank()) {
                        Button(
                            onClick = {
                                localUpiNotice = null
                                val intent = BackendUpiPaymentGateway.buildUpiIntent(
                                    upiIntentUri = activeOrder.upiIntentUri,
                                    targetPackage = selectedApp?.packageName
                                )
                                runCatching { upiLauncher.launch(intent) }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.onlineGreen,
                                contentColor = Color.White
                            )
                        ) {
                            Text(
                                text = payLabel,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onVerifyOrder(activeOrder.orderId, false, null, null) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(appString(R.string.verify_payment_button))
                    }
                } else {
                    Button(
                        onClick = { onVerifyOrder(activeOrder.orderId, true, null, null) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.onlineGreen,
                            contentColor = Color.White
                        )
                    ) {
                        Text(appString(R.string.dev_simulate_pay_button))
                    }
                    if (upiApps.isNotEmpty() && activeOrder.upiIntentUri.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val intent = BackendUpiPaymentGateway.buildUpiIntent(
                                    upiIntentUri = activeOrder.upiIntentUri,
                                    targetPackage = selectedApp?.packageName
                                )
                                runCatching { upiLauncher.launch(intent) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Open ${selectedApp?.appName ?: "UPI App"}")
                        }
                    }
                }
            }
        }

        // Show QR Code Option for paying via another phone
        OutlinedButton(
            onClick = {
                localUpiNotice = null
                if (!showQrSection) {
                    showQrSection = true
                    if (activeOrder == null) {
                        onCreateOrder(selectedPlan.tier, "QR_CODE")
                    }
                } else {
                    showQrSection = false
                }
            },
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (showQrSection) {
                    appString(R.string.hide_qr_code)
                } else {
                    appString(R.string.show_qr_code)
                },
                fontWeight = FontWeight.SemiBold
            )
        }

        if (showQrSection && activeOrder != null) {
            val qrBitmap = remember(activeOrder.upiIntentUri) {
                generateQrBitmap(activeOrder.upiIntentUri, 560)?.asImageBitmap()
            }
            RidePilotCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 18) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = appString(R.string.scan_qr_subtitle, selectedPlan.priceRupees),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = "UPI QR Code",
                                modifier = Modifier
                                    .padding(12.dp)
                                    .size(220.dp)
                            )
                        }
                    }

                    Text(
                        text = "Order: ${activeOrder.orderId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.mutedText
                    )

                    if (activeOrder.gatewayProvider == "DIRECT_MERCHANT_UPI") {
                        OutlinedTextField(
                            value = qrUtrInput,
                            onValueChange = { input ->
                                qrUtrInput = input.filter { it.isDigit() }.take(12)
                                localUpiNotice = null
                            },
                            label = { Text(appString(R.string.utr_input_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (qrUtrInput.length != 12) {
                                    localUpiNotice = utrInvalidMsg
                                } else {
                                    localUpiNotice = null
                                    onVerifyOrder(activeOrder.orderId, false, null, qrUtrInput)
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.onlineGreen,
                                contentColor = Color.White
                            )
                        ) {
                            Text(appString(R.string.verify_payment_button), fontWeight = FontWeight.Bold)
                        }
                    } else if (activeOrder.isSandboxMode) {
                        Button(
                            onClick = { onVerifyOrder(activeOrder.orderId, true, null, null) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.onlineGreen,
                                contentColor = Color.White
                            )
                        ) {
                            Text(appString(R.string.dev_simulate_pay_button), fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { onVerifyOrder(activeOrder.orderId, false, null, null) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.onlineGreen,
                                contentColor = Color.White
                            )
                        ) {
                            Text(appString(R.string.verify_payment_button), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpiAppRow(
    appInfo: InstalledUpiApp,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalRidePilotColors.current
    val iconBitmap = remember(appInfo.packageName) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(appInfo.packageName)
            drawableToBitmap(drawable).asImageBitmap()
        }.getOrNull()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) ext.onlineTint else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) ext.onlineGreen else ext.cardBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = appInfo.appName,
                        modifier = Modifier.size(34.dp)
                    )
                } else {
                    Box(modifier = Modifier.size(34.dp))
                }
                Text(
                    text = appInfo.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
            Icon(
                imageVector = if (selected) {
                    Icons.Rounded.CheckCircle
                } else {
                    Icons.Rounded.RadioButtonUnchecked
                },
                contentDescription = null,
                tint = if (selected) ext.onlineGreen else ext.mutedText
            )
        }
    }
}

@Composable
fun planDisplayName(tier: SubscriptionTier): String {
    return when (tier) {
        SubscriptionTier.NONE -> appString(R.string.plan_none)
        SubscriptionTier.PASS_24H -> appString(R.string.plan_24h)
        SubscriptionTier.WEEKLY -> appString(R.string.plan_weekly)
        SubscriptionTier.MONTHLY -> appString(R.string.plan_monthly)
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
    val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 96
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? {
    if (content.isBlank()) return null
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }.getOrNull()
}
