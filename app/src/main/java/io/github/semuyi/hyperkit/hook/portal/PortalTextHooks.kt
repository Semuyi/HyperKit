package io.github.semuyi.hyperkit.hook.portal

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.TextView
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.securitycenter.ScFlags
import io.github.semuyi.hyperkit.hook.securitycenter.callMethodIfPresent
import io.github.semuyi.hyperkit.hook.securitycenter.fieldValue
import io.github.semuyi.hyperkit.hook.securitycenter.optionalHook
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime
import java.util.WeakHashMap

/**
 * Text recognition helpers: keep Search/Copy/Translate available without selecting words,
 * fall back to all recognized text when nothing is selected, and add long-press copy/share.
 */
internal class PortalTextHooks(
    private val loader: ClassLoader,
    private val ui: UiRuntime,
    private val flags: ScFlags,
) {
    private val operationsEnabled = WeakHashMap<View, Boolean>()
    private val longPressBound = WeakHashMap<View, Boolean>()

    init {
        ui.onDispose {
            operationsEnabled.clear()
            longPressBound.clear()
        }
        ui.onChange { key ->
            if (key == null || key == Config.KEY_PORTAL_TEXT_EASY) {
                ui.safely {
                    for (card in operationsEnabled.keys.toList()) {
                        if (flags.on(Config.KEY_PORTAL_TEXT_EASY)) applyEasy(card) else restoreStock(card)
                    }
                }
            }
        }
    }

    fun install() {
        ui.optionalHook(loader, PortalTargets.TEXT_CARD, PortalTargets.ON_SEARCH_CHANGED, 1) { chain ->
            val result = chain.proceed()
            val card = chain.thisObject as? View
            if (card != null) {
                if (!operationsEnabled.containsKey(card)) operationsEnabled[card] = true
                bindLongPress(card)
                applyEasy(card)
            }
            result
        }
        ui.optionalHook(loader, PortalTargets.TEXT_CARD, PortalTargets.ENABLE_OPERATIONS, 1) { chain ->
            val card = chain.thisObject as? View
            val enabled = chain.getArg(0) as? Boolean ?: true
            // Let the card cache stock states before disabling, not states forced by easy mode.
            if (card != null && !enabled && flags.on(Config.KEY_PORTAL_TEXT_EASY)) {
                ui.safely { restoreStockState(card) }
            }
            val result = chain.proceed()
            if (card != null) {
                operationsEnabled[card] = enabled
                bindLongPress(card)
                if (enabled) applyEasy(card)
            }
            result
        }
        fallbackWordHook(PortalTargets.GET_SELECTED_WORDS, 0, null)
        fallbackWordHook(PortalTargets.GET_SELECTED_WORDS_WITH_SPLIT, 0, "||")
    }

    /** Replaces the selected-words result with all words when nothing is selected. */
    private fun fallbackWordHook(name: String, parameterCount: Int, fixedSeparator: String?) {
        ui.optionalHook(loader, PortalTargets.SEGMENT_ADAPTER, name, parameterCount) { chain ->
            if (!flags.on(Config.KEY_PORTAL_TEXT_EASY)) return@optionalHook chain.proceed()
            var text: String? = null
            flags.run(Config.KEY_PORTAL_TEXT_EASY) {
                val adapter = chain.thisObject ?: return@run
                val selected = (adapter.callMethodIfPresent("getSelectedCount") as? Int) ?: 0
                val words = if (selected == 0) adapterWords(adapter) else emptyList()
                text = fallbackAllText(selected, words, fixedSeparator)
            }
            text ?: chain.proceed()
        }
    }

    private fun applyEasy(card: View) {
        if (!flags.on(Config.KEY_PORTAL_TEXT_EASY)) return
        if (operationsEnabled[card] == false) return
        flags.run(Config.KEY_PORTAL_TEXT_EASY) {
            val count = (card.callMethodIfPresent("getSegmentCount") as? Int) ?: 0
            if (count <= 0) return@run
            for (name in ACTIONS) {
                val button = card.fieldValue(name) as? TextView ?: continue
                button.isEnabled = true
                button.alpha = 1f
            }
        }
    }

    private fun restoreStock(card: View) {
        if (flags.on(Config.KEY_PORTAL_TEXT_EASY)) return
        restoreStockState(card)
    }

    private fun restoreStockState(card: View) {
        val adapter = card.fieldValue("mSegmentAdapter")
        val selected = (adapter?.callMethodIfPresent("getSelectedCount") as? Int) ?: 0
        val active = operationsEnabled[card] != false && selected > 0
        for (name in ACTIONS) {
            val button = card.fieldValue(name) as? TextView ?: continue
            button.isEnabled = active
            button.alpha = if (active) 1f else 0.3f
        }
    }

    private fun bindLongPress(card: View) {
        if (longPressBound.containsKey(card)) return
        val copy = card.fieldValue("mCopy") as? TextView
        val selectAll = card.fieldValue("mSelectAll") as? TextView
        if (copy == null && selectAll == null) return
        copy?.setOnLongClickListener { view ->
            runLongPress(Config.KEY_PORTAL_LONG_PRESS, view.context) { context -> copyAll(card, context) }
        }
        selectAll?.setOnLongClickListener { view ->
            runLongPress(Config.KEY_PORTAL_LONG_PRESS, view.context) { context -> shareText(card, context) }
        }
        longPressBound[card] = true
    }

    private fun runLongPress(key: String, context: Context, action: (Context) -> Boolean): Boolean {
        if (!flags.on(key)) return false
        var handled = false
        flags.run(key) { handled = action(context) }
        return handled
    }

    private fun copyAll(card: View, context: Context): Boolean {
        val adapter = card.fieldValue("mSegmentAdapter") ?: return false
        val text = adapterAllText(adapter)
        if (text.isEmpty()) return false
        val utilities = runCatching { loader.loadClass(PortalTargets.UTILITIES) }.getOrNull() ?: return false
        val method = runCatching {
            utilities.getMethod(PortalTargets.COPY_TO_CLIPBOARD, Context::class.java, String::class.java)
        }.getOrNull() ?: return false
        postCancel(context, "copy", "nerwords")
        return runCatching { method.invoke(null, context, text) }.isSuccess
    }

    private fun shareText(card: View, context: Context): Boolean {
        val adapter = card.fieldValue("mSegmentAdapter") ?: return false
        val selected = (adapter.callMethodIfPresent("getSelectedCount") as? Int) ?: 0
        val text = if (selected > 0) {
            (adapter.callMethodIfPresent(PortalTargets.GET_SELECTED_WORDS) as? String).orEmpty()
        } else {
            adapterAllText(adapter)
        }
        if (text.isBlank()) return false
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!launchChooser(context, chooser)) return false
        postCancel(context, "share", "nerwords")
        return true
    }

    private fun launchChooser(context: Context, chooser: Intent): Boolean {
        val launched = runCatching {
            val utils = loader.loadClass(PortalTargets.APPS_UTILS)
            utils.getMethod("startActivity", Context::class.java, Intent::class.java).invoke(null, context, chooser)
        }.isSuccess
        if (launched) return true
        return runCatching { context.startActivity(chooser) }.isSuccess
    }

    private fun postCancel(context: Context, quitType: String, moduleType: String) {
        try {
            val eventClass = loader.loadClass(PortalTargets.SERVICE_CANCEL_EVENT)
            val constructor = eventClass.getConstructor(
                Boolean::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java,
                String::class.java,
            )
            val event = constructor.newInstance(true, context.hashCode(), quitType, moduleType)
            val busClass = loader.loadClass(PortalTargets.EVENT_BUS)
            val bus = busClass.getMethod("getDefault").invoke(null)
            busClass.getMethod("post", Any::class.java).invoke(bus, event)
        } catch (_: Throwable) {
        }
    }

    private companion object {
        val ACTIONS = arrayOf("mSearch", "mCopy", "mTranslate")
    }
}
