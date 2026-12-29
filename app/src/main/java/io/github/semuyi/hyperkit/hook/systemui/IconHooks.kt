package io.github.semuyi.hyperkit.hook.systemui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import io.github.semuyi.hyperkit.config.ICON_ORDER
import io.github.semuyi.hyperkit.config.SystemOption.*
import io.github.semuyi.hyperkit.config.defaultIcons
import io.github.semuyi.hyperkit.config.orderedIcons
import io.github.semuyi.hyperkit.config.slotOrder
import io.github.libxposed.api.XposedInterface.Chain
import java.util.WeakHashMap

internal class IconHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    private var controller: Any? = null
    private var initialOrder: List<String>? = null
    private val limits = WeakHashMap<ViewGroup, Int>()
    private var resettingLimit = false
    private var alarmHidden = false
    private var listening = false
    private var screenshotAlpha: Float? = null
    private val alarmTick = Runnable { ui.safely { updateAlarm() } }
    private val screenshotEnd = Runnable { ui.safely { restoreBar() } }
    private val visibilityOptions = arrayOf(HIDE_EMPTY, HIDE_HD, COMBINE_ALERTS, ALARM_WINDOW)

    fun install() {
        bar.observe { view ->
            if (!listening) {
                val app = view.context.applicationContext
                listening = true
                ui.receive(app, AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED, Intent.ACTION_TIME_CHANGED) {
                    if (ui.on(ALARM_WINDOW)) updateAlarm()
                }
                ui.receive(app, "miui.intent.TAKE_SCREENSHOT") {
                    if (ui.on(SCREENSHOT)) screenshot(it.getBooleanExtra("IsFinished", true))
                }
            }
            if (ui.on(ALARM_WINDOW)) updateAlarm()
            if (ui.on(NOTIFICATION_COUNT)) refreshLimits()
        }
        for (method in listOf("onMeasure", "onLayout")) {
            ui.hook("$VIEWS.MiuiStatusIconContainer", method, action = ::layout)
        }
        ui.watch(*visibilityOptions) { updateAlarm() }
        ui.watch(SCREENSHOT) { if (!ui.on(SCREENSHOT)) restoreBar() }
        ui.hook("$SB.phone.NotificationIconContainer", "setMaxIconsAmount", 1) { chain ->
            val view = chain.thisObject as ViewGroup
            if (resettingLimit || !view.hasParent(BAR)) return@hook chain.proceed()
            val original = chain.getArg(0) as Int
            limits[view] = original
            chain.proceed(arrayOf(count() ?: original))
        }
        ui.watch(NOTIFICATION_COUNT) { refreshLimits() }
        ui.onChange { key ->
            if (key == ICON_ORDER || key == SWAP_NETWORK.key) applyOrder()
        }
        ui.onDispose {
            restoreBar()
            refreshLimits()
            if (initialOrder != null) applyOrder()
            redrawGroups()
        }
    }

    fun bind(instance: Any) {
        if (controller === instance) return
        controller = instance
        initialOrder = null
        ui.main.post {
            if (!ui.detached) ui.safely {
                groups().forEach { bar.fromChild(it) }
                applyOrder()
            }
        }
    }

    private fun groups(): List<ViewGroup> = (controller?.read("mIconGroups") as? List<*>)?.mapNotNull {
        it?.read("mGroup") as? ViewGroup
    }.orEmpty()

    private fun redrawGroups() {
        groups().forEach { it.requestLayout() }
    }

    @Suppress("UNCHECKED_CAST")
    private fun applyOrder() {
        val saved = ui.prefs.getString(ICON_ORDER, null).orEmpty()
        val useCustom = !ui.detached && (saved.isNotEmpty() || ui.on(SWAP_NETWORK))
        if (!useCustom && initialOrder == null) return
        val slots = controller?.read("mStatusBarIconList")?.read("mSlots") as? MutableList<Any> ?: return
        val names = slots.map { it.read("mName") as String }
        if (initialOrder == null) initialOrder = names.filter { it in defaultIcons }
        val wanted = if (useCustom) orderedIcons(saved, ui.on(SWAP_NETWORK)) else initialOrder.orEmpty()
        val indices = slotOrder(names, wanted)
        if (indices == names.indices.toList()) return
        val ordered = indices.map { slots[it] }
        // The controller indexes each live group by holder position. Move whole slots (including
        // both SIMs) and their existing views together without detaching any flow collectors.
        val ranges = mutableListOf<IntRange>()
        var count = 0
        for (slot in slots) {
            val end = count + (slot.call("getHolderListInViewOrder") as List<*>).size
            ranges += count until end
            count = end
        }
        val views = groups()
        if (views.any { it.childCount != count }) return
        val permutation = indices.flatMap { ranges[it] }
        val moves = views.associateWith { group -> permutation.map { group.getChildAt(it) } }
        ordered.forEachIndexed { i, slot -> slots[i] = slot }
        moves.forEach { (group, children) -> children.forEach(group::bringChildToFront) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun layout(chain: Chain): Any? {
        if (visibilityOptions.none(ui::on)) return chain.proceed()
        val group = chain.thisObject as ViewGroup
        val ignored = group.read("ignoredSlots") as MutableList<String>
        val hidden = mutableSetOf<String>()
        if (ui.on(HIDE_EMPTY)) hidden.add("no_sim")
        if (ui.on(HIDE_HD)) hidden.add("hd")
        if (ui.on(ALARM_WINDOW) && alarmHidden) hidden.add("alarm_clock")
        if (ui.on(COMBINE_ALERTS)) {
            val priority = listOf("zen", "volume", "mute", "alarm_clock")
            val present = mutableSetOf<String>()
            for (i in 0 until group.childCount) {
                val child = group.getChildAt(i)
                val slot = child.call("getSlot") as? String ?: continue
                if (slot in priority && slot !in ignored && slot !in hidden &&
                    child.call("isIconVisible") == true && child.call("isIconBlocked") != true
                ) present.add(slot)
            }
            hidden += priority.filter { it in present }.drop(1)
        }
        hidden.removeAll(ignored.toSet())
        if (hidden.isEmpty()) return chain.proceed()
        ignored.addAll(hidden)
        try {
            return chain.proceed()
        } finally {
            ignored.removeAll(hidden)
        }
    }

    private fun updateAlarm() {
        ui.main.removeCallbacks(alarmTick)
        val option = ui[ALARM_WINDOW]
        val context = bar.view?.context ?: controller?.read("mContext") as? Context ?: return
        val next = if (option > 0) context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime else null
        val wait = alarmIconDelay(option, next, System.currentTimeMillis())
        alarmHidden = wait != 0L
        if (wait != null && wait > 0) ui.main.postDelayed(alarmTick, wait)
        redrawGroups()
    }

    private fun count() = if (ui.detached) null else listOf(null, 2, 4, 5, 6, 7, 8).getOrNull(ui[NOTIFICATION_COUNT])

    private fun refreshLimits() {
        val limit = count()
        if (limit != null) {
            bar.view?.childrenOfType("$SB.phone.NotificationIconContainer")?.forEach { view ->
                if (view is ViewGroup && view !in limits) limits[view] = view.read("mMaxIcons") as Int
            }
        }
        resettingLimit = true
        try {
            for ((view, original) in limits.toMap()) {
                if (!view.isAttachedToWindow) continue
                val value = limit ?: original
                if (view.read("mMaxIcons") != value) {
                    view.javaClass.getMethod("setMaxIconsAmount", Int::class.java).invoke(view, value)
                }
            }
        } finally {
            resettingLimit = false
        }
    }

    private fun screenshot(finished: Boolean) {
        ui.main.removeCallbacks(screenshotEnd)
        if (finished) {
            restoreBar()
            return
        }
        val view = bar.view ?: return
        if (screenshotAlpha == null) screenshotAlpha = view.transitionAlpha
        view.transitionAlpha = 0f
        // Some screenshot providers only send the start signal.
        ui.main.postDelayed(screenshotEnd, 650L)
    }

    private fun restoreBar() {
        val old = screenshotAlpha ?: return
        bar.view?.let { if (it.transitionAlpha == 0f) it.transitionAlpha = old }
        screenshotAlpha = null
    }
}

private val alarmWindows = intArrayOf(0, 15, 30, 60, 120, 240, 480, 720, 1440)

/** Null waits for the next alarm broadcast. Zero leaves the system icon visible. */
internal fun alarmIconDelay(option: Int, triggerAt: Long?, now: Long): Long? {
    val minutes = alarmWindows.getOrNull(option)?.takeIf { it > 0 } ?: return 0L
    if (triggerAt == null || triggerAt <= now) return null
    return (triggerAt - now - minutes * 60_000L).coerceAtLeast(0L)
}
