package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.SystemOption.*
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
private fun PageRow(page: Page, title: Int, open: (Page) -> Unit, first: Boolean = false, last: Boolean = false) {
    ArrowPreference(
        modifier = pageSource(page, first, last),
        title = stringResource(title),
        onClick = { open(page) },
    )
}

@Composable
internal fun SystemUiScreen(open: (Page) -> Unit, onBack: () -> Unit) {
    PreferenceScreen(title = stringResource(R.string.system_ui), onBack = onBack) {
        Card(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 12.dp)) {
            PageRow(Page.STATUS_BAR, R.string.status_bar, open, first = true)
            PageRow(Page.NOTIFICATIONS, R.string.notifications, open)
            PageRow(Page.ISLAND, R.string.island, open)
            PageRow(Page.CONTROL, R.string.control_center, open)
            PageRow(Page.LOCK, R.string.lock_screen, open)
            PageRow(Page.GESTURES, R.string.gestures, open, last = true)
        }
    }
}

@Composable
internal fun IslandScreen(settings: Settings, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.island), onBack) {
        Section(stringResource(R.string.notifications), 0.dp) {
            Option(ISLAND_PROGRESS)
            Option(ISLAND_APPS)
        }
        Section(stringResource(R.string.island_touch)) {
            Option(ISLAND_FEEDBACK)
        }
    }
}

@Composable
internal fun ControlScreen(settings: Settings, open: (Page) -> Unit, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.control_center), onBack) {
        Section(stringResource(R.string.panel_layout), 0.dp) {
            Option(TILE_COLUMNS)
            Option(HIDE_CARRIER)
            Option(HIDE_EDIT)
        }
        Section(stringResource(R.string.sliders)) {
            Option(BRIGHTNESS)
            LayoutRow(Page.BRIGHTNESS_LAYOUT, open)
            Option(VOLUME)
            LayoutRow(Page.VOLUME_LAYOUT, open, last = true)
        }
        QuickTiles()
    }
}

@Composable
internal fun LockScreen(settings: Settings, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.lock_screen), onBack) {
        Section(stringResource(R.string.lock_hints), 0.dp) {
            Option(HIDE_UNLOCK_HINT)
            Option(HIDE_ZEN)
        }
        Section(stringResource(R.string.lock_shortcut)) {
            Option(TORCH)
        }
    }
}

@Composable
internal fun GestureScreen(settings: Settings, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.gestures), onBack) {
        Section(stringResource(R.string.navigation_handle), 0.dp) {
            Option(HANDLE_BACK)
        }
        Section(stringResource(R.string.gesture_framework)) {
            Option(BACK_EDGE)
        }
    }
}

@Composable
internal fun NotificationScreen(settings: Settings, onBack: () -> Unit) {
    PreferenceScreen(title = stringResource(R.string.notifications), onBack = onBack) {
        Section(stringResource(R.string.section_window), topSpacing = 0.dp) {
            settings.Option(CLICK_WINDOW)
            settings.Option(SLIDE_WINDOW)
        }
        Section(stringResource(R.string.notifications)) {
            settings.Option(HIDE_CLEAR)
        }
    }
}

@Composable
internal fun StatusBarScreen(settings: Settings, open: (Page) -> Unit, onBack: () -> Unit) {
    PreferenceScreen(title = stringResource(R.string.status_bar), onBack = onBack) {
        Section(stringResource(R.string.signals), topSpacing = 0.dp) {
            SwitchPreference(
                modifier = searchAnchor(R.string.data_sim_only),
                title = stringResource(R.string.data_sim_only),
                summary = stringResource(R.string.data_sim_only_summary),
                checked = settings.dataSimOnly,
                onCheckedChange = settings::updateDataSimOnly,
                enabled = settings.available,
            )
            settings.Option(HIDE_SLOT)
            settings.Option(HIDE_EMPTY)
            PageRow(Page.SIGNAL_DETAILS, R.string.more_signals, open, last = true)
        }
        Section(stringResource(R.string.layout_section)) {
            PageRow(Page.WIFI_SPEED, R.string.wifi_speed, open, first = true)
            PageRow(Page.CLOCK, R.string.clock, open)
            PageRow(Page.ICONS, R.string.icons, open)
            PageRow(Page.BATTERY, R.string.battery, open, last = true)
        }
    }
}
