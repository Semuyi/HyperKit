package io.github.semuyi.hyperkit.ui

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.ICON_ORDER
import io.github.semuyi.hyperkit.config.SystemOption
import io.github.semuyi.hyperkit.config.SystemOption.*
import java.util.Locale

/** One stable identifier for the UI, search, backup allowlist and recovery list. */
internal data class Feature(
    val key: String,
    val page: Page,
    @StringRes val title: Int,
    val defaultValue: Any? = null,
    @ArrayRes val choices: Int = 0,
    @StringRes val summary: Int = 0,
    val scope: String? = null,
    val local: Boolean = false,
) {
    val tab get() = if (page == Page.MAIN || page == Page.BACKUP || page == Page.RECOVERY) MainTab.SETTINGS else MainTab.HOME

    fun path(context: Context) = if (page == Page.MAIN) context.getString(R.string.settings)
        else page.path().joinToString(" › ") { context.getString(it.title) }
}

internal object Features {
    val system = buildMap {
        fun add(option: SystemOption, page: Page, title: Int, choices: Int = 0, summary: Int = 0) {
            val scope = if (option == BACK_EDGE) "system" else Config.SYSTEM_UI_PACKAGE
            put(option, Feature(option.key, page, title, 0, choices, summary, scope))
        }
        add(ISLAND_PROGRESS, Page.ISLAND, R.string.island_progress, summary = R.string.island_progress_summary)
        add(ISLAND_APPS, Page.ISLAND, R.string.island_apps, summary = R.string.island_apps_summary)
        add(ISLAND_FEEDBACK, Page.ISLAND, R.string.island_feedback)
        add(TILE_COLUMNS, Page.CONTROL, R.string.tile_columns, R.array.tile_columns)
        add(HIDE_CARRIER, Page.CONTROL, R.string.hide_carrier)
        add(HIDE_EDIT, Page.CONTROL, R.string.hide_edit)
        add(BRIGHTNESS, Page.CONTROL, R.string.slider_brightness)
        add(VOLUME, Page.CONTROL, R.string.slider_volume)
        add(HIDE_UNLOCK_HINT, Page.LOCK, R.string.lock_unlock_hint)
        add(HIDE_ZEN, Page.LOCK, R.string.lock_zen)
        add(TORCH, Page.LOCK, R.string.lock_torch)
        add(HANDLE_BACK, Page.GESTURES, R.string.handle_back)
        add(BACK_EDGE, Page.GESTURES, R.string.edge_width, R.array.edge_width)
        add(CLICK_WINDOW, Page.NOTIFICATIONS, R.string.click_window, summary = R.string.click_window_summary)
        add(SLIDE_WINDOW, Page.NOTIFICATIONS, R.string.slide_window, summary = R.string.slide_window_summary)
        add(HIDE_CLEAR, Page.NOTIFICATIONS, R.string.hide_clear)
        add(HIDE_SLOT, Page.STATUS_BAR, R.string.hide_slot, R.array.hide_slot)
        add(HIDE_EMPTY, Page.STATUS_BAR, R.string.hide_empty)
        add(HIDE_HD, Page.SIGNAL_DETAILS, R.string.hide_hd)
        add(HIDE_VOLTE, Page.SIGNAL_DETAILS, R.string.hide_volte)
        add(HIDE_VONR, Page.SIGNAL_DETAILS, R.string.hide_vonr)
        add(HIDE_VOWIFI, Page.SIGNAL_DETAILS, R.string.hide_vowifi)
        add(ROAMING, Page.SIGNAL_DETAILS, R.string.roaming)
        add(WIFI_STANDARD, Page.WIFI_SPEED, R.string.wifi_standard, R.array.wifi_standard)
        add(WIFI_STYLE, Page.WIFI_SPEED, R.string.wifi_style, R.array.wifi_style)
        add(SWAP_NETWORK, Page.WIFI_SPEED, R.string.swap_network)
        add(SPEED_LINES, Page.WIFI_SPEED, R.string.speed_lines)
        add(SPEED_INTERVAL, Page.WIFI_SPEED, R.string.speed_interval, R.array.speed_interval)
        add(SECONDS, Page.CLOCK, R.string.clock_seconds)
        add(DATE, Page.CLOCK, R.string.clock_date, R.array.clock_date)
        add(PAD_HOUR, Page.CLOCK, R.string.pad_hour)
        add(MERIDIEM, Page.CLOCK, R.string.meridiem, R.array.meridiem)
        add(LANDSCAPE, Page.CLOCK, R.string.landscape, R.array.landscape)
        add(ISLAND_CLOCK, Page.CLOCK, R.string.island_clock, summary = R.string.island_clock_summary)
        add(TABULAR, Page.CLOCK, R.string.tabular)
        add(FONT, Page.CLOCK, R.string.clock_font, R.array.clock_font)
        add(WEIGHT, Page.CLOCK, R.string.clock_weight, R.array.clock_weight)
        add(SIZE, Page.CLOCK, R.string.clock_size, R.array.clock_size)
        add(NOTIFICATION_COUNT, Page.ICONS, R.string.notification_count, R.array.notification_count)
        add(ALARM_WINDOW, Page.ICONS, R.string.alarm_window, R.array.alarm_window)
        add(COMBINE_ALERTS, Page.ICONS, R.string.combine_alerts, summary = R.string.combine_alerts_summary)
        add(CONTRAST, Page.ICONS, R.string.contrast)
        add(SCREENSHOT, Page.ICONS, R.string.screenshot)
        add(BATTERY_STYLE, Page.BATTERY, R.string.battery_style, R.array.battery_style)
        add(SHADE_BATTERY, Page.BATTERY, R.string.shade_battery, R.array.shade_battery)
        add(PERCENT_SIGN, Page.BATTERY, R.string.percent_sign, R.array.percent_sign)
        add(HIDE_BOLT, Page.BATTERY, R.string.hide_bolt)
        add(POWER, Page.BATTERY, R.string.power, summary = R.string.power_summary)
        add(TEMPERATURE, Page.BATTERY, R.string.temperature, R.array.readings)
        add(CURRENT, Page.BATTERY, R.string.current, R.array.readings)
        add(POWER_LINES, Page.BATTERY, R.string.power_lines)
    }

