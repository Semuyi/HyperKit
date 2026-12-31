package io.github.semuyi.hyperkit.ui

import android.content.Context
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.ICON_ORDER
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.Placement
import io.github.semuyi.hyperkit.config.SystemOption
import io.github.semuyi.hyperkit.config.defaultIcons
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config as Device

@RunWith(RobolectricTestRunner::class)
@Device(sdk = [33], qualifiers = "zh-rCN")
class BackupTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val defaults = Features.backedUp.associate { it.key to checkNotNull(it.defaultValue) }
    private val scopes = setOf(
        Config.BARRAGE_PACKAGE, Config.SYSTEM_UI_PACKAGE, Config.SECURITY_PACKAGE,
        Config.PORTAL_PACKAGE, "system",
    )
    private fun compare(text: String, current: Map<String, Any> = defaults, enabled: Set<String> = scopes) =
        Backup.compare(text, current, enabled, { context.resources.getStringArray(it).lastIndex }) { it == "org.example.test" }

    @Test fun oneEntryPerFeatureAndSearchWorksAcrossLanguages() {
        assertEquals(SystemOption.entries.toSet(), Features.system.keys)
        assertEquals(Features.all.size, Features.byKey.size)
        val index = Features.index(context)
        fun hits(text: String) = index.matches(text).map { it.feature.key }
        assertTrue(hits("  ").isEmpty())
        assertTrue(SystemOption.SECONDS.key in hits("时钟 CLOCK"))
        assertTrue(Config.KEY_CLICK_BARRAGE in hits("FLOATING 弹幕"))
        assertTrue("navigation" in hits("普通底栏"))
        assertTrue(hits("相册").isEmpty())
        assertTrue(hits("Photo tools").isEmpty())
        assertTrue(hits("不存在的设置").isEmpty())
    }

    @Test fun exportRoundTripsOnlyDeclaredSettingsAndSkipsCommands() {
        val stored = defaults + mapOf(Config.KEY_RETRY to "once", Config.KEY_PAUSED to setOf("clock"),
            "tile_5g" to true, "backup_save" to true, "unknown" to 3)
        val text = Backup.encode(stored)
        assertEquals(Backup.encode(defaults), text)
        assertEquals(Review(emptyList(), emptySet(), emptySet(), 0), compare(text))
        val prefs = context.getSharedPreferences("remote_test", Context.MODE_PRIVATE)
        val local = ModuleSettings(context)
        val session = BackupSession(context, local, prefs, null)
        val incoming = mapOf(
            "theme" to 2, "navigation" to 0, "transition" to 1, "swipe_back" to false,
            Config.KEY_MAX_PORTRAIT to 137, Config.KEY_PRIVATE_RECORDING to true,
            Config.KEY_LANDSCAPE_AREA to "1,5,77,55", Config.KEY_EXTRA_APPS to setOf("org.example.test"),
            Config.KEY_PORTAL_SEARCH_URL to "https://www.bing.com/search?q=%s",
            ICON_ORDER to defaultIcons.reversed().joinToString(","),
        )
        val review = compare(Backup.encode(incoming))
        assertTrue(prefs.all.isEmpty())
        assertEquals(incoming, review.changes.associate { it.feature.key to it.new })
        session.writeRemote(review)
        assertEquals(0, local.theme)
        session.writeLocal(review)
        assertEquals(2, local.theme)
        assertEquals(137, Settings(prefs).maxPortrait)
        assertEquals(Backup.encode(defaults + incoming), session.export())
        assertTrue(compare(session.export(), defaults + incoming).changes.isEmpty())
    }

    @Test fun allLayoutsAreSearchableAndBackedUpWithoutChangingUnrelatedSettings() {
        val index = Features.index(context)
        val entries = LayoutTarget.entries.associate { item ->
            val feature = Features.byKey.getValue(item.key)
            assertSame(item, feature.page.layout)
            assertEquals(Config.SYSTEM_UI_PACKAGE, feature.scope)
            assertTrue(index.matches("偏移 size").any { it.feature == feature })
            val layout = item.defaults.copy(normal = item.defaults.normal.copy(scale = 121))
            item.key to item.encode(layout)
        }
        assertTrue(index.matches("功率 位置").any { it.feature.page.layout == LayoutTarget.READINGS })
        val review = compare(Backup.encode(entries))
        assertEquals(entries, review.changes.associate { it.feature.key to it.new })
        val prefs = context.getSharedPreferences("layout_import", Context.MODE_PRIVATE)
        val session = BackupSession(context, ModuleSettings(context), prefs, null)
        session.writeRemote(review)
        val settings = Settings(prefs)
        for (item in LayoutTarget.entries) assertEquals(121, settings[item].normal.scale)
        assertEquals(0, settings[SystemOption.BRIGHTNESS])
        val after = LayoutTarget.BRIGHTNESS.defaults.withPosition(true, Placement(85, 33, 90))
        settings.setLayout(LayoutTarget.BRIGHTNESS, after)
        settings.setLayout(LayoutTarget.CLOCK, LayoutTarget.CLOCK.defaults)
        assertFalse(prefs.contains(LayoutTarget.CLOCK.key))
        assertEquals(after, Settings(prefs)[LayoutTarget.BRIGHTNESS])
        assertEquals(121, Settings(prefs)[LayoutTarget.VOLUME].normal.scale)
        val restored = compare(session.export())
        assertTrue(restored.changes.none { it.feature.key == LayoutTarget.CLOCK.key })
        assertTrue(restored.changes.single { it.feature.page.layout == LayoutTarget.BRIGHTNESS }
            .let { it.feature.describe(it.new, context.resources) }.contains("横向滑条"))
        assertEquals(setOf(Config.SYSTEM_UI_PACKAGE), compare(session.export(), enabled = emptySet()).scopes.intersect(setOf(Config.SYSTEM_UI_PACKAGE)))
        assertThrows(IllegalArgumentException::class.java) {
            compare(Backup.encode(mapOf(LayoutTarget.CLOCK.key to "0,0,999")))
        }
    }

    @Test fun missingScopesAndOutdatedKeysDoNotApply() {
        val text = """{"format":"HyperKit","version":1,"settings":{"theme":2,"oldKey":4,
            "${Config.KEY_PAUSED}":["clock"],"${SystemOption.BACK_EDGE.key}":1,
            "${Config.KEY_FULL_TEXT}":false,"${Config.KEY_DATA_SIM_ONLY}":true}}"""
        val review = compare(text, enabled = emptySet())
        assertEquals(2, review.unsupported)
        assertEquals(scopes - Config.SECURITY_PACKAGE - Config.PORTAL_PACKAGE, review.scopes)
        assertEquals("theme", review.changes.single().feature.key)
        val partial = compare(text, enabled = setOf(Config.BARRAGE_PACKAGE))
        assertEquals(2, partial.changes.size)
        assertEquals(scopes - Config.BARRAGE_PACKAGE - Config.SECURITY_PACKAGE - Config.PORTAL_PACKAGE, partial.scopes)
    }

    @Test fun missingAppsAreReportedAndNeverEraseTheInstalledSelection() {
        val app = "org.example.test"
        val missing = setOf("org.example.gone", "com.tencent.mm", "io.github.semuyi.hyperkit")
        val current = defaults + (Config.KEY_EXTRA_APPS to setOf(app))
        val review = compare(Backup.encode(mapOf(Config.KEY_EXTRA_APPS to missing)), current)
        assertEquals(missing, review.packages)
        assertTrue(review.changes.isEmpty())
        val mixed = compare(Backup.encode(mapOf(Config.KEY_EXTRA_APPS to missing + app)))
        assertEquals(setOf(app), mixed.changes.single().new)
        assertEquals(emptySet<String>(), compare(Backup.encode(mapOf(Config.KEY_EXTRA_APPS to emptySet<String>())), current).changes.single().new)
    }

    @Test fun slotAndDataSimFollowTheSameExclusionAsTheLiveSwitches() {
        val slot = SystemOption.HIDE_SLOT.key
        val data = Config.KEY_DATA_SIM_ONLY
        fun applyChanges(values: Map<String, Any>, current: Map<String, Any>) =
            compare(Backup.encode(values), defaults + current).changes.associate { it.feature.key to it.new }
        assertEquals(mapOf(data to true, slot to 0), applyChanges(mapOf(data to true), mapOf(slot to 2)))
        assertEquals(mapOf(data to false, slot to 1), applyChanges(mapOf(slot to 1), mapOf(data to true)))
        assertThrows(IllegalArgumentException::class.java) { applyChanges(mapOf(slot to 2, data to true), emptyMap()) }
    }

    @Test fun malformedOrOversizedBackupIsRejectedBeforeWriting() {
        for ((key, value) in listOf("theme" to 3, "language" to -1, "navigation" to "1",
            Config.KEY_MAX_PORTRAIT to 9, Config.KEY_MAX_LANDSCAPE to 201, Config.KEY_FULL_TEXT to "true",
            Config.KEY_LANDSCAPE_AREA to "1,90,30,99", ICON_ORDER to "volume,volume",
            Config.KEY_EXTRA_APPS to setOf("invalid name"), SystemOption.SECONDS.key to 2,
            Config.KEY_PORTAL_SEARCH_URL to "example.com/search?q=%s",
            Config.KEY_PORTAL_SEARCH_URL to "https://www.bing.com/search")) {
            assertThrows(key, IllegalArgumentException::class.java) { compare(Backup.encode(mapOf(key to value))) }
        }
        assertThrows(IllegalArgumentException::class.java) { compare(Backup.encode(defaults).replace("HyperKit", "other")) }
        assertThrows(IllegalArgumentException::class.java) { compare("""{"version":2,"format":"HyperKit","settings":{}}""") }
        assertThrows(IllegalArgumentException::class.java) { readBackup(ByteArray(512 * 1024 + 1).inputStream()) }
        assertThrows(java.nio.charset.CharacterCodingException::class.java) { readBackup(byteArrayOf(-1).inputStream()) }
        assertEquals("测试", readBackup("测试".byteInputStream()))
    }
}
