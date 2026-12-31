package io.github.semuyi.hyperkit.ui

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.BarrageArea
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.FaultReceiver
import io.github.semuyi.hyperkit.config.ICON_ORDER
import io.github.semuyi.hyperkit.config.SystemOption
import io.github.semuyi.hyperkit.config.defaultIcons
import io.github.libxposed.service.XposedService
import kotlinx.serialization.json.*
import java.io.InputStream

private const val MAX_BYTES = 512 * 1024
private const val VERSION = 1
private val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+")

internal data class Change(val feature: Feature, val old: Any, val new: Any)
internal data class Review(
    val changes: List<Change>,
    val scopes: Set<String>,
    val packages: Set<String>,
    val unsupported: Int,
)

internal fun readBackup(input: InputStream): String {
    val bytes = input.readNBytes(MAX_BYTES + 1)
    require(bytes.size <= MAX_BYTES)
    return bytes.decodeToString(throwOnInvalidSequence = true)
}

/** Only the declared values travel between devices. Framework state and commands are never exported. */
internal object Backup {
    fun encode(data: Map<String, Any>): String = buildJsonObject {
        put("format", "HyperKit")
        put("version", VERSION)
        putJsonObject("settings") {
            for (field in Features.backedUp) {
                when (val value = data[field.key]) {
                    is String -> put(field.key, value)
                    is Boolean -> put(field.key, value)
                    is Int -> put(field.key, value)
                    is Set<*> -> putJsonArray(field.key) { value.filterIsInstance<String>().sorted().forEach { add(it) } }
                }
            }
        }
    }.toString().also { require(it.toByteArray().size <= MAX_BYTES) }

    fun compare(
        text: String,
        current: Map<String, Any>,
        enabledScopes: Set<String>,
        lastChoice: (Int) -> Int,
        installed: (String) -> Boolean,
    ): Review {
        val doc = Json.parseToJsonElement(text).jsonObject
        require(doc["format"] == JsonPrimitive("HyperKit") && doc["version"] == JsonPrimitive(VERSION))
        val data = doc.getValue("settings").jsonObject
        val scopes = mutableSetOf<String>()
        val missing = mutableSetOf<String>()
        val incoming = mutableMapOf<Feature, Any>()
        var unsupported = 0
        for ((key, raw) in data) {
            val feature = Features.byKey[key]
            if (feature?.defaultValue == null) {
                unsupported++
                continue
            }
            if (feature.scope != null && feature.scope !in enabledScopes) {
                scopes += feature.scope
                continue
            }
            if (key !in current) {
                unsupported++
                continue
            }
            val value = when (feature.defaultValue) {
                is Boolean -> raw.jsonPrimitive.also { require(!it.isString) }.boolean
                is Int -> {
                    val range = when {
                        key == Config.KEY_MAX_PORTRAIT || key == Config.KEY_MAX_LANDSCAPE -> Config.LENGTH_RANGE
                        feature.choices != 0 -> 0..lastChoice(feature.choices)
                        else -> 0..1
                    }
                    raw.jsonPrimitive.also { require(!it.isString) }.int.also { require(it in range) }
                }
                is String -> {
                    val s = raw.jsonPrimitive.also { require(it.isString) }.content
                    if (s.isNotEmpty()) {
                        val target = feature.page.layout
                        if (target != null) {
                            val layout = requireNotNull(target.parse(s))
                            require(target.encode(layout) == s)
                        } else if (key == ICON_ORDER) {
                            val icons = s.split(',')
                            require(icons.size == defaultIcons.size && icons.toSet() == defaultIcons.toSet())
                        } else if (key == Config.KEY_PORTAL_SEARCH_URL) {
                            require(Config.SEARCH_TEMPLATE.matches(s))
                        } else require(BarrageArea.parse(s)?.encode() == s)
                    }
                    s
                }
                is Set<*> -> {
                    val array = raw.jsonArray
                    require(array.size <= 2048)
                    val selected = mutableSetOf<String>()
                    for (entry in array) {
                        val name = entry.jsonPrimitive.also { require(it.isString) }.content
                        require(name.length <= 255 && packageName.matches(name))
                        if (name in Config.STOCK_APPS || name == "io.github.semuyi.hyperkit" || !installed(name)) {
                            missing += name
                        } else selected += name
                    }
                    if (selected.isEmpty() && array.isNotEmpty()) continue
                    selected
                }
                else -> error("Unsupported value")
            }
            incoming[feature] = value
        }
        // A partial import must respect the same mutual exclusion as editing either switch.
        val sim = Features.byKey.getValue(Config.KEY_DATA_SIM_ONLY)
        val slot = Features.system.getValue(SystemOption.HIDE_SLOT)
        if (incoming[sim] == true) {
            require((incoming[slot] ?: 0) == 0)
            incoming[slot] = 0
        } else if ((incoming[slot] ?: 0) != 0) incoming[sim] = false
        val changes = Features.backedUp.mapNotNull { feature ->
            val old = current[feature.key] ?: return@mapNotNull null
            val next = incoming[feature] ?: return@mapNotNull null
            if (old == next) null else Change(feature, old, next)
        }
        return Review(changes, scopes, missing, unsupported)
    }
}

