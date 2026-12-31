package io.github.semuyi.hyperkit.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config

@Composable
internal fun ManagerScreen(settings: Settings, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.security_center), onBack) {
        Section(stringResource(R.string.section_security_home), 0.dp) {
            FlagRow(Config.KEY_CLEAN_HOME)
        }
        Section(stringResource(R.string.section_security_privacy)) {
            FlagRow(Config.KEY_MANUAL_BLUR)
        }
        Section(stringResource(R.string.section_security_system)) {
            FlagRow(Config.KEY_SUPPRESS_SIM_SUCCESS)
            FlagRow(Config.KEY_DISABLE_OFFLINE_CONFIG)
        }
        Section(stringResource(R.string.section_battery_info)) {
            FlagRow(Config.KEY_BATTERY_TEMPERATURE)
            ChoiceRow(Config.KEY_TEMPERATURE_DECIMALS)
            ChoiceRow(Config.KEY_TEMPERATURE_INTERVAL)
            FlagRow(Config.KEY_MORE_BATTERY_INFO)
            for (key in Config.MORE_INFO_KEYS) FlagRow(key, dependsOn = Config.KEY_MORE_BATTERY_INFO)
        }
        Section(stringResource(R.string.section_battery_usage)) {
            FlagRow(Config.KEY_DETAILED_USAGE)
            FlagRow(Config.KEY_WIRELESS_TOP_SPEED)
            FlagRow(Config.KEY_SAVER_KEEP_HAPTIC)
            FlagRow(Config.KEY_SAVER_KEEP_REFRESH)
        }
    }
}
