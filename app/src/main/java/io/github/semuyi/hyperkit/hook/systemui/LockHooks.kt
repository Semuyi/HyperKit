package io.github.semuyi.hyperkit.hook.systemui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Rect
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.TextView
import io.github.semuyi.hyperkit.config.SystemOption.HIDE_UNLOCK_HINT
import io.github.semuyi.hyperkit.config.SystemOption.HIDE_ZEN
import io.github.semuyi.hyperkit.config.SystemOption.TORCH
import java.util.WeakHashMap

internal class LockHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    private val hints = WeakHashMap<TextView, Hint>()
    private val zen = WeakHashMap<TextView, Int>()
    private var observed: Context? = null
    private var showing = false

    private val flashlight = object : ContentObserver(ui.main) {
        override fun onChange(selfChange: Boolean) {
            val context = observed ?: return
            if (ui.on(TORCH)) ui.safely(TORCH) { onTorchPanel(context) }
        }
    }

    fun install() {
        if (!ui.afterIfPresent(FACE, "onAttachedToWindow", 0) {
                if (ui.on(HIDE_UNLOCK_HINT)) ui.safely(HIDE_UNLOCK_HINT) { watchHint(it.thisObject!!.read("mHintTV") as TextView) }
            }
        ) ui.missing("face unlock hint", "$FACE#onAttachedToWindow/0")
        if (!ui.afterIfPresent("$SB.KeyguardIndicationController", "setIndicationArea", 1) { chain ->
                if (ui.on(HIDE_UNLOCK_HINT)) ui.safely(HIDE_UNLOCK_HINT) {
                    (chain.getArg(0) as View).childrenOfType(INDICATION).forEach { watchHint(it as TextView) }
                }
            }
        ) ui.missing("keyguard indication hint", "$SB.KeyguardIndicationController#setIndicationArea/1")
        val zenTargets = mutableListOf<String>()
        if (ui.afterIfPresent(NUM_STATE, "updateZenViewText", 0) {
                if (ui.on(HIDE_ZEN)) ui.safely(HIDE_ZEN) { hideZenLabel(it.thisObject!!) }
            }
        ) zenTargets += "$NUM_STATE#updateZenViewText/0"
        // HyperOS 3 shows the lock-screen DND warning in ZenModeView; hide only its title label.
        if (ui.afterIfPresent(ZEN_VIEW, "loadContentViews", 1) {
                val view = it.thisObject as? View
                if (ui.on(HIDE_ZEN) && view != null) ui.safely(HIDE_ZEN) { hideZenView(view) }
            }
        ) zenTargets += "$ZEN_VIEW#loadContentViews/1"
        if (ui.afterIfPresent(ZEN_VIEW, "resetContentText", 0) {
                val view = it.thisObject as? View
                if (ui.on(HIDE_ZEN) && view != null) ui.safely(HIDE_ZEN) { hideZenView(view) }
            }
        ) zenTargets += "$ZEN_VIEW#resetContentText/0"
        if (zenTargets.isEmpty()) ui.missing("hide zen text", "$NUM_STATE#updateZenViewText/0", "$ZEN_VIEW#loadContentViews/1")
        ui.watch(HIDE_UNLOCK_HINT) {
            restoreHints()
            if (ui.on(HIDE_UNLOCK_HINT)) ui.windows().forEach { root ->
                root.childrenOfType(INDICATION).forEach { watchHint(it as TextView) }
                root.childrenOfType(FACE).forEach { view ->
                    (runCatching { view.read("mHintTV") }.getOrNull() as? TextView)?.let(::watchHint)
                }
            }
        }
        ui.watch(HIDE_ZEN) {
            restoreZen()
            if (ui.on(HIDE_ZEN)) ui.windows().forEach { root ->
                root.childrenOfType(NUM_STATE).forEach(::hideZenLabel)
                root.childrenOfType(ZEN_VIEW).forEach(::hideZenView)
            }
        }
        bar.observe { observeTorchPanel() }
        ui.watch(TORCH) { observeTorchPanel() }
        ui.onDispose { restoreHints() }
        ui.onDispose { restoreZen() }
        ui.onDispose { stopObserving() }
    }

    // Only clip the three stock guidance strings. Preserve biometric errors, charging messages,
    // and the original measurements used by the face-unlock animation.
    private fun watchHint(view: TextView) {
        if (view in hints) return
        val watcher = Hint()
        hints[view] = watcher
        view.addTextChangedListener(watcher)
        watcher.update(view)
    }

    private inner class Hint : TextWatcher {
        private var clipped = false
        private var original: Rect? = null
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            if (ui.on(HIDE_UNLOCK_HINT)) ui.safely(HIDE_UNLOCK_HINT) {
                hints.entries.firstOrNull { it.value === this }?.key?.let(::update)
            }
        }

        fun update(view: TextView) {
            val guidance = GUIDANCE.any { name ->
                val id = view.resources.getIdentifier(name, "string", UI)
                id != 0 && view.text.toString() == view.resources.getString(id)
            }
            if (guidance && !clipped) {
                original = view.clipBounds
                clipped = true
                view.clipBounds = Rect()
            } else if (!guidance) restore(view)
        }

        fun restore(view: TextView) {
            if (clipped && view.clipBounds?.isEmpty == true) view.clipBounds = original
            clipped = false
        }
    }

    private fun restoreHints() {
        hints.forEach { (view, watcher) ->
            view.removeTextChangedListener(watcher)
            watcher.restore(view)
        }
        hints.clear()
    }

    private fun hideZenLabel(owner: Any) {
        val label = runCatching { owner.read("zenText") }.getOrNull() as? TextView ?: return
        hideZenText(label)
    }

    private fun hideZenView(view: View) {
        (view.named("zen_title") as? TextView)?.let(::hideZenText)
    }

    private fun hideZenText(label: TextView) {
        if (label.visibility == View.VISIBLE) {
            zen[label] = label.visibility
            label.visibility = View.GONE
        }
    }

    private fun restoreZen() {
        zen.forEach { (label, visibility) -> if (label.visibility == View.GONE) label.visibility = visibility }
        zen.clear()
    }

    private fun observeTorchPanel() {
        if (!ui.on(TORCH)) return stopObserving()
        if (observed != null) return
        val context = bar.view?.context?.applicationContext ?: return
        val resolver = context.contentResolver
        showing = Settings.Global.getInt(resolver, PANEL_OPEN, 0) == 1
        resolver.registerContentObserver(Settings.Global.getUriFor(PANEL_OPEN), false, flashlight)
        observed = context
    }

    private fun stopObserving() {
        val context = observed ?: return
        observed = null
        context.contentResolver.unregisterContentObserver(flashlight)
    }

    private fun onTorchPanel(context: Context) {
        val resolver = context.contentResolver
        val wasShowing = showing
        showing = Settings.Global.getInt(resolver, PANEL_OPEN, 0) == 1
        if (wasShowing || !showing) return
        if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != true ||
            context.getSystemService(PowerManager::class.java)?.isInteractive != true ||
            Settings.Global.getInt(resolver, "torch_state", 0) != 0 ||
            Settings.Global.getInt(resolver, "mi_flashlight_is_torch_on", 0) != 0 ||
            Settings.Global.getInt(resolver, "mi_is_flashlight_available", 1) == 0
        ) return
        // Ask the existing controller to turn on. It retains the OEM battery and thermal checks.
        context.sendBroadcast(Intent("TOGGLE_TORCH").setPackage(UI).putExtra("IS_ENABLE", true))
    }

    private companion object {
        const val PANEL_OPEN = "mi_flashlight_is_flashlight_show"
        const val FACE = "com.miui.keyguard.biometrics.faceunlock.MiuiKeyguardFaceUnlockView"
        const val NUM_STATE = "com.miui.systemui.notification.view.NotificationNumStateView"
        const val ZEN_VIEW = "$SB.notification.zen.ZenModeView"
        const val INDICATION = "$SB.phone.KeyguardIndicationTextView"
        val GUIDANCE = listOf("default_lockscreen_unlock_hint_text", "keyguard_unlock", "dismissible_keyguard_swipe")
    }
}
