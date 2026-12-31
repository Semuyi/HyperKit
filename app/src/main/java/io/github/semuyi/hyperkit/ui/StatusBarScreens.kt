package io.github.semuyi.hyperkit.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.SystemOption.*
import top.yukonga.miuix.kmp.preference.ArrowPreference

@Composable
internal fun SignalScreen(settings: Settings, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.more_signals), onBack) {
        Section(stringResource(R.string.signals), 0.dp) {
            Option(HIDE_HD)
            Option(HIDE_VOLTE)
            Option(HIDE_VONR)
            Option(HIDE_VOWIFI)
            Option(ROAMING)
        }
    }
}

@Composable
internal fun NetworkScreen(settings: Settings, open: (Page) -> Unit, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.wifi_speed), onBack) {
        Section(stringResource(R.string.wifi), 0.dp) {
            Option(WIFI_STANDARD)
            Option(WIFI_STYLE)
            Option(SWAP_NETWORK)
            LayoutRow(Page.WIFI_BADGE_LAYOUT, open, last = true)
        }
        Section(stringResource(R.string.speed)) {
            Option(SPEED_LINES)
            Option(SPEED_INTERVAL)
            LayoutRow(Page.SPEED_LAYOUT, open, last = true)
        }
    }
}

@Composable
internal fun ClockScreen(settings: Settings, open: (Page) -> Unit, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.clock), onBack) {
        Section(stringResource(R.string.clock_format), 0.dp) {
            Option(SECONDS)
            Option(DATE)
            Option(PAD_HOUR)
            Option(MERIDIEM)
            Option(LANDSCAPE)
            Option(ISLAND_CLOCK)
        }
        Section(stringResource(R.string.font_group)) {
            Option(TABULAR)
            Option(FONT)
            Option(WEIGHT)
            Option(SIZE)
            LayoutRow(Page.CLOCK_LAYOUT, open, last = true)
        }
    }
}

@Composable
internal fun IconsScreen(settings: Settings, openOrder: () -> Unit, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.icons), onBack) {
        Section(stringResource(R.string.layout_section), 0.dp) {
            ArrowPreference(modifier = pageSource(Page.ORDER, first = true), title = stringResource(R.string.icon_order), onClick = openOrder, enabled = available)
            Option(NOTIFICATION_COUNT)
            Option(ALARM_WINDOW)
            Option(COMBINE_ALERTS)
            Option(CONTRAST)
            Option(SCREENSHOT)
        }
    }
}

@Composable
internal fun BatteryScreen(settings: Settings, open: (Page) -> Unit, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.battery), onBack) {
        Section(stringResource(R.string.layout_section), 0.dp) {
            Option(BATTERY_STYLE)
            Option(SHADE_BATTERY)
            Option(PERCENT_SIGN)
            Option(HIDE_BOLT)
            LayoutRow(Page.BATTERY_DIGITS_LAYOUT, open)
            LayoutRow(Page.PERCENT_LAYOUT, open, last = true)
        }
        Section(stringResource(R.string.power_group)) {
            Option(POWER)
            Option(TEMPERATURE)
            Option(CURRENT)
            Option(POWER_LINES)
            LayoutRow(Page.READINGS_LAYOUT, open, last = true)
        }
    }
}
