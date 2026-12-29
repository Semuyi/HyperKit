package io.github.semuyi.hyperkit.hook.systemui

import android.view.View
import android.view.ViewGroup
import io.github.semuyi.hyperkit.config.SystemOption.*
import java.util.WeakHashMap

/** Only change the standard portrait grid. Cards, sliders and headers keep their stock widths. */
internal class PanelHooks(private val ui: UiRuntime, private val plugin: PluginHooks) {
    private val panels = WeakHashMap<Any, Int>()
    private val layouts = WeakHashMap<Any, Int>()
    private val modified = WeakHashMap<Any, Boolean>()
    private val carriers = WeakHashMap<View, Int>()
    private val columns get() = if (ui.detached) 0 else panelColumns(ui[TILE_COLUMNS])
    private val grid = TileGrid(ui)

    fun install() {
        ui.after("$UI.controlcenter.shade.ControlCenterHeaderController", "updateControlViewAlpha", 0) {
            if (ui.on(HIDE_CARRIER)) hide(it.thisObject!!.read("carrierLayout") as View)
        }
        ui.after("$UI.controlcenter.shade.ControlCenterHeaderController", "updateCarrierAndPrivacyVisible", 2) {
            if (ui.on(HIDE_CARRIER)) hide(it.thisObject!!.read("carrierLayout") as View)
        }
        ui.after(CARRIER, "onMeasure", 2) {
            if (ui.on(HIDE_CARRIER)) hide(it.thisObject as View)
        }
        plugin.hook(MANAGER, "measureChild", 3) { chain ->
            val tile = chain.getArg(0) as View
            if (columns <= 4 || tile.javaClass.name != TILE) return@hook chain.proceed()
            val list = chain.thisObject?.read("mRecyclerView") as? ViewGroup ?: return@hook chain.proceed()
            val count = panels[list.call("getAdapter")] ?: return@hook chain.proceed()
            val lp = tile.layoutParams
            val oldHeight = lp.height
            val size = tile.read("containerHeight") as Int
            if (size <= 0 || oldHeight < size) return@hook chain.proceed()
            // Match row pitch to tile width. A visible label keeps its own measured height.
            lp.height = oldHeight - size + tilePitch(size, count)
            try {
                chain.proceed()
            } finally {
                lp.height = oldHeight
            }
        }
        plugin.after(MANAGER, "onLayoutChildren", 2) {
            if (columns != 0) {
                val list = it.thisObject?.read("mRecyclerView") as? ViewGroup
                if (list != null && list.javaClass.name == "$CENTER.widget.MainPanelRecyclerView") {
                    val adapter = list.call("getAdapter")
                    if (adapter != null && adapter in layouts) grid.watch(list, layouts[adapter] ?: 0)
                }
            }
        }
        plugin.hook("$ADAPTER\$layoutManager\$1\$1", "getSpanSize", 1) { chain ->
            val normal = chain.proceed() as Int
            if (panels.isEmpty()) return@hook normal
            val adapter = chain.thisObject!!.read("this\$0") ?: return@hook normal
            val count = panels[adapter] ?: 0
            if (count == 0) return@hook normal
            val item = if (normal == 1) itemAt(adapter, chain.getArg(0) as Int) else null
            val tile = item?.javaClass?.name == "$PANEL.qs.QSRecord" && item.read("isCard") == false
            panelSpan(normal, count, tile)
        }
        plugin.hook("$PANEL.qs.EditButtonController", "getListItems", 0) { chain ->
            if (ui.on(HIDE_EDIT)) arrayListOf<Any>() else chain.proceed()
        }
        plugin.hook(ADAPTER, "notifyChanged", 2) { chain ->
            val adapter = chain.thisObject!!
            panels.remove(adapter)
            val result = chain.proceed()
            ui.safely {
                modified[adapter] = columns != 0 || ui.on(HIDE_EDIT)
                configure(adapter)
            }
            result
        }
        plugin.after(ADAPTER, "changeItemVisible", 3) { chain ->
            val adapter = chain.thisObject!!
            if (chain.getArg(0) == true && adapter !in modified && (columns != 0 || ui.on(HIDE_EDIT))) {
                ui.main.post { if (!ui.detached) ui.safely { refresh(adapter) } }
            }
        }
        ui.after(CARRIER, "onAttachedToWindow", 0) { if (ui.on(HIDE_CARRIER)) hide(it.thisObject as View) }
        ui.watch(HIDE_CARRIER) {
            restoreCarriers()
            if (ui.on(HIDE_CARRIER)) ui.windows().forEach { root ->
                root.childrenOfType(CARRIER).forEach(::hide)
            }
        }
        ui.watch(TILE_COLUMNS, HIDE_EDIT) {
            grid.clear()
            if (columns == 0 && !ui.on(HIDE_EDIT) && modified.none { it.value }) return@watch
            val adapters = modified.keys.toMutableSet()
            ui.windows().forEach { root ->
                root.childrenOfType("$CENTER.widget.MainPanelRecyclerView").forEach {
                    val adapter = it.call("getAdapter")
                    if (adapter?.javaClass?.name == ADAPTER) adapters.add(adapter)
                }
            }
            adapters.forEach { adapter -> ui.safely { refresh(adapter) } }
        }
        ui.onDispose {
            grid.clear()
            restoreCarriers()
            modified.filterValues { it }.keys.forEach { adapter -> ui.safely { refresh(adapter) } }
        }
    }

