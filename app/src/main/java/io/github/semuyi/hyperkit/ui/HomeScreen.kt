package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import io.github.libxposed.service.XposedService
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HomeScreen(
    service: XposedService?,
    search: SearchState,
    topSearch: Boolean,
    open: (Page) -> Unit,
) {
    PreferenceScreen(
        title = stringResource(R.string.app_name),
        searching = search.expanded,
        actions = {
            if (topSearch) BarButton(
                MiuixIcons.Symbol.Search, stringResource(R.string.search_features),
                Modifier.focusRequester(search.trigger), search::open,
            )
        },
    ) {
        StatusCard(service)
        Section(stringResource(R.string.section_features)) {
            FeaturePreference(
                modifier = pageSource(Page.SYSTEM_UI, first = true),
                packageName = Config.SYSTEM_UI_PACKAGE,
                title = stringResource(R.string.system_ui),
                summary = stringResource(R.string.system_ui_summary),
                onClick = { open(Page.SYSTEM_UI) },
            )
            FeaturePreference(
                modifier = pageSource(Page.BARRAGE),
                packageName = Config.BARRAGE_PACKAGE,
                title = stringResource(R.string.barrage),
                summary = stringResource(R.string.barrage_summary),
                onClick = { open(Page.BARRAGE) },
            )
            FeaturePreference(
                modifier = pageSource(Page.MANAGER),
                packageName = Config.SECURITY_PACKAGE,
                title = stringResource(R.string.security_center),
                summary = stringResource(R.string.security_center_summary),
                onClick = { open(Page.MANAGER) },
            )
            FeaturePreference(
                modifier = pageSource(Page.PORTAL, last = true),
                packageName = Config.PORTAL_PACKAGE,
                title = stringResource(R.string.portal),
                summary = stringResource(R.string.portal_summary),
                onClick = { open(Page.PORTAL) },
            )
        }
    }
}

@Composable
private fun FeaturePreference(packageName: String, title: String, summary: String, onClick: () -> Unit, modifier: Modifier) {
    ArrowPreference(
        modifier = modifier,
        title = title,
        summary = summary,
        startAction = { AppIcon(packageName) },
        onClick = onClick,
    )
}

@Composable
private fun StatusCard(service: XposedService?) {
    val active = service != null
    Card(
        modifier = Modifier.padding(horizontal = 12.dp).padding(top = 12.dp),
        colors = CardDefaults.defaultColors(
            color = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.error,
        ),
    ) {
        BasicComponent(
            title = stringResource(if (active) R.string.status_active else R.string.status_inactive),
            titleColor = BasicComponentDefaults.titleColor(color = Color.White),
            summary = if (service != null) {
                remember(service) { Triple(service.frameworkName, service.frameworkVersion, service.apiVersion) }
                    .let { (name, version, api) ->
                        stringResource(R.string.status_active_summary, name, version, api)
                    }
            } else {
                stringResource(R.string.status_inactive_summary)
            },
            summaryColor = BasicComponentDefaults.summaryColor(color = Color.White.copy(alpha = 0.8f)),
        )
    }
}
