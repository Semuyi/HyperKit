package io.github.semuyi.hyperkit.ui

import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.FaultReceiver
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
internal fun RecoveryScreen(settings: Settings, back: () -> Unit) {
    val context = LocalContext.current
    val saved = remember(context) { FaultReceiver.store(context) }
    var paused by remember(saved) { mutableStateOf(saved.all.keys.toSet()) }
    DisposableEffect(saved) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> paused = saved.all.keys.toSet() }
        saved.registerOnSharedPreferenceChangeListener(listener)
        onDispose { saved.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    PreferenceScreen(stringResource(R.string.recovery), back) {
        Section(stringResource(R.string.general), 0.dp) {
            SwitchPreference(
                modifier = searchAnchor(R.string.auto_pause),
                title = stringResource(R.string.auto_pause),
                checked = settings.autoPause,
                enabled = settings.available,
                onCheckedChange = { value ->
                    settings.updateAutoPause(value)
                    settings.prefs?.let { FaultReceiver.sync(context, it) }
                },
            )
        }
        if (settings.autoPause) Section(stringResource(R.string.paused)) {
            val rows = Features.all.filter { it.key in paused }
            if (rows.isEmpty()) BasicComponent(title = stringResource(R.string.paused_none))
            for (feature in rows) key(feature.key) {
                BasicComponent(
                    title = stringResource(feature.title),
                    summary = stringResource(R.string.retry_item),
                    enabled = settings.available,
                    onClick = { settings.prefs?.let { FaultReceiver.sync(context, it, feature.key) } },
                )
            }
        }
    }
}
