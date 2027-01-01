package io.github.semuyi.hyperkit.ui

import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.semuyi.hyperkit.station.StationRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w420dp-h940dp")
class StationScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun clearStation() {
        StationRepository.forContext(compose.activity.applicationContext).clear()
    }

    private fun openStation() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithText("传送门").assertIsDisplayed().performClick()
        waitForIdle()
        onNodeWithText("打开中转站").assertIsDisplayed().performClick()
        waitForIdle()
        Unit
    }

    @Test
    fun portalEntryOpensStationAndBackReturnsToPortal() = with(compose) {
        openStation()
        onNodeWithText("中转站还是空的").assertIsDisplayed()
        onNodeWithText("长按识别图片或文字后，点卡片上的「中转站」就能保存到这里").assertIsDisplayed()
        onNodeWithText("图片").assertIsDisplayed()
        onNodeWithText("文字").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("打开中转站").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("系统界面").assertIsDisplayed()
        Unit
    }

    @Test
    fun stationPageRendersIndependentOfModuleBindTimeout() = with(compose) {
        // The module bind timeout is 3 seconds; once open, Station must not wait for module settings.
        openStation()
        mainClock.advanceTimeBy(100)
        waitForIdle()
        onNodeWithText("中转站还是空的").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("打开中转站").assertIsDisplayed()
        Unit
    }

    @Test
    fun textItemsCopyDeleteAndClear() = with(compose) {
        val repository = StationRepository.forContext(activity.applicationContext)
        runOnUiThread { repository.addText("长按识别的文字") }
        openStation()
        waitUntil(5_000) { onAllNodesWithText("1 项").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("文字").performClick()
        waitForIdle()
        onNodeWithText("长按识别的文字").assertIsDisplayed()

        onNodeWithText("复制").performClick()
        waitForIdle()
        val clipboard = activity.getSystemService(ClipboardManager::class.java)
        assertEquals("长按识别的文字", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        onNodeWithText("删除").performClick()
        waitForIdle()
        onNodeWithText("删除这一项？").assertIsDisplayed()
        onNodeWithText("取消").performClick()
        waitForIdle()
        onNodeWithText("长按识别的文字").assertIsDisplayed()

        onNodeWithContentDescription("清空中转站").performClick()
        waitForIdle()
        onNodeWithText("清空中转站？").assertIsDisplayed()
        onNodeWithText("清空").performClick()
        waitUntil(5_000) { onAllNodesWithText("中转站还是空的").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun imageTabShowsStoredItems() = with(compose) {
        val repository = StationRepository.forContext(activity.applicationContext)
        val source = java.io.File(activity.cacheDir, "station-test.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        runOnUiThread { repository.addImage(source, 100, 80) }
        openStation()
        waitUntil(5_000) { onAllNodesWithText("1 项").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("图片").assertIsDisplayed()
        onNodeWithText("1 项").assertIsDisplayed()
        onNodeWithText("100 × 80", useUnmergedTree = true).assertExists()
        Unit
    }

    @Test
    fun emptyTabMessagesAppearAfterLoading() = with(compose) {
        val repository = StationRepository.forContext(activity.applicationContext)
        runOnUiThread { repository.addText("只有文字") }
        openStation()
        waitUntil(5_000) { onAllNodesWithText("1 项").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("还没有保存的图片").assertIsDisplayed()
        onNodeWithText("文字").performClick()
        waitForIdle()
        onNodeWithText("只有文字").assertIsDisplayed()
        Unit
    }
}
