package io.github.semuyi.hyperkit.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w420dp-h940dp")
class MainPagerTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before fun launch() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        // About has a continuous background animation.
        mainClock.autoAdvance = false
    }

    private fun tick(ms: Long = 950) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun tab(name: String) = compose.onNode(hasText(name) or hasContentDescription(name))
    private val search get() = compose.onNodeWithContentDescription("搜索功能")

    private fun swipe(forward: Boolean) {
        compose.onRoot().performTouchInput {
            val from = if (forward) .85f else .15f
            swipe(percentOffset(from, .48f), percentOffset(1f - from, .48f), 380)
        }
        tick()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tick()
    }

    private fun checkPages() = with(compose) {
        search.assertIsDisplayed()
        onNodeWithText("底栏样式").assertDoesNotExist()
        swipe(true)
        onNodeWithText("底栏样式").assertIsDisplayed()
        onNodeWithText("系统界面").assertDoesNotExist()
        search.assertDoesNotExist()
        swipe(true)
        onNodeWithText("开源许可").assertIsDisplayed()
        onNodeWithText("底栏样式").assertDoesNotExist()
        search.assertDoesNotExist()
        swipe(false)
        onNodeWithText("主题").assertIsDisplayed()
        search.assertDoesNotExist()
        swipe(false)
        onNodeWithText("系统界面").assertIsDisplayed()
        search.assertIsDisplayed()
        Unit
    }

    @Test fun glassTabsSwipeInBothDirections() = checkPages()

    @Test fun standardTabsSwipeInBothDirections() = with(compose) {
        tab("设置").performClick()
        tick()
        onNodeWithText("底栏样式").performClick()
        tick()
        onNodeWithText("普通底栏").performClick()
        tick()
        swipe(false)
        checkPages()
        assertTrue(search.getUnclippedBoundsInRoot().top.value < 120f)
    }

    @Test fun springMovesContentAndRapidTapsEndOnTheLastDestination() = with(compose) {
        val start = onNodeWithText("系统界面").getUnclippedBoundsInRoot().left.value
        tab("设置").performClick()
        tick(90)
        val moving = onAllNodesWithText("系统界面", useUnmergedTree = true).onFirst()
            .getUnclippedBoundsInRoot().left.value
        assertTrue("Content must slide horizontally ($start -> $moving)", moving < start - 5)
        search.assertDoesNotExist()
        tab("关于").performClick()
        tick(70)
        tab("主页").performClick()
        tick(60)
        tab("设置").performClick()
        tick()
        onNodeWithText("底栏样式").assertIsDisplayed()
        search.assertDoesNotExist()
        tab("关于").performClick()
        tick()
        onNodeWithText("开源许可").assertIsDisplayed()
        back()
        onNodeWithText("系统界面").assertIsDisplayed()
        search.assertIsDisplayed()
        Unit
    }

    @Test fun verticalScrollAndShortDragDoNotLeaveHomeAndSearchBlocksPaging() = with(compose) {
        onRoot().performTouchInput { swipe(percentOffset(.53f, .76f), percentOffset(.5f, .26f), 430) }
        tick()
        onRoot().performTouchInput { swipe(percentOffset(.6f, .49f), percentOffset(.47f, .5f), 620) }
        tick()
        search.assertIsDisplayed()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        search.performClick()
        tick()
        onNode(hasSetTextAction()).performTextInput("普通底栏")
        tick()
        swipe(true)
        onNode(hasSetTextAction()).assertIsDisplayed()
        onNodeWithText("底栏样式").assertIsDisplayed()
        back()
        search.assertIsDisplayed()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        Unit
    }

    @Test fun searchForASettingsDetailReturnsToSettingsBeforeHome() = with(compose) {
        search.performClick()
        tick()
        onNode(hasSetTextAction()).performTextInput("异常功能")
        tick()
        onNodeWithText("自动暂停异常功能").performClick()
        tick()
        onNodeWithContentDescription("返回").assertIsDisplayed()
        tab("主页").assertDoesNotExist()
        back()
        onNodeWithText("底栏样式").assertIsDisplayed()
        search.assertDoesNotExist()
        back()
        search.assertIsDisplayed()
        Unit
    }

    @Test fun horizontalDragAcrossASearchResultDoesNotActivateIt() = with(compose) {
        search.performClick()
        tick()
        onNode(hasSetTextAction()).performTextInput("floating")
        tick()
        val hit = onNodeWithText("底栏样式")
        hit.performTouchInput {
            swipe(percentOffset(.85f, .5f), percentOffset(.15f, .5f), 360)
        }
        tick()
        onNode(hasSetTextAction()).assertIsDisplayed()
        hit.performTouchInput { click() }
        tick()
        onNodeWithText("OS 4 悬浮底栏").assertIsDisplayed()
        search.assertDoesNotExist()
        Unit
    }

    @Test fun pageTracksFingerAndCanReturnToItsStartingPosition() = with(compose) {
        val start = onNodeWithText("系统界面").getUnclippedBoundsInRoot().left.value
        val screen = onRoot()
        screen.performTouchInput {
            down(percentOffset(.86f, .47f))
            moveTo(percentOffset(.52f, .47f), 225)
        }
        tick(64)
        val dragged = onNodeWithText("系统界面").getUnclippedBoundsInRoot().left.value
        assertTrue("page follows drag ($start -> $dragged)", dragged < start - 40)
        screen.performTouchInput {
            moveTo(percentOffset(.82f, .47f), 290)
            advanceEventTime(210)
            up()
        }
        tick()
        assertEquals(start, onNodeWithText("系统界面").getUnclippedBoundsInRoot().left.value, 1f)
        search.assertIsDisplayed()
        Unit
    }

    @Test fun recreatingDuringADragRestoresAWholePage() = with(compose) {
        val home = onNodeWithText("系统界面")
        val start = home.getUnclippedBoundsInRoot().left.value
        onRoot().performTouchInput {
            down(percentOffset(.85f, .45f))
            moveTo(percentOffset(.56f, .45f), 230)
        }
        tick(64)
        assertTrue(home.getUnclippedBoundsInRoot().left.value < start - 40)
        activityRule.scenario.recreate()
        tick(3500)
        assertEquals(start, home.getUnclippedBoundsInRoot().left.value, 1f)
        search.assertIsDisplayed()
        Unit
    }

    @Test fun settingsScrollSurvivesSwipingAndReturningFromADetail() = with(compose) {
        mainClock.autoAdvance = true
        swipe(true)
        val bottom = onNodeWithText("备份与恢复")
        val expanded = bottom.getUnclippedBoundsInRoot().top.value
        onRoot().performTouchInput {
            swipe(percentOffset(.51f, .76f), percentOffset(.53f, .23f), 380)
        }
        tick()
        val scrolled = bottom.getUnclippedBoundsInRoot().top.value
        assertTrue("vertical list scrolled", scrolled < expanded)
        swipe(false)
        swipe(true)
        assertEquals(scrolled, bottom.getUnclippedBoundsInRoot().top.value, 2f)
        bottom.performClick()
        waitForIdle()
        onNodeWithText("导出配置").assertIsDisplayed()
        tab("主页").assertDoesNotExist()
        runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        onNodeWithText("导出配置").assertDoesNotExist()
        onNodeWithText("底栏样式").assertIsDisplayed()
        assertEquals(scrolled, bottom.getUnclippedBoundsInRoot().top.value, 2f)
        search.assertDoesNotExist()
        Unit
    }
}