internal class BackupSession(
    private val context: Context,
    private val local: ModuleSettings,
    private val prefs: SharedPreferences?,
    private val service: XposedService?,
) {
    private fun snapshot(): Map<String, Any> = buildMap {
        put("theme", local.theme)
        put("navigation", local.navigation)
        put("transition", local.transition)
        put("language", local.language)
        put("swipe_back", local.swipeBack)
        val remote = prefs?.all ?: return@buildMap
        for (field in Features.backedUp) {
            if (!field.local) put(field.key, remote[field.key] ?: checkNotNull(field.defaultValue))
        }
    }

    fun export() = Backup.encode(snapshot())

    fun preview(text: String): Review {
        val pm = context.packageManager
        val scopes = service?.scope.orEmpty().filterTo(mutableSetOf()) { name ->
            name == "system" || runCatching { pm.getApplicationInfo(name, 0) }.isSuccess
        }
        return Backup.compare(text, snapshot(), scopes, { context.resources.getStringArray(it).lastIndex }) { name ->
            runCatching { pm.getApplicationInfo(name, 0) }.isSuccess
        }
    }

    /** Commit the remote batch before making any local change, and change the locale last. */
    fun writeRemote(review: Review) {
        val remote = review.changes.filterNot { it.feature.local }
        if (remote.isEmpty()) return
        val target = checkNotNull(prefs)
        val edit = target.edit()
        for (change in remote) {
            val key = change.feature.key
            when (val value = change.new) {
                is Int -> edit.putInt(key, value)
                is Boolean -> edit.putBoolean(key, value)
                is String -> if (value.isEmpty()) edit.remove(key) else edit.putString(key, value)
                is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        check(edit.commit())
        if (remote.any { it.feature.key == Config.KEY_AUTO_PAUSE }) FaultReceiver.sync(context, target)
    }

    fun writeLocal(review: Review) {
        val values = review.changes.filter { it.feature.local }.associate { it.feature.key to it.new }
        (values["theme"] as? Int)?.let(local::setThemeMode)
        (values["navigation"] as? Int)?.let(local::setBarStyle)
        (values["transition"] as? Int)?.let(local::setTransitionStyle)
        (values["swipe_back"] as? Boolean)?.let(local::updateSwipeBack)
        (values["language"] as? Int)?.let(local::selectLanguage)
    }
}

internal fun Feature.describe(value: Any, resources: Resources): String = when {
    value is Boolean -> resources.getString(if (value) R.string.value_on else R.string.value_off)
    value is Int && choices != 0 -> resources.getStringArray(choices).getOrNull(value) ?: value.toString()
    value is Int && defaultValue == 0 -> resources.getString(if (value != 0) R.string.value_on else R.string.value_off)
    value is Int -> resources.getString(R.string.length_value, value)
    value is Set<*> -> if (value.isEmpty()) resources.getString(R.string.none_selected) else value.joinToString()
    value == "" -> resources.getString(R.string.backup_stock)
    value is String && page.layout != null -> page.layout.describeLayout(resources, page.layout.parse(value) ?: page.layout.defaults)
    value is String && key != ICON_ORDER -> BarrageArea.parse(value)?.run {
        resources.getString(R.string.barrage_area_size, width, height, left, top)
    } ?: value
    else -> value.toString()
}
