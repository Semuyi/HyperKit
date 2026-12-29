package io.github.semuyi.hyperkit.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassSearchBarTransition
import top.yukonga.miuix.kmp.glass.rememberGlassSearchBarAlpha
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.Collator

private const val GET_INSTALLED_APPS = "com.android.permission.GET_INSTALLED_APPS"

private class AppInfo(val packageName: String, val label: String)

@Composable
fun AppsScreen(settings: Settings, onBack: () -> Unit) {
    val context = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { reload++ }
    LaunchedEffect(Unit) {
        if (needsAppListPermission(context)) permission.launch(GET_INSTALLED_APPS)
    }

    val apps by produceState<List<AppInfo>?>(null, reload) {
        val selected = settings.extraApps
        value = withContext(Dispatchers.IO) { loadApps(context, selected) }
    }
    val search = rememberSearchState()
    val searching = search.expanded

    val searchBarAlpha = rememberGlassSearchBarAlpha(searching)
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.interactiveLayer(!searching).graphicsLayer { alpha = searchBarAlpha.value },
            contentWindowInsets = safeInsets,
            topBar = {
                GlassTopAppBar(
                    title = stringResource(R.string.extra_apps),
                    isContentScrolled = listState.canScrollBackward,
                    contentModifier = Modifier.glassSearchBarTransition(searching) { 1f },
                    backdrop = backdrop,
                    scrollBehavior = scrollBehavior,
                    progressiveBlur = true,
                    navigationIcon = { BackButton(onBack) },
                    actions = {
                        BarButton(
                            MiuixIcons.Symbol.Search, stringResource(R.string.search_apps),
                            Modifier.focusRequester(search.trigger), search::open,
                        )
                    },
                )
            },
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .background(MiuixTheme.colorScheme.surface),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().pageScroll(scrollBehavior).consumeWindowInsets(padding),
                    contentPadding = padding.pagePadding(top = 8.dp),
                    overscrollEffect = null,
                ) { appRows(apps, settings, !searching) }
            }
        }
        SearchOverlay(search, stringResource(R.string.search_apps)) { query ->
            if (query.isNotEmpty()) {
                val matches = apps?.filter {
                    it.label.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true)
                }
                appRows(matches, settings, search.expanded)
            }
        }
    }
}

private fun LazyListScope.appRows(apps: List<AppInfo>?, settings: Settings, enabled: Boolean) {
    if (apps.isNullOrEmpty()) {
        item {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                if (apps == null) CircularProgressIndicator()
                else Text(stringResource(R.string.no_apps), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }
    } else {
        items(apps, key = { it.packageName }) { app ->
            GlassCard(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                SwitchPreference(
                    checked = app.packageName in settings.extraApps,
                    enabled = enabled,
                    onCheckedChange = { settings.setExtraApp(app.packageName, it) },
                    title = app.label,
                    summary = app.packageName,
                    startAction = { AppIcon(app.packageName) },
                )
            }
        }
    }
}

/** The permission only exists on HyperOS; other systems do not know it. */
private fun needsAppListPermission(context: Context): Boolean {
    val defined = runCatching { context.packageManager.getPermissionInfo(GET_INSTALLED_APPS, 0) }.isSuccess
    return defined && context.checkSelfPermission(GET_INSTALLED_APPS) != PackageManager.PERMISSION_GRANTED
}

/** Launchable apps the stock list does not cover, with the already [selected] ones first. */
private fun loadApps(context: Context, selected: Set<String>): List<AppInfo> {
    val pm = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val collator = Collator.getInstance()
    return pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName !in Config.STOCK_APPS && it.packageName != context.packageName }
        .map { AppInfo(it.packageName, it.loadLabel(pm).toString()) }
        .sortedWith(compareByDescending<AppInfo> { it.packageName in selected }.thenBy(collator) { it.label })
}
