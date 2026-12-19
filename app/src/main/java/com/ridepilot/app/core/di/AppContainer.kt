package com.ridepilot.app.core.di

import android.content.Context
import com.ridepilot.app.data.local.RidePilotDatabaseHelper
import com.ridepilot.app.data.payment.BackendUpiPaymentGateway
import com.ridepilot.app.data.payment.PaymentGateway
import com.ridepilot.app.data.remote.HttpPostgresSyncGateway
import com.ridepilot.app.data.remote.RidePilotApiClient
import com.ridepilot.app.data.repository.DriverPreferencesRepository
import com.ridepilot.app.data.repository.RideRepository
import com.ridepilot.app.service.adb.WirelessADBManager
import com.ridepilot.app.service.touch.TouchInteractionManager

/**
 * Lightweight application-wide dependency container shared across Activities and Services.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val dbHelper = RidePilotDatabaseHelper(appContext)
    private val postgresSyncGateway = HttpPostgresSyncGateway()

    val apiClient = RidePilotApiClient()
    val preferencesRepository = DriverPreferencesRepository(appContext)
    val rideRepository = RideRepository(dbHelper, postgresSyncGateway)
    val paymentGateway: PaymentGateway = BackendUpiPaymentGateway(apiClient)
    val touchInteractionManager: TouchInteractionManager = TouchInteractionManager.getInstance()
    val wirelessAdbManager: WirelessADBManager = WirelessADBManager.getInstance()
}
