package io.github.semuyi.hyperkit.hook

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.os.SystemClock
import io.github.semuyi.hyperkit.BuildConfig
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.FaultReceiver
import java.util.concurrent.ConcurrentHashMap

/** Track only failures inside a single identified feature, never a host's original method. */
internal class FailureCounter {
    private class Series(val signature: String, val since: Long, var count: Int = 1)
    private val attempts = mutableMapOf<String, Series>()
    private val suspended = ConcurrentHashMap.newKeySet<String>()

    fun paused(key: String) = suspended.contains(key)

    @Synchronized
    fun failed(key: String, signature: String, now: Long, site: String = key): Boolean {
        if (paused(key)) return false
        val series = attempts[site]
        if (series == null || series.signature != signature || now - series.since !in 0..30_000L) {
            attempts[site] = Series(signature, now)
            return false
        }
        if (++series.count < 3) return false
        attempts.remove(site)
        return suspended.add(key)
    }

    @Synchronized
    fun success(key: String) { attempts.remove(key) }

    @Synchronized
    fun retry(key: String?) {
        if (key == null) {
            attempts.clear()
            suspended.clear()
        } else {
            attempts.keys.removeAll { it == key || it.startsWith("$key/") }
            suspended.remove(key)
        }
    }
}

internal class FeatureGuard(
    private val preferences: SharedPreferences,
    private val report: (Throwable) -> Unit,
    private val onPause: (String) -> Unit = {},
) {
    private val counter = FailureCounter()
    @Volatile private var persisted = savedPauses()
    private fun savedPauses(): Set<String> = if (preferences.getBoolean(Config.KEY_AUTO_PAUSE, true)) {
        preferences.getStringSet(Config.KEY_PAUSED, null).orEmpty()
    } else emptySet()
    fun paused(key: String) = counter.paused(key) || key in persisted

    fun changed(key: String?): String? {
        if (key == null || key == Config.KEY_PAUSED || key == Config.KEY_AUTO_PAUSE) {
            persisted = savedPauses()
            if (key == Config.KEY_PAUSED) return null
        }
        val target = when (key) {
            null, Config.KEY_AUTO_PAUSE -> null
            Config.KEY_RETRY -> preferences.getString(key, null)?.substringBefore('|') ?: return key
            else -> key
        }
        counter.retry(target)
        return target
    }

    fun run(key: String, site: String = key, action: () -> Unit): Boolean {
        if (paused(key)) return false
        try {
            action()
            counter.success(site)
            return true
        } catch (error: Throwable) {
            val cause = error.cause ?: error
            val signature = "${cause.javaClass.name}:${cause.stackTrace.firstOrNull()}"
            if (preferences.getBoolean(Config.KEY_AUTO_PAUSE, true) &&
                counter.failed(key, signature, SystemClock.elapsedRealtime(), site)
            ) {
                try {
                    onPause(key)
                } catch (failure: Throwable) {
                    reportSafely(failure)
                }
                // Only a feature identifier crosses the process boundary.
                try {
                    val app = Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication").invoke(null) as Application
                    app.sendBroadcast(
                        Intent().setComponent(ComponentName(BuildConfig.APPLICATION_ID, FaultReceiver::class.java.name))
                            .putExtra(FaultReceiver.KEY, key),
                    )
                } catch (failure: Throwable) {
                    // Continue to enforce the in-process pause when the app is unavailable.
                    reportSafely(failure)
                }
            }
            reportSafely(error)
            return false
        }
    }

    private fun reportSafely(error: Throwable) {
        try {
            report(error)
        } catch (_: Throwable) {
            // A failing logger must not abort the host callback.
        }
    }
}
