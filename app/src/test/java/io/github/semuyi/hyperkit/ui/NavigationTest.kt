package io.github.semuyi.hyperkit.ui

import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.BackEventCompat
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w420dp-h940dp")
class NavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun floatingNavigationAnimation() = navigationMotion(false)

    @Test
    fun homeAndSearchExposeNoPhotoToolsOrImageShareTargets() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithText("系统界面").assertIsDisplayed()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        onNodeWithText("相册工具").assertDoesNotExist()
        onNodeWithContentDescription("搜索功能").performClick()
        onNode(hasSetTextAction()).performTextInput("拍摄参数")
        waitForIdle()
        onNodeWithText("没有找到相关功能").assertIsDisplayed()
        val flags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        for (action in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) {
            val intent = Intent(action).setType("image/jpeg").setPackage(activity.packageName)
            Assert.assertTrue(action, activity.packageManager.queryIntentActivities(intent, flags).isEmpty())
        }
    }

    @Test
    fun remainingHomeDetailSurvivesRecreationAndReturnsToHome() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithText("弹幕通知").performClick()
        waitForIdle()
        onNodeWithContentDescription("返回").assertIsDisplayed()
        activityRule.scenario.recreate()
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("系统界面").assertIsDisplayed()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        Unit
    }

    @Test
    fun trailingSearchIsOnlyOnHomeAndTouchDismissalClearsFocus() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        val search = onNodeWithContentDescription("搜索功能")
        val about = onNodeWithContentDescription("关于")
        val settings = onNodeWithContentDescription("设置")
        Assert.assertTrue(search.getUnclippedBoundsInRoot().left > about.getUnclippedBoundsInRoot().right)
        val shifted = settings.getUnclippedBoundsInRoot().left
        mainClock.autoAdvance = false
        settings.performClick()
        mainClock.advanceTimeBy(100)
        waitForIdle()
        search.assertDoesNotExist()
        val moving = settings.getUnclippedBoundsInRoot().left
        mainClock.advanceTimeBy(980)
        waitForIdle()
        val centered = settings.getUnclippedBoundsInRoot().left
        Assert.assertTrue("Capsule recenters gradually", moving > shifted && moving < centered)
        // About has a continuously animated backdrop, so sample it after the bar settles.
        about.performClick()
        mainClock.advanceTimeBy(1100)
        waitForIdle()
        search.assertDoesNotExist()
        Assert.assertEquals(centered.value, settings.getUnclippedBoundsInRoot().left.value, 1f)
        onNode(hasText("主页") or hasContentDescription("主页")).performClick()
        mainClock.advanceTimeBy(1100)
        mainClock.autoAdvance = true
        waitForIdle()
        search.assertIsDisplayed()
        Assert.assertEquals(shifted.value, settings.getUnclippedBoundsInRoot().left.value, 1f)
        search.performTouchInput { click() }
        waitForIdle()
        onNode(hasSetTextAction()).performTextInput("floating")
        onNodeWithText("点击弹幕直接开小窗").assertIsDisplayed()
        onNodeWithText("系统界面").assertDoesNotExist()
        runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        search.assertIsNotFocused()
        search.performTouchInput { click() }
        waitForIdle()
        onNodeWithText("点击弹幕直接开小窗").assertDoesNotExist()
        onNode(hasSetTextAction()).performTextInput("时钟")
        onNodeWithText("显示秒").performClick()
        waitForIdle()
        search.assertDoesNotExist()
        onNodeWithText("时间格式").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("仅显示上网卡信号").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("控制中心").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        Unit
    }

    @Test
    fun searchJumpToModuleSettingsRemovesTheHomeActionUntilBack() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        val search = onNodeWithContentDescription("搜索功能")
        search.performTouchInput { click() }
        onNode(hasSetTextAction()).performTextInput("普通底栏")
        onNodeWithText("底栏样式").performClick()
        waitForIdle()
        search.assertDoesNotExist()
        onNodeWithText("OS 4 悬浮底栏").assertIsDisplayed()
        runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        search.assertIsDisplayed()
        search.assertIsNotFocused()
        Unit
    }

    @Test
    fun regularBottomBarHasASingleHeaderSearchAction() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNode(hasText("设置") or hasContentDescription("设置")).performClick()
        onNodeWithText("底栏样式").performClick()
        onNodeWithText("普通底栏").performClick()
        waitForIdle()
        onNodeWithContentDescription("搜索功能").assertDoesNotExist()
        onNode(hasText("主页") or hasContentDescription("主页")).performClick()
        waitForIdle()
        val search = onNodeWithContentDescription("搜索功能")
        Assert.assertTrue(search.getUnclippedBoundsInRoot().top.value < 120f)
        search.performClick()
        onNode(hasSetTextAction()).performTextInput("小窗")
        onNodeWithText("点击通知以小窗打开").assertIsDisplayed()
        Unit
    }

    @Test
    fun standardNavigationAnimation() = navigationMotion(true)

    private fun navigationMotion(standard: Boolean) = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        fun tab(label: String) = onNode(hasText(label) or hasContentDescription(label))
        if (standard) {
            tab("设置").performClick()
            onNodeWithText("底栏样式").performClick()
            onNodeWithText("普通底栏").performClick()
            tab("主页").performClick()
            waitForIdle()
        }
        // The covered tab is hidden from accessibility but stays in the drawing tree.
        fun x() = onAllNodes(hasText("主页") or hasContentDescription("主页"), useUnmergedTree = true)
            .onFirst().getUnclippedBoundsInRoot().left.value
        val start = x()
        mainClock.autoAdvance = false
        fun tick(ms: Long) {
            mainClock.advanceTimeBy(ms)
            waitForIdle()
        }
        onNodeWithText("系统界面").performClick()
        tick(125)
        val closing = x()
        Assert.assertTrue("The bar travels left with Home", closing < start - 2)
        tick(510)
        tab("主页").assertDoesNotExist()
        val xCovered = x()
        onNodeWithContentDescription("返回").performClick()
        tick(135)
        val returning = x()
        Assert.assertTrue("The bar returns with Home", returning < start - 2 && returning > xCovered)
        tick(510)
        Assert.assertEquals(start, x(), 1f)
        onNodeWithText("弹幕通知").performClick()
        tick(125)
        runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        tick(1100)
        Assert.assertEquals(start, x(), 1f)
        onNodeWithText("系统界面").assertIsDisplayed()
        Unit
    }

    @Test
    fun backProgressCanReverseCancelAndCommitAtEachDepth() = with(compose) {
        mainClock.advanceTimeBy(3500)
        onNodeWithText("系统界面").performClick()
        onNodeWithText("状态栏").performClick()
        waitForIdle()
        mainClock.autoAdvance = false
        fun tick(ms: Long = 50) {
            mainClock.advanceTimeBy(ms)
            waitForIdle()
        }
        val dispatcher = activity.onBackPressedDispatcher
        fun move(fraction: Float) {
            runOnUiThread {
                val event = BackEventCompat(400f * fraction, 480f, fraction, BackEventCompat.EDGE_LEFT)
                if (fraction == 0f) dispatcher.dispatchOnBackStarted(event) else dispatcher.dispatchOnBackProgressed(event)
            }
            tick()
        }
        fun left() = onNodeWithContentDescription("返回").getUnclippedBoundsInRoot().left.value
        val origin = left()
        move(0f)
        move(.25f)
        val quarter = left()
        move(.65f)
        val far = left()
        Assert.assertTrue("Preview tracks the drag ($origin, $quarter, $far)", quarter > origin + 40 && far > quarter + 90)
        move(.25f)
        Assert.assertEquals(quarter, left(), 1.5f)
        runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        tick(1100)
        Assert.assertEquals(origin, left(), 1f)
        onNodeWithText("仅显示上网卡信号").assertIsDisplayed()
        move(0f)
        move(.6f)
        runOnUiThread { dispatcher.onBackPressed() }
        tick(1100)
        onNodeWithText("状态栏").assertIsDisplayed()
        onNodeWithText("仅显示上网卡信号").assertDoesNotExist()
        move(0f)
        move(.5f)
        runOnUiThread { dispatcher.onBackPressed() }
        tick(1100)
        onNodeWithText("弹幕通知").assertIsDisplayed()
        Unit
    }

    @Test
    @Config(sdk = [34])
    fun expansionPreservesTheParentAndCanBeCancelled() = with(compose) {
        mainClock.advanceTimeBy(3500)
        onNode(hasText("设置") or hasContentDescription("设置")).performClick()
        onNodeWithText("页面转场").performClick()
        onNodeWithText("从条目展开").performClick()
        onNode(hasText("主页") or hasContentDescription("主页")).performClick()
        onNodeWithText("弹幕通知").performClick()
        waitForIdle()
        val dispatcher = activity.onBackPressedDispatcher
        runOnUiThread {
            dispatcher.dispatchOnBackStarted(BackEventCompat(1080f, 600f, 0f, BackEventCompat.EDGE_RIGHT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(510f, 600f, .55f, BackEventCompat.EDGE_RIGHT))
        }
        waitForIdle()
        runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        waitForIdle()
        onNodeWithText("完整显示").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("系统界面").assertIsDisplayed()
        onNodeWithContentDescription("返回").assertDoesNotExist()
        Unit
    }

    @Test
    fun homeToBarrageAndBack() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        onNode(hasText("关于") or hasContentDescription("关于")).assertIsDisplayed()
        onNodeWithText("完整显示").assertDoesNotExist()
        onNodeWithText("弹幕通知").performClick()
        waitForIdle()
        onNodeWithText("完整显示").assertIsDisplayed()
        onNodeWithText("匀速滚动").assertIsDisplayed()
        val apps = onNodeWithText("扩展应用").assertIsDisplayed()
        val y = apps.getUnclippedBoundsInRoot().top
        onRoot().performTouchInput { swipeUp() }
        waitForIdle()
        val moved = y - apps.getUnclippedBoundsInRoot().top
        Assert.assertTrue("Scrolled by only $moved", moved.value > 65f)
        onRoot().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.8f, durationMillis = 450) }
        waitForIdle()
        Assert.assertEquals(y.value, apps.getUnclippedBoundsInRoot().top.value, 1f)
        onNode(hasText("关于") or hasContentDescription("关于")).assertDoesNotExist()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNode(hasText("关于") or hasContentDescription("关于")).assertIsDisplayed()
        onNodeWithText("弹幕通知").performClick()
        waitForIdle()
        runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        onNodeWithText("完整显示").assertDoesNotExist()
        onNode(hasText("关于") or hasContentDescription("关于")).assertIsDisplayed()
        Unit
    }

    @Test
    fun appsReturnsToBarrage() = with(compose) {
        val constructor = io.github.libxposed.service.XposedService::class.java.declaredConstructors.single()
        constructor.isAccessible = true
        val binderType = constructor.parameterTypes.single()
        val binder = java.lang.reflect.Proxy.newProxyInstance(binderType.classLoader, arrayOf(binderType)) { _, method, _ ->
            when (method.name) {
                "getApiVersion" -> 102
                "getFrameworkName" -> "Test"
                "getFrameworkVersion" -> "1"
                "requestRemotePreferences" -> android.os.Bundle()
                else -> null
            }
        }
        val fake = constructor.newInstance(binder) as io.github.libxposed.service.XposedService
        runOnUiThread { (activity.application as io.github.semuyi.hyperkit.App).onServiceBind(fake) }
        waitUntil(5000) { onAllNodesWithText("弹幕通知").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("弹幕通知").performClick()
        waitForIdle()
        onNodeWithText("扩展应用").performClick()
        waitForIdle()
        onNodeWithContentDescription("搜索应用").assertIsDisplayed()
        runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        onNodeWithText("完整显示").assertIsDisplayed()
        onNode(hasText("关于") or hasContentDescription("关于")).assertDoesNotExist()
        onNodeWithText("扩展应用").performClick()
        waitForIdle()
        runOnUiThread { (activity.application as io.github.semuyi.hyperkit.App).onServiceDied(fake) }
        waitForIdle()
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithText("完整显示").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNode(hasText("关于") or hasContentDescription("关于")).assertIsDisplayed()
        Unit
    }

    @Test
    fun statusBarIsUnderSystemUi() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithText("系统界面").performClick()
        waitForIdle()
        onNodeWithText("状态栏").performClick()
        waitForIdle()
        onNodeWithText("仅显示上网卡信号").assertIsDisplayed()
        onNodeWithText("完整显示").assertDoesNotExist()
        onNodeWithContentDescription("返回").performClick()
        waitForIdle()
        onNodeWithText("状态栏").assertIsDisplayed()
        onNodeWithText("仅显示上网卡信号").assertDoesNotExist()
        runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        Unit
    }

    @Test
    fun threeTabsAndSettings() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        fun tab(text: String) = onNode(hasText(text) or hasContentDescription(text))
        tab("主页").assertIsDisplayed()
        tab("设置").performClick()
        waitForIdle()
        onNodeWithText("底栏样式").assertIsDisplayed()
        onNodeWithText("主题").assertIsDisplayed().performClick()
        waitForIdle()
        onNodeWithText("深色").performClick()
        waitForIdle()
        onNodeWithText("深色").assertIsDisplayed()
        onNodeWithText("底栏样式").performClick()
        waitForIdle()
        onNodeWithText("普通底栏").performClick()
        waitForIdle()
        onNodeWithText("普通底栏").assertIsDisplayed()
        onNodeWithText("语言").assertIsDisplayed()
        mainClock.autoAdvance = false
        tab("关于").performClick()
        mainClock.advanceTimeBy(900)
        waitForIdle()
        onNodeWithText("开源许可").assertIsDisplayed().performClick()
        mainClock.advanceTimeBy(900)
        waitForIdle()
        tab("主页").assertDoesNotExist()
        onNodeWithContentDescription("返回").assertIsDisplayed()
        onNodeWithContentDescription("返回").performClick()
        mainClock.advanceTimeBy(900)
        waitForIdle()
        mainClock.advanceTimeBy(600)
        tab("主页").performClick()
        mainClock.advanceTimeBy(900)
        waitForIdle()
        onNodeWithText("弹幕通知").assertIsDisplayed()
        Unit
    }

    @Test
    fun languageSelectionTracksAnExplicitLocaleThatMatchesTheSystem() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNode(hasText("设置") or hasContentDescription("设置")).performClick()
        onNodeWithText("主题").performClick()
        onNodeWithText("浅色").performClick()
        onNodeWithText("语言").performClick()
        onNodeWithText("简体中文").performClick()
        waitForIdle()
        onNodeWithText("简体中文").assertIsDisplayed()
        onNodeWithText("语言").performClick()
        onNodeWithText("跟随系统").performClick()
        waitForIdle()
        onNodeWithText("跟随系统").assertIsDisplayed()
        onNodeWithText("简体中文").assertDoesNotExist()
        Unit
    }

    @Test
    @Config(qualifiers = "en-rUS-w420dp-h940dp")
    fun systemUiSectionsInEnglish() = with(compose) {
        mainClock.advanceTimeBy(3500)
        waitForIdle()
        onNodeWithText("System UI").performClick()
        waitForIdle()
        for ((section, item) in listOf(
            "Status bar" to "Show only the data SIM signal",
            "Notification shade" to "Open notifications in floating windows",
            "HyperIsland" to "Show ongoing progress",
            "Control Center" to "Small tiles per row",
            "Lock screen" to "Hide swipe to unlock hint",
            "Gestures" to "Edge width",
        )) {
            onNodeWithText(section).assertIsDisplayed().performClick()
            waitForIdle()
            onNodeWithText(item).assertIsDisplayed()
            if (section == "Gestures") onNodeWithText("System default").assertIsDisplayed()
            onNodeWithContentDescription("Back").performClick()
            waitForIdle()
        }
    }
}
