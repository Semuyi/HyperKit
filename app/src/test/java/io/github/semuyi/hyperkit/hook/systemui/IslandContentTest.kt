package io.github.semuyi.hyperkit.hook.systemui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class IslandContentTest {
    private val card = """{"baseInfo":{"type":1,"title":"Pickup"}}"""
    private val v2 = """{"param_v2":$card}"""

    @Test
    fun focusTemplateWithoutNativeIslandRequiresOngoingNotification() {
        assertTrue(islandContentAllowed(v2, false, true, false))
        assertFalse(islandContentAllowed(v2, false, false, false))
        assertFalse(islandContentAllowed(v2.replace("Pickup", " "), false, true, false))
        assertFalse(islandContentAllowed(v2.replace(":1", ":9"), false, true, false))
        assertFalse(islandContentAllowed("""{"param_v2":{}}""", false, true, false))
        assertFalse(islandContentAllowed(null, false, true, false))
    }

    @Test
    fun nativeIslandsAndCancelledCardsAreNeverDuplicated() {
        for (param in listOf(
            """{"param_v2":$card,"param_island":{}}""",
            """{"param_v2":{"param_island":{}}}""",
            """{"param_v2":{"cancel":true}}""",
            """{"cancel":true}""",
            "{",
        )) {
            assertFalse(islandContentAllowed(param, true, true, true))
        }
    }

    @Test
    fun nativeFocusAndProgressCanBeDisplayedWithoutTemplate() {
        assertTrue(islandContentAllowed(null, true, true, false))
        assertTrue(islandContentAllowed(null, false, true, true))
    }
}
