package io.github.semuyi.hyperkit.ui

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import io.github.semuyi.hyperkit.config.SystemOption
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
internal fun Settings.Option(option: SystemOption) {
    val feature = Features.system.getValue(option)
    if (feature.choices != 0) {
        GlassChoice(feature.title, feature.choices, this[option], available) { update(option, it) }
    } else {
        SwitchPreference(
            modifier = searchAnchor(feature.title),
            title = stringResource(feature.title),
            summary = feature.summary.takeIf { it != 0 }?.let { stringResource(it) },
            checked = this[option] != 0,
            enabled = available,
            onCheckedChange = { update(option, if (it) 1 else 0) },
        )
    }
}

@Composable
internal fun Settings.FlagRow(key: String, dependsOn: String? = null) {
    val feature = Features.byKey.getValue(key)
    SwitchPreference(
        modifier = searchAnchor(feature.title),
        title = stringResource(feature.title),
        summary = feature.summary.takeIf { it != 0 }?.let { stringResource(it) },
        checked = flag(key),
        enabled = available && (dependsOn == null || flag(dependsOn)),
        onCheckedChange = { setFlag(key, it) },
    )
}

@Composable
internal fun Settings.ChoiceRow(key: String) {
    val feature = Features.byKey.getValue(key)
    GlassChoice(feature.title, feature.choices, choice(key), available) { setChoice(key, it) }
}

@Composable
internal fun GlassChoice(
    @StringRes title: Int,
    @ArrayRes choices: Int,
    selected: Int,
    enabled: Boolean = true,
    onSelected: (Int) -> Unit,
) {
    val items = stringArrayResource(choices).toList()
    GlassDropdownPreference(
        modifier = searchAnchor(title),
        backdrop = LocalPageBackdrop.current,
        title = stringResource(title),
        items = items,
        selectedIndex = selected.takeIf { it in items.indices } ?: 0,
        enabled = enabled,
        onSelectedIndexChange = onSelected,
    )
}
