package io.github.semuyi.hyperkit.hook.systemui

import android.graphics.Matrix
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.Placement
import java.util.EnumMap
import java.util.IdentityHashMap

/** Leave the icon container's translation, slot ordering and visibility under SystemUI control. */
internal class BarLayoutHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    private val targets = setOf(
        LayoutTarget.SPEED, LayoutTarget.WIFI_BADGE, LayoutTarget.BATTERY_DIGITS, LayoutTarget.PERCENT_MARK,
    )
    private val bindings = EnumMap<LayoutTarget, BarTransform>(LayoutTarget::class.java)
    private val overflow = IconOverflow()
    private var root: View? = null
    private val listener = ViewTreeObserver.OnGlobalLayoutListener {
        if (!ui.detached) ui.safely { applyLayout() }
    }

    fun install() {
        bar.observe { attach() }
        ui.watch(layouts = targets) { attach() }
        ui.onDispose { clear() }
    }

    private fun clear() {
        root?.viewTreeObserver?.let { if (it.isAlive) it.removeOnGlobalLayoutListener(listener) }
        root = null
        releaseBindings()
    }

    private fun releaseBindings() {
        bindings.values.forEach { ui.safely { it.restore() } }
        bindings.clear()
        overflow.restore()
    }

    private fun attach() {
        clear()
        if (targets.all { ui[it] == it.defaults }) return
        val view = bar.view ?: return
        root = view
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        applyLayout()
    }

    private fun applyLayout() {
        val host = root ?: return
        // Recycled icon groups can share a clipping parent. Restore them as a group before rebinding.
        if (bindings.values.any { !it.view.isAttachedToWindow }) releaseBindings()
        for (target in targets) {
            val layout = ui[target]
            if (layout == target.defaults) continue
            ui.guard.run(target.key) {
                val binding = bindings[target]
                if (binding != null) {
                    binding.apply()
                    return@run
                }
                val view = when (target) {
                    LayoutTarget.SPEED -> host.childrenOfType("$VIEWS.NetworkSpeedView").firstOrNull()
                    LayoutTarget.WIFI_BADGE -> host.named("wifi_standard")
                    LayoutTarget.BATTERY_DIGITS -> host.read("mBattery")?.read("mBatteryPercentView") as? View
                    LayoutTarget.PERCENT_MARK -> host.read("mBattery")?.read("mBatteryPercentMarkView") as? View
                    else -> null
                } ?: return@run
                val p = layout.normal
                if (p.x != 0 || p.y != 0 || p.scale > 100) overflow.allow(view, host)
                BarTransform(view, layout.normal).also { bindings[target] = it }.apply()
            }
        }
    }
}

/** The nested Wi-Fi and battery slots normally crop any part moved past their original bounds. */
internal class IconOverflow {
    private class State(group: ViewGroup) {
        val children = group.clipChildren
        val padding = group.clipToPadding
    }

    private val groups = IdentityHashMap<ViewGroup, State>()

    fun allow(view: View, bar: View) {
        var group = view.parent as? ViewGroup
        while (group != null && group !== bar) {
            if (group in groups || (bar.width > 0 && group.width >= bar.width)) break
            groups[group] = State(group)
            group.clipChildren = false
            group.clipToPadding = false
            if (group.javaClass.name == "$VIEWS.MiuiStatusIconContainer") break
            group = group.parent as? ViewGroup
        }
    }

    fun restore() {
        for ((group, state) in groups) {
            if (state.children) group.clipChildren = true
            if (state.padding) group.clipToPadding = true
        }
        groups.clear()
    }
}

/** Rebuild the matrix around the measured center whenever the text width or density changes. */
internal class BarTransform(val view: View, private val placement: Placement) {
    private val matrix = Matrix()
    private var applied = false

    fun apply() {
        if (view.width <= 0 || view.height <= 0) return
        val current = view.animationMatrix
        // A temporary ROM animation takes precedence. Do not remove it on reset.
        if (current != null && !current.isIdentity && (!applied || current != matrix)) return
        val density = view.resources.displayMetrics.density
        matrix.setScale(placement.factor, placement.factor, view.width / 2f, view.height / 2f)
        matrix.postTranslate(placement.x * density, placement.y * density)
        if (current != matrix) view.animationMatrix = matrix
        applied = true
    }

    fun restore() {
        if (applied && view.animationMatrix == matrix) view.animationMatrix = null
        applied = false
    }
}
