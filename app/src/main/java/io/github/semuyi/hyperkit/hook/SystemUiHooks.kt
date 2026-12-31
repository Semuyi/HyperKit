package io.github.semuyi.hyperkit.hook

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.telephony.SubscriptionManager
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.SystemOption.HIDE_SLOT
import io.github.semuyi.hyperkit.config.dataSimOnly
import io.github.semuyi.hyperkit.hook.systemui.BatteryHooks
import io.github.semuyi.hyperkit.hook.systemui.BarLayoutHooks
import io.github.semuyi.hyperkit.hook.systemui.GestureHooks
import io.github.semuyi.hyperkit.hook.systemui.LockHooks
import io.github.semuyi.hyperkit.hook.systemui.TileHooks
import io.github.semuyi.hyperkit.hook.systemui.SliderHooks
import io.github.semuyi.hyperkit.hook.systemui.PanelHooks
import io.github.semuyi.hyperkit.hook.systemui.IslandHooks
import io.github.semuyi.hyperkit.hook.systemui.ContrastHooks
import io.github.semuyi.hyperkit.hook.systemui.ClockHooks
import io.github.semuyi.hyperkit.hook.systemui.IconHooks
import io.github.semuyi.hyperkit.hook.systemui.PluginHooks
import io.github.semuyi.hyperkit.hook.systemui.NotificationHooks
import io.github.semuyi.hyperkit.hook.systemui.PhoneBar
import io.github.semuyi.hyperkit.hook.systemui.SignalHooks
import io.github.semuyi.hyperkit.hook.systemui.SpeedHooks
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime
import io.github.libxposed.api.XposedInterface.Chain

/** Filter the icon controller's presentation list only. Telephony and QS keep all subscriptions. */
internal class SystemUiHooks(
    loader: ClassLoader,
    private val prefs: SharedPreferences,
    installLateHook: (HookSpec) -> Unit,
    private val report: (Throwable) -> Unit,
) {
    private val ui = UiRuntime(loader, prefs, report)
    private val plugin = PluginHooks(ui, installLateHook)
    private val bar = PhoneBar(ui)
    private val icons = IconHooks(ui, bar)
    private val type by lazy { loader.loadClass("com.android.systemui.statusbar.phone.ui.StatusBarIconControllerImpl") }
    private val update by lazy { type.getDeclaredMethod("setNewMobileIconSubIds", List::class.java).apply { isAccessible = true } }
    private val contextField by lazy { type.getDeclaredField("mContext").apply { isAccessible = true } }

    fun specs(): List<HookSpec> {
        ui.safely {
            ui.hooks += HookSpec("systemui.mobileIcons", update, ::onMobileIcons)
            ui.onChange { if (it == null || it == Config.KEY_DATA_SIM_ONLY || it == HIDE_SLOT.key) refresh() }
        }
        ui.safely { bar.install() }
        ui.safely { NotificationHooks(ui).install() }
        ui.safely { ClockHooks(ui, bar).install() }
        ui.safely { icons.install() }
        ui.safely { SignalHooks(ui, bar).install() }
        ui.safely { SpeedHooks(ui, bar).install() }
        ui.safely { BatteryHooks(ui, bar).install() }
        ui.safely { BarLayoutHooks(ui, bar).install() }
        ui.safely { GestureHooks(ui).install() }
        ui.safely { LockHooks(ui, bar).install() }
        ui.safely { TileHooks(ui, bar).install() }
        ui.safely { SliderHooks(ui, plugin).install() }
        ui.safely { PanelHooks(ui, plugin).install() }
        ui.safely { IslandHooks(ui, bar, plugin).install() }
        ui.safely { ContrastHooks(ui, bar).install() }
        ui.safely { plugin.install() }
        return ui.hooks
    }

    private var controller: Any? = null
    private var allIds = emptyList<Int>()
    private var displayed = emptyList<Int>()
    private var context: Context? = null
    @Volatile private var detached = false

    private val dataChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Re-read the system value instead of trusting broadcast extras.
            refresh()
        }
    }

    @Synchronized
    private fun observe(instance: Any) {
        if (context != null || detached) return
        val app = (contextField.get(instance) as Context).applicationContext
        app.registerReceiver(
            dataChanged,
            IntentFilter("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED"),
            Context.RECEIVER_EXPORTED,
        )
        context = app
    }

    private fun selection(): List<Int> {
        val ids = allIds
        var visible = ids
        val hidden = ui[HIDE_SLOT]
        if (hidden in 1..2) {
            ui.safely(HIDE_SLOT) { visible = ids.filterNot { SubscriptionManager.getSlotIndex(it) == hidden - 1 } }
        } else if (ids.size > 1 && prefs.dataSimOnly) {
            ui.guard.run(Config.KEY_DATA_SIM_ONLY) {
                visible = visibleMobileSubscriptions(ids, SubscriptionManager.getDefaultDataSubscriptionId())
            }
        }
        return visible
    }

    private fun onMobileIcons(chain: Chain): Any? {
        val instance = chain.thisObject ?: return chain.proceed()
        val ids = chain.getArg(0) as? List<*> ?: return chain.proceed()
        if (detached || ids.any { it !is Int }) return chain.proceed()
        val visible = runCatching {
            // SystemUI reverses its input in place. Never let it mutate the saved source list.
            allIds = ids.filterIsInstance<Int>()
            controller = instance
            icons.bind(instance)
            observe(instance)
            selection()
        }.onFailure(report).getOrDefault(allIds)
        displayed = visible
        return if (visible == allIds) chain.proceed() else chain.proceed(arrayOf(ArrayList(visible)))
    }

    /** Re-enter the hooked controller with the full list, including when switching the feature off. */
    private fun refresh() {
        val instance = controller ?: return
        if (detached) return
        runCatching {
            if (selection() != displayed) update.invoke(instance, ArrayList(allIds))
        }.onFailure(report)
    }

    @Synchronized
    fun detach(): Array<Any>? {
        detached = true
        ui.stop()
        runCatching { context?.unregisterReceiver(dataChanged) }.onFailure(report)
        return controller?.let { arrayOf(it, allIds.toIntArray()) }
    }

    fun restore(state: Any?) {
        ui.start()
        val saved = state as? Array<*> ?: return
        val instance = saved.getOrNull(0) ?: return
        val ids = saved.getOrNull(1) as? IntArray ?: return
        ui.main.post {
            if (!detached && controller == null) {
                runCatching { update.invoke(instance, ids.toMutableList()) }.onFailure(report)
            }
        }
    }
}
