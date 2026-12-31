package io.github.semuyi.hyperkit.config

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.core.content.edit
import io.github.semuyi.hyperkit.App

/** Signature-protected in the manifest. Receives no notification text or error details. */
class FaultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(KEY) ?: return
        if (key !in barrage && key !in Config.SECURITY_KEYS && key !in Config.PORTAL_KEYS &&
            SystemOption.entries.none { it.key == key } && LayoutTarget.entries.none { it.key == key }) return
        val remote = runCatching { App.xposed?.getRemotePreferences(Config.GROUP) }.getOrNull()
        if (remote?.getBoolean(Config.KEY_AUTO_PAUSE, true) == false) return
        store(context).edit { putBoolean(key, true) }
        if (remote != null) sync(context, remote)
    }

    companion object {
        const val KEY = "feature"
        internal fun store(context: Context): SharedPreferences =
            context.getSharedPreferences("paused_features", Context.MODE_PRIVATE)

        internal fun sync(context: Context, remote: SharedPreferences, retry: String? = null) {
            val saved = store(context)
            if (!remote.getBoolean(Config.KEY_AUTO_PAUSE, true)) saved.edit { clear() }
            else if (retry != null) saved.edit { remove(retry) }
            val paused = saved.all.keys.toSet()
            if (retry == null && paused == remote.getStringSet(Config.KEY_PAUSED, null).orEmpty()) return
            remote.edit {
                putStringSet(Config.KEY_PAUSED, paused)
                if (retry != null) putString(Config.KEY_RETRY, "$retry|${SystemClock.elapsedRealtimeNanos()}")
            }
        }

        private val barrage = setOf(
            Config.KEY_FULL_TEXT, Config.KEY_STEADY_SPEED, Config.KEY_CLICK_BARRAGE, Config.KEY_PRIVATE_RECORDING,
            Config.KEY_PORTRAIT_AREA, Config.KEY_LANDSCAPE_AREA, Config.KEY_EXTRA_APPS, Config.KEY_DATA_SIM_ONLY,
        )
    }
}