    val all = buildList {
        addAll(system.values)
        add(Feature(Config.KEY_DATA_SIM_ONLY, Page.STATUS_BAR, R.string.data_sim_only, false,
            summary = R.string.data_sim_only_summary, scope = Config.SYSTEM_UI_PACKAGE))
        add(Feature(ICON_ORDER, Page.ORDER, R.string.icon_order, "", scope = Config.SYSTEM_UI_PACKAGE))
        add(Feature("tile_5g", Page.CONTROL, R.string.tile_add_five_g))
        add(Feature("tile_sunlight", Page.CONTROL, R.string.tile_add_sunlight))
        fun barrage(key: String, title: Int, default: Any, page: Page = Page.BARRAGE, summary: Int = 0) {
            add(Feature(key, page, title, default, summary = summary, scope = Config.BARRAGE_PACKAGE))
        }
        barrage(Config.KEY_FULL_TEXT, R.string.full_text, true, summary = R.string.full_text_summary)
        barrage(Config.KEY_LIMIT_LENGTH, R.string.limit_length, false, summary = R.string.limit_length_summary)
        barrage(Config.KEY_MAX_PORTRAIT, R.string.max_portrait, Config.DEFAULT_MAX_PORTRAIT)
        barrage(Config.KEY_MAX_LANDSCAPE, R.string.max_landscape, Config.DEFAULT_MAX_LANDSCAPE)
        barrage(Config.KEY_STEADY_SPEED, R.string.steady_speed, true, summary = R.string.steady_speed_summary)
        barrage(Config.KEY_CLICK_BARRAGE, R.string.barrage_click, false)
        barrage(Config.KEY_PRIVATE_RECORDING, R.string.barrage_recording, false)
        barrage(Config.KEY_PORTRAIT_AREA, R.string.barrage_area_portrait, "", Page.BARRAGE_AREA)
        barrage(Config.KEY_LANDSCAPE_AREA, R.string.barrage_area_landscape, "", Page.BARRAGE_AREA)
        barrage(Config.KEY_EXTRA_APPS, R.string.extra_apps, emptySet<String>(), Page.APPS, R.string.extra_apps_summary)
        add(Feature("photo_compare", Page.GALLERY, R.string.photo_compare))
        add(Feature("photo_exif", Page.GALLERY, R.string.photo_exif))
        add(Feature("navigation", Page.MAIN, R.string.bottom_bar, 1, R.array.navigation_styles, local = true))
        add(Feature("transition", Page.MAIN, R.string.page_transition, 0, R.array.transition_styles, local = true))
        add(Feature("theme", Page.MAIN, R.string.color_scheme, 0, R.array.themes, local = true))
        add(Feature("language", Page.MAIN, R.string.language, 0, R.array.languages, local = true))
        add(Feature("swipe_back", Page.MAIN, R.string.swipe_back, true, local = true))
        add(Feature(Config.KEY_AUTO_PAUSE, Page.RECOVERY, R.string.auto_pause, true))
        add(Feature("backup_save", Page.BACKUP, R.string.backup_save))
        add(Feature("backup_open", Page.BACKUP, R.string.backup_open))
    }
    val byKey = all.associateBy { it.key }
    val backedUp = all.filter { it.defaultValue != null }

    fun index(context: Context): List<SearchItem> {
        val locale = if (context.resources.configuration.locales[0].language == "en") Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH
        val other = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })
        return all.map { feature ->
            fun words(ctx: Context) = buildString {
                append(ctx.getString(feature.title)).append(' ').append(feature.path(ctx))
                if (feature.summary != 0) append(' ').append(ctx.getString(feature.summary))
                if (feature.choices != 0) append(' ').append(ctx.resources.getStringArray(feature.choices).joinToString(" "))
            }
            SearchItem(feature, context.getString(feature.title), feature.path(context), words(context) + " " + words(other))
        }
    }
}

internal data class SearchItem(val feature: Feature, val title: String, val path: String, val words: String)

internal fun List<SearchItem>.matches(query: String): List<SearchItem> {
    if (query.isBlank()) return emptyList()
    val terms = query.trim().split(Regex("\\s+"))
    return filter { item -> terms.all { item.words.contains(it, ignoreCase = true) } }
        .sortedByDescending { it.title.contains(query.trim(), ignoreCase = true) }
}
