package io.github.semuyi.hyperkit.hook.systemui

import android.net.TrafficStats
import android.os.Handler
import android.os.Message
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import io.github.semuyi.hyperkit.config.SystemOption.SPEED_INTERVAL
import io.github.semuyi.hyperkit.config.SystemOption.SPEED_LINES
import io.github.libxposed.api.XposedInterface.Chain
import java.lang.ref.WeakReference

internal class SpeedHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    // The stock handler owns collection and stops itself when speed or the status bar is hidden.
    private var background: WeakReference<Handler>? = null
    private var previous: Traffic? = null
    private var display: Pair<String, String>? = null
    private var changed = false
    private val delays = longArrayOf(0L, 500L, 1000L, 2000L, 3000L, 5000L, 8000L)

    fun install() {
        val controllers = listOf("$SB.policy.NetworkSpeedController\$5", "$SB.policy.NetworkSpeedController\$4")
        val handler = controllers.firstNotNullOfOrNull { ui.methodOrNull(it, "handleMessage", 1) }
        if (handler == null) {
            ui.missing("network speed sampling", *controllers.toTypedArray())
        } else {
            ui.after(handler, ::sample)
        }
        var rendered = 0
        for (name in UPDATE_METHODS) {
            if (ui.afterIfPresent("$VIEWS.NetworkSpeedView", name, 0) { chain ->
                    if (ui.on(SPEED_LINES)) ui.safely { render(chain.thisObject as View) }
                }) rendered++
        }
        if (rendered == 0) ui.missing("network speed rendering", *UPDATE_METHODS)
        ui.watch(SPEED_LINES, SPEED_INTERVAL) {
            if (!ui.on(SPEED_LINES)) display = null
            refresh()
            val handler = background?.get() ?: return@watch
            handler.post {
                if (!ui.detached && handler.hasMessages(SAMPLE)) {
                    handler.removeMessages(SAMPLE)
                    handler.sendEmptyMessage(SAMPLE)
                }
            }
        }
        ui.onDispose { refresh() }
    }

    private fun sample(chain: Chain) {
        if ((chain.getArg(0) as? Message)?.what != SAMPLE) return
        val handler = chain.thisObject as? Handler ?: return
        if (background?.get() !== handler) background = WeakReference(handler)
        val delay = delays.getOrNull(ui[SPEED_INTERVAL]) ?: 0L
        if (delay > 0 && handler.hasMessages(SAMPLE)) {
            handler.removeMessages(SAMPLE)
            handler.sendEmptyMessageDelayed(SAMPLE, delay)
        }
        if (!ui.on(SPEED_LINES)) {
            previous = null
            return
        }
        val sample = Traffic(SystemClock.elapsedRealtime(), TrafficStats.getTotalTxBytes(), TrafficStats.getTotalRxBytes())
        val lines = sample.speedsSince(previous)
        previous = sample
        if (lines != null) ui.main.post {
            if (ui.on(SPEED_LINES)) ui.safely {
                display = lines
                refresh()
            }
        }
    }

    private fun refresh() {
        val enabled = ui.on(SPEED_LINES)
        if (!enabled && !changed) return
        bar.view?.childrenOfType("$VIEWS.NetworkSpeedView")?.forEach { view ->
            if (enabled) render(view) else ui.safely { ui.invokeAny(view, *UPDATE_METHODS) }
        }
        changed = enabled
    }

    private fun render(view: View) {
        if (!view.hasParent(BAR)) return
        val lines = display ?: return
        val up = view.read("mNetworkSpeedNumberText") as? TextView ?: return
        val down = view.read("mNetworkSpeedUnitText") as? TextView ?: return
        if (!up.text.contentEquals(lines.first)) up.text = lines.first
        if (!down.text.contentEquals(lines.second)) down.text = lines.second
        view.contentDescription = lines.first + " " + lines.second
        changed = true
    }

    private companion object {
        const val SAMPLE = 200001
        val UPDATE_METHODS = arrayOf("updateNetworkSpeed\$1", "updateNetworkSpeed")
    }
}
