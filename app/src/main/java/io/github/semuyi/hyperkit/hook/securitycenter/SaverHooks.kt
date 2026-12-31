package io.github.semuyi.hyperkit.hook.securitycenter

import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime
import java.io.File

/** Wireless charging top-speed entry and power saver haptic / refresh-rate behaviour. */
internal class SaverHooks(
    private val loader: ClassLoader,
    private val ui: UiRuntime,
    private val flags: ScFlags,
) {
    fun install() {
        wirelessTopSpeed()
        keepHapticInPowerSave()
        keepRefreshRateInPowerSave()
    }

    private fun wirelessTopSpeed() {
        // ChargeFeatureFragment.P0() gates both the visible option and the write path.
        ui.optionalHook(loader, ScTargets.CHARGE_FEATURE_FRAGMENT, "P0", 0) { chain ->
            if (flags.on(Config.KEY_WIRELESS_TOP_SPEED) && hasWirelessChargeHardware()) true else chain.proceed()
        }
    }

    private fun hasWirelessChargeHardware(): Boolean {
        val supply = ScTargets.WIRELESS_SUPPLY_DIRS.any { File(it).exists() }
        val chargeApi = runCatching { loader.loadClass(ScTargets.MI_CHARGE_CLASS) }.isSuccess
        return supply && chargeApi
    }

    private fun keepHapticInPowerSave() {
        // Both the low-power helper and the generic setting policy try to turn haptics off.
        val targets = ScTargets.SAVER_HAPTIC_METHODS.map { ScTargets.SAVER_HAPTIC to it } +
            ScTargets.SETTING_POLICY_HAPTIC_METHODS.map { ScTargets.SETTING_POLICY to it }
        for ((type, method) in targets) {
            ui.optionalHook(loader, type, method, 1) { chain ->
                if (flags.on(Config.KEY_SAVER_KEEP_HAPTIC)) null else chain.proceed()
            }
        }
    }

    private fun keepRefreshRateInPowerSave() {
        // Block only the forced power-save refresh rate; restores and user choices still pass.
        ui.optionalHook(loader, ScTargets.SAVER_REFRESH_WRITER, ScTargets.SAVER_REFRESH_WRITER_METHOD, 2) { chain ->
            val fps = chain.getArg(1) as? Int
            if (flags.on(Config.KEY_SAVER_KEEP_REFRESH) && fps == ScTargets.POWER_SAVE_FPS) null else chain.proceed()
        }
    }
}
