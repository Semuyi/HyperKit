package io.github.semuyi.hyperkit.hook.portal

import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.station.StationWord
import io.github.semuyi.hyperkit.ui.Features
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalTextTest {
    private class FakeSegment(private val word: String, private val needBlank: Boolean) {
        fun getWord(): String = word
        fun isNeedBlank(): Boolean = needBlank
    }

    private class FakeAdapter(
        @Suppress("unused") private val mSegments: List<Any>,
    )

    @Test fun fallbackUsesAllWordsOnlyWithoutSelection() {
        val words = listOf(StationWord("a", false), StationWord("b", true), StationWord("中", false))
        assertEquals("a b 中", fallbackAllText(0, words, null))
        assertEquals("a||b||中", fallbackAllText(0, words, "||"))
        assertNull(fallbackAllText(1, words, null))
        assertNull(fallbackAllText(0, emptyList(), "||"))
    }

    @Test fun adapterWordsMirrorLiveSegments() {
        val adapter = FakeAdapter(listOf(FakeSegment("a", false), FakeSegment("b", true), FakeSegment("文", false)))
        assertEquals("a b 文", adapterAllText(adapter))
        assertEquals(listOf(StationWord("a", false), StationWord("b", true), StationWord("文", false)), adapterWords(adapter))
    }

    @Test fun newPortalEnhancementsAreBackedUpBooleanFeatures() {
        for (key in listOf(Config.KEY_PORTAL_TEXT_EASY, Config.KEY_PORTAL_LONG_PRESS)) {
            assertTrue(key in Config.PORTAL_KEYS)
            assertTrue(key in Config.PORTAL_BOOLEAN_KEYS)
            assertFalse(key in Config.PORTAL_CHOICE_KEYS)
            assertFalse(Config.booleanDefault(key))
            val feature = Features.byKey.getValue(key)
            assertEquals(Config.PORTAL_PACKAGE, feature.scope)
            assertTrue(feature in Features.backedUp)
        }
    }
}
