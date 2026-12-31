package io.github.semuyi.hyperkit.hook.securitycenter

import android.content.Context
import android.content.res.Resources
import android.text.format.DateUtils
import android.view.View
import android.widget.TextView
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime
import java.lang.reflect.Modifier
import java.util.Locale

/**
 * Power usage ranking: richer per-app subtitle and a separate screen power entry.
 * Missing statistics are simply left out of the line.
 */
internal class UsageHooks(
    private val loader: ClassLoader,
    private val ui: UiRuntime,
    private val flags: ScFlags,
) {
    fun install() {
        usageRows()
        screenRow()
    }

    private fun usageRows() {
        ui.optionalHook(loader, ScTargets.USAGE_ITEM, "c", 4) { chain ->
            val result = chain.proceed()
            if (flags.on(Config.KEY_DETAILED_USAGE)) {
                ui.safely { updateRow(chain.thisObject, chain.getArg(0), chain.getArg(1) as? Double ?: 0.0) }
            }
            result
        }
    }

    private fun updateRow(item: Any, data: Any?, total: Double) {
        if (data == null) return
        val itemView = item.fieldValue("itemView") as? View ?: return
        val context = itemView.context
        val res = ModuleResources.get(context) ?: return
        var text: String? = null
        flags.run(Config.KEY_DETAILED_USAGE) { text = buildSubtitle(res, data, total) }
        val subtitle = itemView.findViewById<TextView>(android.R.id.text1) ?: return
        if (text != null) subtitle.text = text
    }

    private fun buildSubtitle(res: Resources, data: Any, total: Double): String? {
        val value = data.fieldValue("value") as? Double ?: 0.0
        val parts = ArrayList<String>()
        if (total > 0.0 && value > 0.0) {
            val percent = String.format(Locale.getDefault(), "%.2f", value / total * 100.0)
            parts += res.getString(R.string.sc_usage_percent, percent)
        }
        if (value > 0.0) {
            parts += res.getString(R.string.sc_usage_estimate, String.format(Locale.getDefault(), "%.2f", value))
        }
        // Screen time reported by the system. Foreground and background split uses the
        // counters kept by the battery statistics service; absent counters stay empty.
        val usageTime = data.fieldValue("usageTime") as? Long ?: 0L
        val foreground = data.fieldValue("cpuFgTime") as? Long ?: 0L
        val background = usageTime - foreground
        if (foreground > 0L) {
            parts += res.getString(R.string.sc_usage_foreground, formatDuration(foreground))
        }
        if (background > 0L) {
            parts += res.getString(R.string.sc_usage_background, formatDuration(background))
        }
        if (parts.isEmpty()) return null
        return parts.joinToString(res.getString(R.string.sc_usage_separator))
    }

    private fun formatDuration(milliseconds: Long): String =
        DateUtils.formatElapsedTime(milliseconds / 1000L)

    /** Adds the screen drain item as its own leading line when the ranking data contains it. */
    private fun screenRow() {
        ui.optionalHook(loader, ScTargets.POWER_RANK_HELPER, "k", 2) { chain ->
            val result = chain.proceed()
            if (flags.on(Config.KEY_DETAILED_USAGE)) {
                ui.safely {
                    val output = result as? MutableList<*>
                    if (output != null && output.none { item ->
                            item != null && item.fieldValue("drainType") as? Int == ScTargets.DRAIN_TYPE_SCREEN
                        }
                    ) {
                        val screen = findScreenData()
                        if (screen != null) {
                            @Suppress("UNCHECKED_CAST")
                            (output as MutableList<Any?>).add(0, screen)
                        }
                    }
                }
            }
            result
        }
    }

    /** The ranking helper keeps the screen item in one of its static usage lists. */
    private fun findScreenData(): Any? {
        val helper = runCatching { loader.loadClass(ScTargets.RANK_HELPER) }.getOrNull() ?: return null
        for (field in helper.declaredFields) {
            if (!Modifier.isStatic(field.modifiers) || !List::class.java.isAssignableFrom(field.type)) continue
            field.isAccessible = true
            val items = runCatching { field.get(null) as? List<*> }.getOrNull() ?: continue
            val screen = items.firstOrNull { item ->
                item != null && item.fieldValue("drainType") as? Int == ScTargets.DRAIN_TYPE_SCREEN
            }
            if (screen != null) return screen
        }
        return null
    }
}
