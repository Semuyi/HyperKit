package io.github.semuyi.hyperkit.hook.systemui

import android.app.KeyguardManager
import android.os.SystemClock
import android.provider.Settings
import io.github.semuyi.hyperkit.config.TileAction
import io.github.semuyi.hyperkit.config.TileRequests

internal class TileHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    fun install() {
        val requests = TileRequests(SystemClock.elapsedRealtime())
        ui.onChange { key ->
            // Never act on the initial preference snapshot, reload or a general refresh.
            val action = TileAction.entries.firstOrNull { it.request == key } ?: return@onChange
            val desired = requests.consume(
                action, ui.prefs.getLong(action.request, 0), SystemClock.elapsedRealtime(),
            ) ?: return@onChange
            val context = bar.view?.context ?: return@onChange
            if (context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false) return@onChange
            when (action) {
                TileAction.FIVE_G -> setFiveG(desired)
                TileAction.SUNLIGHT -> Settings.System.putInt(context.contentResolver, action.setting, if (desired) 1 else 0)
            }
        }
    }

    private fun setFiveG(enabled: Boolean) {
        val type = ui.loader.loadClass("miui.telephony.TelephonyManager")
        val phone = type.getMethod("getDefault").invoke(null) ?: return
        if (type.getMethod("isFiveGCapable").invoke(phone) != true) return
        if (type.getMethod("isUserFiveGEnabled").invoke(phone) == enabled) return
        type.getMethod("setUserFiveGEnabled", Boolean::class.javaPrimitiveType).invoke(phone, enabled)
    }
}
