package io.github.semuyi.hyperkit.hook

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.portal.PortalStationHooks
import io.github.semuyi.hyperkit.hook.portal.PortalTargets
import io.github.semuyi.hyperkit.hook.portal.PortalTextHooks
import io.github.semuyi.hyperkit.hook.securitycenter.ScFlags
import io.github.semuyi.hyperkit.hook.securitycenter.callMethodIfPresent
import io.github.semuyi.hyperkit.hook.securitycenter.optionalHook
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime

/**
 * Hooks for `com.miui.contentextension` (传送门): browser routing, global search engines,
 * copy cleanup, recommendation filtering, double-press support, telemetry opt-out and
 * copy-recommendation priority against the system "复制直达" sheet.
 *
 * The portal process is short lived; every hook reads its switches at call time so changes
 * apply without restarting the process.
 */
internal class PortalHooks(
    private val loader: ClassLoader,
    private val prefs: SharedPreferences,
    report: (Throwable) -> Unit,
) {
    private val ui = UiRuntime(loader, prefs, report)
    private val flags = ScFlags(prefs, ui.guard)
    private val text = PortalTextHooks(loader, ui, flags)
    private val station = PortalStationHooks(loader, ui, flags)

    init {
        ui.start()
    }

    fun specs(): List<HookSpec> {
        browserRouting()
        globalSearch()
        copyTrim()
        commercialCards()
        doublePressSupport()
        trackingOff()
        clipboardPriority()
        text.install()
        station.install()
        return ui.hooks
    }

    fun detach() {
        ui.stop()
    }

    /** Rewrites the forced mibrowser:// jump so links honor the default browser or ask each time. */
    private fun browserRouting() {
        ui.optionalHook(loader, PortalTargets.APPS_UTILS, PortalTargets.GET_INTENT_WITH_BROWSER, 1) { chain ->
            val mode = flags.selected(Config.KEY_PORTAL_BROWSER_MODE, 0)
            if (mode == 0) return@optionalHook chain.proceed()
            val url = chain.getArg(0) as? String ?: return@optionalHook chain.proceed()
            val view = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            when (mode) {
                1 -> view
                else -> Intent.createChooser(view, null)
            }
        }
    }

    /** Opens the global-search button with the chosen engine instead of the stock qsb intent. */
    private fun globalSearch() {
        ui.optionalHook(loader, PortalTargets.APPS_UTILS, PortalTargets.OPEN_GLOBAL_SEARCH, 3) { chain ->
            val template = searchTemplate() ?: return@optionalHook chain.proceed()
            val words = chain.getArg(1) as? String ?: return@optionalHook chain.proceed()
            val context = chain.getArg(0) as? Context ?: return@optionalHook chain.proceed()
            val url = template.replaceFirst("%s", Uri.encode(words))
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            null
        }
    }

    /** Resolves the active search template; null keeps the stock global-search intent. */
    private fun searchTemplate(): String? {
        val engine = flags.selected(Config.KEY_PORTAL_SEARCH_ENGINE, 0)
        if (engine == 0) return null
        val template = when (engine) {
            Config.PORTAL_SEARCH_CUSTOM -> prefs.getString(Config.KEY_PORTAL_SEARCH_URL, null)
            else -> Config.PORTAL_SEARCH_TEMPLATES.getOrNull(engine)
        }
        return template?.takeIf { Config.SEARCH_TEMPLATE.matches(it) }
    }

    /** Collapses the stray spaces word segmentation leaves around punctuation when copying. */
    private fun copyTrim() {
        ui.optionalHook(loader, PortalTargets.UTILITIES, PortalTargets.COPY_TO_CLIPBOARD, 2) { chain ->
            if (!flags.on(Config.KEY_PORTAL_COPY_TRIM)) return@optionalHook chain.proceed()
            val text = chain.getArg(1) as? String ?: return@optionalHook chain.proceed()
            if (text.isEmpty()) return@optionalHook chain.proceed()
            chain.proceed(arrayOf(chain.getArg(0), normalizeCopiedText(text)))
        }
    }

    /** Drops commercial recommendation cards (shopping and promoted links) for every surface. */
    private fun commercialCards() {
        ui.optionalHook(loader, PortalTargets.RECOMMENDATION_MONITOR, PortalTargets.ON_DETAIL_READY, 1) { chain ->
            if (flags.on(Config.KEY_PORTAL_HIDE_COMMERCIAL)) {
                val list = chain.getArg(0) as? MutableList<*> ?: return@optionalHook chain.proceed()
                @Suppress("UNCHECKED_CAST")
                (list as MutableList<Any?>).removeAll { card ->
                    card != null && card.callMethodIfPresent("getCommercialize") == true
                }
            }
            chain.proceed()
        }
    }

    /** Reports double-press capture as supported so the press-mode picker offers the double option. */
    private fun doublePressSupport() {
        ui.optionalHook(loader, PortalTargets.CATCHER_UTIL, PortalTargets.IS_DOUBLE_PRESS_SUPPORTED, 1) { chain ->
            if (flags.on(Config.KEY_PORTAL_DOUBLE_PRESS)) true else chain.proceed()
        }
    }

    /** Drops the single analytics funnel the whole portal reports through. */
    private fun trackingOff() {
        ui.optionalHook(loader, PortalTargets.ANALYTICS, PortalTargets.TRACK, 2) { _ -> null }
    }

    /** Mode 1 yields copy recommendations to the system sheet by disabling the portal bubbles. */
    private fun clipboardPriority() {
        ui.optionalHook(loader, PortalTargets.SETTING_UTILS, PortalTargets.IS_CLIPBOARD_OPEN, 1) { chain ->
            if (flags.selected(Config.KEY_PORTAL_CLIPBOARD_MODE, 0) == 1) false else chain.proceed()
        }
    }
}

/** Pure text cleanup applied before copying segmented words; kept android-free for unit tests. */
internal fun normalizeCopiedText(text: String): String = text
    .replace(Regex("""\s+([，。、；：？！）】》」』（【「『,.!?;:%)\]}”’"'])"""), "$1")
    .replace(Regex("""([，。、；：？！）】》」』%)\]}”’])\s+"""), "$1")
    .replace(Regex("""([（(【「『])\s+"""), "$1")
    .replace(Regex(" {2,}"), " ")
    .trim()
