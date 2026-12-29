package io.github.semuyi.hyperkit.hook.systemui

import android.net.TrafficStats
import android.os.Handler
import android.os.Message
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import io.github.semuyi.hyperkit.config.SystemOption.SPEED_INTERVAL
import io.github.semuyi.hyperkit.config.SystemOption.SPEED_LINES
import java.lang.ref.WeakReference

internal class SpeedHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    // The stock handler owns collection and stops itself when speed or the status bar is hidden.
    private var background: WeakReference<Handler>? = null
    private var previous: Traffic? = null
    private var display: Pair<String, String>? = null
    private var changed = false
    private val delays = longArrayOf(0L, 500L, 1000L, 2000L, 3000L, 5000L, 8000L)

    fun install() {
        ui.after("$SB.policy.NetworkSpeedController\$5", "handleMessage", 1) { chain ->
            if ((chain.getArg(0) as Message).what != SAMPLE) return@after
            val handler = chain.thisObject as Handler
            if (background?.get() !== handler) background = WeakReference(handler)
            val delay = delays.getOrNull(ui[SPEED_INTERVAL]) ?: 0L
            if (delay > 0 && handler.hasMessages(SAMPLE)) {
                handler.removeMessages(SAMPLE)
                handler.sendEmptyMessageDelayed(SAMPLE, delay)
            }
            if (!ui.on(SPEED_LINES)) {
                previous = null
                return@after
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
        ui.after("$VIEWS.NetworkSpeedView", "updateNetworkSpeed\$1", 0) { chain ->
            if (ui.on(SPEED_LINES)) render(chain.thisObject as View)
        }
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

    private fun refresh() {
        val enabled = ui.on(SPEED_LINES)
        if (!enabled && !changed) return
        bar.view?.childrenOfType("$VIEWS.NetworkSpeedView")?.forEach { view ->
            if (enabled) render(view) else view.call("updateNetworkSpeed\$1")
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

    private companion object { const val SAMPLE = 200001 }
}
