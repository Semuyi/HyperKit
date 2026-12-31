package io.github.semuyi.hyperkit.ui

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.Placement
import io.github.semuyi.hyperkit.config.SystemOption
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w420dp-h940dp")
class LayoutScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun open(page: Page): Settings = with(compose) {
        val prefs = activity.getSharedPreferences("editor_test", Context.MODE_PRIVATE)
        val settings = Settings(prefs)
        runOnUiThread {
            activity.setKitContent(ModuleSettings(activity)) {
                PageHost(Modifier) { LayoutScreen(settings, page) {} }
            }
        }
        waitForIdle()
        settings
    }

    @Test fun negativeExactInputDragAndResetSurviveReopening() = with(compose) {
        val settings = open(Page.CLOCK_LAYOUT)
        val target = LayoutTarget.CLOCK
        runOnUiThread { settings.setLayout(LayoutTarget.SPEED, LayoutTarget.SPEED.defaults.copy(normal = Placement(3, -1, 85))) }
        onNodeWithText("水平偏移", useUnmergedTree = true).performTouchInput { click() }
        waitForIdle()
        onNode(hasSetTextAction()).performTextReplacement("-7")
        onNodeWithText("确定").performClick()
        waitForIdle()
        assertEquals(-7, Settings(settings.prefs)[target].normal.x)
        onNodeWithText("垂直偏移").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNode(hasSetTextAction()).performTextReplacement("-99")
        onNodeWithText("确定").assertIsNotEnabled()
        onNodeWithText("取消").performClick()
        waitForIdle()
        assertEquals(0, Settings(settings.prefs)[target].normal.y)
        onNodeWithContentDescription("拖动预览调整位置").performScrollTo().performTouchInput {
            swipe(center, center + Offset(width * .1f, height * .12f), 500)
        }
        waitForIdle()
        assertTrue(settings[target].normal.x > -7)
        assertTrue(settings[target].normal.y > 0)
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))[2]
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(128f)) }
        waitForIdle()
        assertEquals(128, Settings(settings.prefs)[target].normal.scale)
        onNodeWithText("恢复默认").performScrollTo().performClick()
        waitForIdle()
        assertEquals(target.defaults, Settings(settings.prefs)[target])
        assertEquals(Placement(3, -1, 85), Settings(settings.prefs)[LayoutTarget.SPEED].normal)
        onNodeWithText("恢复默认").assertIsNotEnabled()
        Unit
    }

    @Test fun horizontalAndVerticalSlidersRememberTheirOwnValues() = with(compose) {
        val settings = open(Page.BRIGHTNESS_LAYOUT)
        val target = LayoutTarget.BRIGHTNESS
        fun set(index: Int, value: Float) {
            onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))[index]
                .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(value)) }
            waitForIdle()
        }
        set(1, 72f)
        assertEquals(72, settings[target].normal.y)
        onNodeWithText("滑条方向").performClick()
        onNodeWithText("横向滑条").performClick()
        waitForIdle()
        set(0, 28f)
        set(2, 136f)
        val stored = Settings(settings.prefs)[target]
        assertEquals(Placement(50, 72), stored.normal)
        assertEquals(Placement(28, 50, 136), stored.horizontal)
        assertEquals(LayoutTarget.VOLUME.defaults, settings[LayoutTarget.VOLUME])
        assertEquals(0, settings[SystemOption.BRIGHTNESS])
        onNodeWithText("滑条方向").performClick()
        onNodeWithText("竖向滑条").performClick()
        waitForIdle()
        onNodeWithText("72%").assertIsDisplayed()
        onNodeWithText("恢复默认").performScrollTo().performClick()
        waitForIdle()
        assertEquals(target.defaults, Settings(settings.prefs)[target])
    }

    @Test fun draggingHorizontalPreviewPreservesVerticalEditsAndOtherScaling() = with(compose) {
        val settings = open(Page.VOLUME_LAYOUT)
        val target = LayoutTarget.VOLUME
        fun set(index: Int, value: Float) {
            onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))[index]
                .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(value)) }
            waitForIdle()
        }
        set(0, 100f)
        set(1, 0f)
        set(2, 160f)
        val vertical = Placement(100, 0, 160)
        assertEquals(vertical, settings[target].normal)
        onNodeWithText("滑条方向").performClick()
        onNodeWithText("横向滑条").performClick()
        waitForIdle()
        repeat(2) {
            onNodeWithContentDescription("拖动预览调整位置").performScrollTo().performTouchInput {
                swipe(center, center + Offset(width * .22f, height * .09f), 500)
            }
            waitForIdle()
            val stored = Settings(settings.prefs)[target]
            assertEquals(vertical, stored.normal)
            assertTrue(stored.position(true).x > 50)
        }
        onNodeWithText("滑条方向").performClick()
        onNodeWithText("竖向滑条").performClick()
        waitForIdle()
        onNodeWithText("160%").assertIsDisplayed()
        Unit
    }

    @Test fun batterySpacingAndSideAreIndependentOfTheEnabledReadings() = with(compose) {
        val settings = open(Page.READINGS_LAYOUT)
        val target = LayoutTarget.READINGS
        onNodeWithText("读数位置").performClick()
        onNodeWithText("电池后方").performClick()
        waitForIdle()
        assertTrue(Settings(settings.prefs)[target].afterBattery)
        onNodeWithText("与电池的间距", useUnmergedTree = true).performTouchInput { click() }
        waitForIdle()
        onNode(hasSetTextAction()).performTextReplacement("12")
        onNodeWithText("确定").performClick()
        waitForIdle()
        assertEquals(12, Settings(settings.prefs)[target].normal.x)
        assertEquals(0, settings[SystemOption.POWER])
        onNodeWithContentDescription("拖动预览调整位置").performScrollTo().performTouchInput {
            swipe(center, center + Offset(width * .07f, height * .12f), 500)
        }
        waitForIdle()
        val moved = Settings(settings.prefs)[target]
        assertTrue(moved.afterBattery)
        assertTrue(moved.normal.x > 12)
        onNodeWithText("恢复默认").performScrollTo().performClick()
        waitForIdle()
        assertEquals(target.defaults, Settings(settings.prefs)[target])
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h720dp")
    fun allEightEditorsAreReachableOnASmallEnglishScreen() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        fun openRow(title: String) {
            onNodeWithText(title).performScrollTo().performClick()
            waitForIdle()
        }
        fun back() {
            onNodeWithContentDescription("Back").performClick()
            waitForIdle()
        }
        fun verify(vararg pages: Page) {
            for (page in pages) {
                openRow(activity.getString(page.title))
                onNodeWithContentDescription("Drag the preview to reposition").assertIsDisplayed()
                onNodeWithText("Scale").performScrollTo().assertIsDisplayed()
                onNodeWithText("Restore defaults").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
                back()
            }
        }
        openRow("System UI")
        openRow("Status bar")
        openRow("Battery")
        verify(Page.BATTERY_DIGITS_LAYOUT, Page.PERCENT_LAYOUT, Page.READINGS_LAYOUT)
        back()
        openRow("Clock")
        verify(Page.CLOCK_LAYOUT)
        back()
        openRow("Wi-Fi and network speed")
        verify(Page.WIFI_BADGE_LAYOUT, Page.SPEED_LAYOUT)
        back()
        back()
        openRow("Control Center")
        verify(Page.BRIGHTNESS_LAYOUT, Page.VOLUME_LAYOUT)
    }

    @Test fun searchOpensTheEditorAndBackReturnsToItsParent() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithContentDescription("搜索功能").performClick()
        onNode(hasSetTextAction()).performTextInput("Wi-Fi 角标 位置")
        onNodeWithText("Wi-Fi 角标位置与大小").performClick()
        waitForIdle()
        onNodeWithText("水平偏移").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("互换 Wi-Fi 和移动信号").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("仅显示上网卡信号").assertIsDisplayed()
        Unit
    }
}
