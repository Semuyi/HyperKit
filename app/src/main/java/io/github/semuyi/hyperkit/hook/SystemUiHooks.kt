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
import io.github.semuyi.hyperkit.hook.systemui.SB
import io.github.semuyi.hyperkit.hook.systemui.SpeedHooks
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime
import io.github.semuyi.hyperkit.hook.systemui.read
import io.github.semuyi.hyperkit.hook.systemui.write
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
    private var modernUpdate: java.lang.reflect.Method? = null
    private var legacyHooks = false

    fun specs(): List<HookSpec> {
        ui.safely {
            setupMobileIcons()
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
    private var legacyLambda: Any? = null
    private var legacyAdapter: Any? = null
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

    private fun setupMobileIcons() {
        val update = ui.methodOrNull(
            "$SB.phone.ui.StatusBarIconControllerImpl",
            "setNewMobileIconSubIds",
            1,
        )
        if (update != null && update.parameterTypes.singleOrNull() == List::class.java) {
            modernUpdate = update
            ui.hooks += HookSpec("systemui.mobileIcons", update, ::onMobileIcons)
            return
        }
        val adapterLambda = "$SB.pipeline.mobile.ui.MobileUiAdapter\$start\$1\$1"
        val legacy = ui.methodOrNull(adapterLambda, "invokeSuspend", 1)
        if (legacy != null) {
            legacyHooks = true
            ui.hook(legacy, ::onLegacyMobileIcons)
            return
        }
        ui.missing(
            "mobile icon filtering",
            "$SB.phone.ui.StatusBarIconControllerImpl#setNewMobileIconSubIds/1",
            "$adapterLambda#invokeSuspend/1",
        )
    }

    @Synchronized
    private fun observe(instance: Any) {
        if (context != null || detached) return
        val app = (runCatching { instance.read("mContext") }.getOrNull() as? Context)?.applicationContext ?: return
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

    /** HyperOS 3: MobileUiAdapter passes the subscription list to a suspend lambda before drawing. */
    private fun onLegacyMobileIcons(chain: Chain): Any? {
        val lambda = chain.thisObject ?: return chain.proceed()
        val ids = runCatching { lambda.read("L\$0") as? List<*> }.getOrNull() ?: return chain.proceed()
        if (detached || ids.any { it !is Int }) return chain.proceed()
        val visible = runCatching {
            allIds = ids.filterIsInstance<Int>()
            legacyLambda = lambda
            val adapter = lambda.read("this\$0") ?: error("MobileUiAdapter is unavailable")
            legacyAdapter = adapter
            adapter.read("iconController")?.let {
                icons.bind(it)
                observe(it)
            }
            selection()
        }.onFailure(report).getOrDefault(allIds)
        displayed = visible
        if (visible != allIds) {
            val wrote = runCatching { lambda.write("L\$0", ArrayList(visible)) }.onFailure(report).isSuccess
            if (!wrote) displayed = allIds
        }
        return chain.proceed()
    }

    /** Re-enter the hooked controller with the full list, including when switching the feature off. */
    private fun refresh() {
        if (detached) return
        if (legacyHooks) {
            refreshLegacy()
            return
        }
        val instance = controller ?: return
        val update = modernUpdate ?: return
        runCatching {
            if (selection() != displayed) update.invoke(instance, ArrayList(allIds))
        }.onFailure(report)
    }

    private fun refreshLegacy() {
        if (selection() == displayed) return
        val lambda = legacyLambda ?: return
        val adapter = legacyAdapter ?: return
        runCatching {
            // Bypass the adapter's duplicate suppression so a preference change re-sends the list.
            adapter.write("lastValue", null)
            val created = lambda.javaClass.declaredMethods
                .firstOrNull { it.name == "create" && it.parameterCount == 2 }
                ?.apply { isAccessible = true }
                ?.invoke(lambda, ArrayList(allIds), null) ?: return
            created.javaClass.declaredMethods
                .firstOrNull { it.name == "invokeSuspend" && it.parameterCount == 1 }
                ?.apply { isAccessible = true }
                ?.invoke(created, Unit)
        }.onFailure(report)
    }

    @Synchronized
    fun detach(): Any? {
        detached = true
        ui.stop()
        runCatching { context?.unregisterReceiver(dataChanged) }.onFailure(report)
        return when {
            legacyHooks -> legacyLambda?.let {
                arrayOf("legacy", it, legacyAdapter, allIds.toIntArray(), displayed.toIntArray())
            }
            else -> controller?.let {
                arrayOf("modern", it, allIds.toIntArray(), displayed.toIntArray())
            }
        }
    }

    fun restore(state: Any?) {
        ui.start()
        val saved = state as? Array<*> ?: return
        ui.main.post {
            if (detached) return@post
            when (saved.firstOrNull()) {
                "modern" -> {
                    val instance = saved.getOrNull(1) ?: return@post
                    val ids = saved.getOrNull(2) as? IntArray ?: return@post
                    val shown = saved.getOrNull(3) as? IntArray ?: ids
                    if (controller == null && !legacyHooks) {
                        runCatching {
                            controller = instance
                            allIds = ids.toList()
                            displayed = shown.toList()
                            observe(instance)
                            icons.bind(instance)
                            if (selection() != displayed) modernUpdate?.invoke(instance, ArrayList(allIds))
                        }.onFailure(report)
                    }
                }
                "legacy" -> {
                    val lambda = saved.getOrNull(1) ?: return@post
                    val adapter = saved.getOrNull(2) ?: return@post
                    val ids = saved.getOrNull(3) as? IntArray ?: return@post
                    val shown = saved.getOrNull(4) as? IntArray ?: ids
                    if (legacyLambda == null && legacyHooks) {
                        runCatching {
                            legacyLambda = lambda
                            legacyAdapter = adapter
                            allIds = ids.toList()
                            displayed = shown.toList()
                            adapter.read("iconController")?.let {
                                icons.bind(it)
                                observe(it)
                            }
                            refreshLegacy()
                        }.onFailure(report)
                    }
                }
                else -> {
                    // Saved state from an older module generation: [controller, ids].
                    val instance = saved.getOrNull(0) ?: return@post
                    val ids = saved.getOrNull(1) as? IntArray ?: return@post
                    if (controller == null && !legacyHooks) {
                        runCatching { modernUpdate?.invoke(instance, ids.toMutableList()) }.onFailure(report)
                    }
                }
            }
        }
    }
}
