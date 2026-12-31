package io.github.semuyi.hyperkit.hook

import android.content.SharedPreferences
import io.github.semuyi.hyperkit.hook.securitycenter.BatteryHooks
import io.github.semuyi.hyperkit.hook.securitycenter.ManagerHooks
import io.github.semuyi.hyperkit.hook.securitycenter.SaverHooks
import io.github.semuyi.hyperkit.hook.securitycenter.ScFlags
import io.github.semuyi.hyperkit.hook.securitycenter.UsageHooks
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime

/**
 * Hooks for `com.miui.securitycenter`: home cards, privacy blur preview, SIM prompts,
 * Network Assistant, battery readings and power saving policies.
 *
 * Security center runs several processes. Every process receives the same hook list and
 * targets that are absent in that process are skipped silently.
 */
internal class SecurityCenterHooks(
    private val loader: ClassLoader,
    prefs: SharedPreferences,
    private val report: (Throwable) -> Unit,
) {
    private val ui = UiRuntime(loader, prefs, report)
    private val flags = ScFlags(prefs, ui.guard)

    init {
        ui.start()
    }

    fun specs(): List<HookSpec> {
        ManagerHooks(loader, ui, flags).install()
        BatteryHooks(loader, ui, flags, report).install()
        UsageHooks(loader, ui, flags).install()
        SaverHooks(loader, ui, flags).install()
        return ui.hooks
    }

    fun detach() {
        ui.stop()
    }
}
