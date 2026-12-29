package io.github.semuyi.hyperkit

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.FaultReceiver
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

class App : Application(), XposedServiceHelper.OnServiceListener {
    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        xposed = service
        try {
            FaultReceiver.sync(this, service.getRemotePreferences(Config.GROUP))
        } catch (_: RuntimeException) {
            // A disconnected service will be synchronized on its next bind.
        }
    }

    override fun onServiceDied(service: XposedService) {
        if (xposed === service) xposed = null
    }

    companion object {
        /** Also null during startup, before the framework delivers its binder. */
        var xposed by mutableStateOf<XposedService?>(null)
            private set
    }
}
