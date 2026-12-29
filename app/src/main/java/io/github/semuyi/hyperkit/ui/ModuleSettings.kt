package io.github.semuyi.hyperkit.ui

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import io.github.semuyi.hyperkit.R
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Appearance belongs to the settings app, independently of framework activation. */
@Stable
internal class ModuleSettings(context: Context) {
    private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val locales = context.getSystemService(LocaleManager::class.java)
    private val themes = listOf(ColorSchemeMode.System, ColorSchemeMode.Light, ColorSchemeMode.Dark)

    var theme by mutableIntStateOf(prefs.getInt("theme", 0).coerceIn(0, 2))
        private set
    var navigation by mutableIntStateOf(prefs.getInt("navigation", 1).coerceIn(0, 1))
        private set
    var transition by mutableIntStateOf(prefs.getInt("transition", 0).coerceIn(0, 1))
        private set
    var swipeBack by mutableStateOf(prefs.getBoolean("swipe_back", true))
        private set
    var language by mutableIntStateOf(readLanguage())
        private set
    val scheme get() = themes[theme]

    fun setThemeMode(value: Int) {
        if (value !in themes.indices) return
        theme = value
        prefs.edit { putInt("theme", value) }
    }

    fun setBarStyle(value: Int) {
        navigation = value
        prefs.edit { putInt("navigation", value) }
    }

    fun updateSwipeBack(value: Boolean) {
        swipeBack = value
        prefs.edit { putBoolean("swipe_back", value) }
    }

    fun setTransitionStyle(value: Int) {
        if (value !in 0..1) return
        transition = value
        prefs.edit { putInt("transition", value) }
    }

    private fun readLanguage(): Int {
        val list = locales.applicationLocales
        return if (list.isEmpty) 0 else when (list[0].language) {
            "zh" -> 1
            "en" -> 2
            else -> 0
        }
    }

    fun refreshLanguage() {
        language = readLanguage()
    }

    fun selectLanguage(value: Int) {
        val tag = when (value) {
            0 -> ""
            1 -> "zh-CN"
            2 -> "en"
            else -> return
        }
        locales.applicationLocales = LocaleList.forLanguageTags(tag)
        // Choosing the system's current language explicitly may not change Configuration.
        language = value
    }
}

@Composable
internal fun isAppDark(): Boolean = when (MiuixTheme.colorSchemeMode) {
    ColorSchemeMode.Light -> false
    ColorSchemeMode.Dark -> true
    else -> isSystemInDarkTheme()
}

@Composable
internal fun ModuleSettingsScreen(settings: ModuleSettings, open: (Page) -> Unit) {
    PreferenceScreen(title = stringResource(R.string.settings)) {
        Section(stringResource(R.string.appearance), 0.dp) {
            GlassChoice(R.string.bottom_bar, R.array.navigation_styles, settings.navigation, onSelected = settings::setBarStyle)
            GlassChoice(R.string.page_transition, R.array.transition_styles, settings.transition, onSelected = settings::setTransitionStyle)
            GlassChoice(R.string.color_scheme, R.array.themes, settings.theme, onSelected = settings::setThemeMode)
        }
        Section(stringResource(R.string.general)) {
            GlassChoice(R.string.language, R.array.languages, settings.language, onSelected = settings::selectLanguage)
            SwitchPreference(
                modifier = searchAnchor(R.string.swipe_back),
                title = stringResource(R.string.swipe_back),
                checked = settings.swipeBack,
                onCheckedChange = settings::updateSwipeBack,
            )
        }
        Section(stringResource(R.string.tools)) {
            ArrowPreference(
                modifier = pageSource(Page.BACKUP, first = true),
                title = stringResource(R.string.backup),
                onClick = { open(Page.BACKUP) },
            )
            ArrowPreference(
                modifier = pageSource(Page.RECOVERY, last = true),
                title = stringResource(R.string.recovery),
                onClick = { open(Page.RECOVERY) },
            )
        }
    }
}
