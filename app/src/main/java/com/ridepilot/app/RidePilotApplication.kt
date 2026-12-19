package com.ridepilot.app

import android.app.Application
import com.ridepilot.app.core.di.AppContainer
import com.ridepilot.app.service.NotificationChannels

class RidePilotApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationChannels.ensureCreated(this)
    }
}
