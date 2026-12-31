package io.github.semuyi.hyperkit.hook.securitycenter

import android.app.Activity
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime

/** Home page cards, blur preview list, SIM success prompt and Network Assistant offline config. */
internal class ManagerHooks(
    private val loader: ClassLoader,
    private val ui: UiRuntime,
    private val flags: ScFlags,
) {
    fun install() {
        cleanHomeCards()
        keepBlurListManual()
        hideSimLockSuccessDialog()
        disableNetworkAssistantOffline()
    }

    private fun cleanHomeCards() {
        ui.optionalHook(loader, ScTargets.CARD_ADAPTER, "addAll", 1) { chain ->
            val cards = chain.getArg(0) as? List<*>
            if (cards != null && flags.on(Config.KEY_CLEAN_HOME)) {
                val kept = cards.filterNot { card -> card != null && card.javaClass.name in ScTargets.HOME_CARDS_TO_HIDE }
                if (kept.size != cards.size) return@optionalHook chain.proceed(arrayOf<Any?>(kept))
            }
            chain.proceed()
        }
    }

    private fun keepBlurListManual() {
        val block = {
            flags.on(Config.KEY_MANUAL_BLUR) && Thread.currentThread().stackTrace.none {
                it.className.endsWith(ScTargets.BLUR_SETTINGS_CLASS)
            }
        }
        for (method in ScTargets.BLUR_WRITERS) {
            ui.optionalHook(loader, ScTargets.THUMBNAIL_BLUR_UTILS, method, 3) { chain ->
                if (block.invoke()) null else chain.proceed()
            }
        }
    }

    private fun hideSimLockSuccessDialog() {
        ui.optionalHook(loader, ScTargets.SIM_SUCCESS_DIALOG, "onCreate", 1) { chain ->
            if (flags.on(Config.KEY_SUPPRESS_SIM_SUCCESS)) {
                (chain.thisObject as? Activity)?.let { activity -> runCatching { activity.finish() } }
                null
            } else {
                chain.proceed()
            }
        }
    }

    private fun disableNetworkAssistantOffline() {
        val targets = listOf(
            ScTargets.OFFLINE_BASE_DATA to "isOffline",
            ScTargets.SIM_USER_INFO to "isOffline",
        )
        for ((type, method) in targets) {
            ui.optionalHook(loader, type, method, 0) { chain ->
                if (flags.on(Config.KEY_DISABLE_OFFLINE_CONFIG)) false else chain.proceed()
            }
        }
    }
}