    private fun hide(view: View) {
        if (view.named("normal_control_center_carrier_layout") !== view || view.visibility != View.VISIBLE) return
        carriers[view] = view.visibility
        view.visibility = View.INVISIBLE
    }

    private fun restoreCarriers() {
        carriers.forEach { (view, visibility) -> if (view.visibility == View.INVISIBLE) view.visibility = visibility }
        carriers.clear()
    }

    private fun itemAt(adapter: Any, index: Int): Any? {
        var position = index
        if (position < 0) return null
        for (items in (adapter.read("contentMap") as Map<*, *>).values) {
            val list = items as? List<*> ?: continue
            if (position < list.size) return list[position]
            position -= list.size
        }
        return null
    }

    // On some builds ART inlines MainPanelAdapter.setSpan(). Work after notifyChanged,
    // which also covers the transitions between the editing and normal layouts.
    private fun configure(adapter: Any) {
        val list = adapter.read("recyclerView") as? ViewGroup ?: return
        val count = if (columns != 0 && adapter.read("span") == 4 &&
            (adapter.read("mode") as? Enum<*>)?.name == "NORMAL" &&
            (adapter.read("style") as? Enum<*>)?.name == "VERTICAL"
        ) columns else 0
        layouts[adapter] = count
        grid.watch(list, count)
        if (count == 0) return
        val manager = adapter.read("layoutManager") ?: return
        val lookup = manager.call("getSpanSizeLookup") ?: return
        panels[adapter] = count
        try {
            // Out-of-range positions are full-width. Check that the lookup hook is active
            // before resizing the manager, otherwise cards and sliders would shrink too.
            val size = lookup.javaClass.getMethod("getSpanSize", Int::class.javaPrimitiveType)
                .apply { isAccessible = true }.invoke(lookup, -1)
            if (size != count * 4) {
                panels.remove(adapter)
                return
            }
            lookup.call("invalidateSpanGroupIndexCache")
            manager.javaClass.getMethod("setSpanCount", Int::class.javaPrimitiveType).invoke(manager, count * 4)
            adapter.write("span", count * 4)
        } catch (e: Throwable) {
            panels.remove(adapter)
            throw e
        }
    }

    private fun refresh(adapter: Any) {
        val view = adapter.read("recyclerView") as? ViewGroup ?: return
        if (view.call("isComputingLayout") == true) {
            if (!ui.detached) ui.main.postDelayed({ if (!ui.detached) ui.safely { refresh(adapter) } }, 48L)
            return
        }
        adapter.javaClass.getMethod("notifyChanged", Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            .invoke(adapter, false, false)
        if (!ui.detached) grid.watch(view, layouts[adapter] ?: 0)
        view.requestLayout()
    }

    private companion object {
        const val CARRIER = "$UI.controlcenter.shade.MiuiCarrierTextLayout"
        const val MANAGER = "androidx.recyclerview.widget.GridLayoutManager"
        const val CENTER = "miui.systemui.controlcenter"
        const val PANEL = "$CENTER.panel.main"
        const val ADAPTER = "$PANEL.recyclerview.MainPanelAdapter"
    }
}

internal const val TILE = "miui.systemui.controlcenter.qs.tileview.QSTileItemView"
internal fun tilePitch(stock: Int, columns: Int) = if (columns > 4) (stock * 4 + columns / 2) / columns else stock

internal fun panelColumns(value: Int) = when (value) { 1 -> 3; 2 -> 5; 3 -> 6; else -> 0 }

// 4 × columns is divisible both by four (the original card grid) and by the requested tile count.
internal fun panelSpan(original: Int, columns: Int, tile: Boolean): Int = when {
    columns == 0 -> original
    tile -> 4
    else -> original.coerceIn(1, 4) * columns
}
