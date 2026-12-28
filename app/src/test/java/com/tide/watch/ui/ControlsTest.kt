package com.tide.watch.ui
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.tide.watch.navigation.TideNavigation
import com.tide.watch.ui.components.TideToggle
import com.tide.watch.ui.screens.DemoModel
import com.tide.watch.ui.screens.LogScreen
import com.tide.watch.ui.theme.TideTheme
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35], application = android.app.Application::class)
class ControlsTest {
    init {
        // The Compose test manifest is debug-only. Register the host only in Robolectric's package manager.
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val host = android.content.ComponentName(app, androidx.activity.ComponentActivity::class.java)
        org.robolectric.Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(host)
    }

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun trackCatalogSelectsTopicWithoutAddingRelatedWords() {
        val model = DemoModel()
        compose.setContent {
            TideTheme {
                androidx.compose.foundation.layout.Column {
                    com.tide.watch.ui.screens.TrackPicker(model, model.content.track, dropdown = true) {}
                }
            }
        }
        compose.onNodeWithText("从行业与赛道库选择").performClick()
        compose.onNodeWithText("搜行业、赛道、关键词或代码").performTextInput("滤杯")
        compose.waitUntil(5000) { compose.onAllNodesWithText("手冲咖啡").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("手冲咖啡").performClick()
        compose.runOnIdle {
            org.junit.Assert.assertEquals("手冲咖啡", model.content.track)
            org.junit.Assert.assertEquals(listOf("手冲咖啡"), model.library.words)
        }
    }

    @Test
    fun interactionFilterShowsTitleAndPendingSeparately() {
        val model = DemoModel()
        val like = com.tide.watch.data.AuditLogEntity(1, 1, "已点赞 · 图文 · #abcd1234\n暖色书房", "互动", 1)
        val pending = like.copy(id = 2, action = "收藏待核实 · 视频 · #abcd1234\n小城日落")
        model.logs = kotlinx.coroutines.flow.flowOf(listOf(like.copy(kind = "动作", action = "浏览结束")))
        model.interactionLogs = kotlinx.coroutines.flow.flowOf(listOf(like, pending))
        compose.setContent { TideTheme { androidx.compose.foundation.layout.Column { LogScreen(model) } } }
        compose.onNodeWithText("互动").performClick()
        compose.onNodeWithText("已点赞").assertExists()
        compose.onNodeWithText("暖色书房").assertExists()
        compose.onNodeWithText("收藏待核实").assertExists()
        compose.onNodeWithText("小城日落").assertExists()
        compose.onNodeWithText("浏览结束").assertDoesNotExist()
        compose.onNodeWithText("全部").performClick()
        compose.onNodeWithText("浏览结束").assertExists()
    }

    @Test
    fun largeLogOnlyComposesVisibleRowsAndFiltersAllRecords() {
        val model = DemoModel()
        val records =
            List(500) { index ->
                val kind = if (index == 499) "恢复" else "图文"
                com.tide.watch.data.AuditLogEntity(0L, 1L, "记录-$index", kind, index.toLong())
            }
        model.logs = kotlinx.coroutines.flow.flowOf(records)
        compose.setContent { TideTheme { androidx.compose.foundation.layout.Column { LogScreen(model) } } }
        compose.onNodeWithText("记录-0").assertExists()
        compose.onNodeWithText("记录-499").assertDoesNotExist()
        compose.onNodeWithText("恢复").performClick()
        compose.onNodeWithText("记录-499").assertExists()
        compose.onNodeWithText("记录-0").assertDoesNotExist()
    }

    @Test
    fun taskPanelKeepsStartVisibleAndExpandsOptions() {
        val model = DemoModel()
        compose.setContent { TideTheme { com.tide.watch.ui.screens.CheckScreen(model) } }
        compose.onNodeWithText("开始持续浏览").assertIsDisplayed()
        compose.onNodeWithText("单条视频等待上限").assertDoesNotExist()
        compose.onNodeWithText("高级配置").performScrollTo().performClick()
        compose.onNodeWithText("单条视频等待上限").assertExists()
        compose.onNodeWithText("人工接管").performScrollTo().performClick()
        compose.onNodeWithText("停止触摸后自动继续").assertExists()
        compose.onNodeWithText("开始持续浏览").assertIsDisplayed()
    }

    @Test
    fun trackMenuSelectsAndOpensEditor() {
        val model = DemoModel()
        compose.setContent { TideTheme { com.tide.watch.ui.screens.CheckScreen(model, search = true) } }
        compose.onNodeWithText("当前赛道").performScrollTo().performClick()
        compose.onNodeWithText("美食").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals("美食", model.content.track) }
        compose.onNodeWithText("当前赛道").performScrollTo().performClick()
        compose.onNodeWithText("管理赛道与搜索词").performScrollTo().performClick()
        compose.onNodeWithText("新增赛道").assertExists()
        compose.onNodeWithText("加入当前赛道").assertExists()
    }

    @Test
    fun seventhKeywordEnablesSearchAndSelection() {
        val terms = List(7) { "搜索词$it" }
        var result = -1
        compose.setContent {
            TideTheme { com.tide.watch.ui.screens.KeywordPicker(terms, terms.first()) { result = it } }
        }
        compose.onNodeWithText("本次搜索").performClick()
        compose.onNodeWithText("搜索关键词").performTextInput("没有")
        compose.onNodeWithText("没有匹配的关键词").assertExists()
        compose.onNodeWithText("清空").performClick()
        compose.onNodeWithText("搜索关键词").performTextInput("6")
        compose.onNodeWithText("搜索词6").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(6, result) }
        compose.onNodeWithText("搜索关键词").assertDoesNotExist()
    }

    @Test
    fun sixKeywordsKeepShortcuts() {
        val terms = List(6) { "关键词$it" }
        var result = -1
        compose.setContent {
            TideTheme {
                androidx.compose.foundation.layout.Column {
                    com.tide.watch.ui.screens.KeywordPicker(terms, terms.last()) { result = it }
                }
            }
        }
        compose.onNodeWithText("换个关键词").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(0, result) }
        compose.onNodeWithText("本次搜索").performClick()
        compose.onNodeWithText("搜索关键词").assertDoesNotExist()
        compose.onNodeWithText("关键词2").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(2, result) }
    }

    @Test
    fun searchManyTracks() {
        val model = DemoModel()
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val names = (1..45).map { "超长赛道名称测试$it" }.toSet()
        app.getSharedPreferences("track_words", 0).edit().putStringSet("tracks", names).apply()
        compose.setContent {
            TideTheme {
                androidx.compose.foundation.layout.Column {
                    com.tide.watch.ui.screens.TrackPicker(model, model.content.track) {}
                }
            }
        }
        compose.onNodeWithText("当前赛道").performClick()
        compose.onNodeWithText("搜索赛道").performTextInput("45")
        compose.onNodeWithText("超长赛道名称测试45").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals("超长赛道名称测试45", model.content.track) }
    }

    @Test
    fun accountFollowsLocalChanges() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val account = com.tide.watch.service.OwnProfile
        val prefs = account.preferences(app)
        compose.setContent { TideTheme { com.tide.watch.ui.screens.AccountBadge {} } }
        compose.onNodeWithText("达").assertDoesNotExist()
        compose.runOnIdle { prefs.edit().putString(account.KEY, "潮汐笔记").apply() }
        compose.onNodeWithText("潮汐笔记").assertExists()
        compose.onNodeWithText("潮").assertExists()
        compose.runOnIdle { prefs.edit().putString(account.KEY, "晴天").apply() }
        compose.onNodeWithText("晴天").assertExists()
        compose.runOnIdle { prefs.edit().remove(account.KEY).apply() }
        compose.onNodeWithText("晴天").assertDoesNotExist()
    }

    @Test
    fun storageFailureHasRetry() {
        var called = false
        compose.setContent { TideTheme { com.tide.watch.ui.screens.StartupScreen(true) { called = true } } }
        compose.onNodeWithText("重新加载").performClick()
        org.junit.Assert.assertTrue(called)
    }

    @Test
    fun lockedToggleIgnoresTouches() {
        compose.setContent { TideTheme { TideToggle(true, locked = true) { error("locked") } } }
        compose.onNode(isToggleable()).assertIsNotEnabled().performTouchInput { click() }.assertIsOn()
    }

    @Test
    fun overviewCanPauseAndResume() {
        compose.setContent { TideTheme { TideNavigation() } }
        compose.onNodeWithText("进入控制台").performScrollTo().performClick()
        compose.onNodeWithText("暂停").performClick()
        compose.onNodeWithText("已暂停").assertExists()
        compose.onNodeWithText("继续").performClick()
        compose.onNodeWithText("运行中").assertExists()
    }

    @Test
    fun editsAndStopReachOverview() {
        compose.setContent { TideTheme { TideNavigation() } }

        fun tap(label: String) {
            compose.onNodeWithText(label).performScrollTo().performClick()
        }
        tap("进入控制台")
        tap("赛道与关键词")
        tap("美食")
        compose.onNodeWithText("厨房收纳").assertDoesNotExist()
        tap("家居")
        tap("管理词库")
        tap("厨房收纳")
        compose.onNodeWithText("删除").performClick()
        tap("‹")
        tap("保存")
        compose.onNodeWithText("家居 · 5 个词").assertExists()
        tap("浏览节奏")
        compose.onNodeWithText("不限时长").assertExists()
        tap("温和")
        tap("保存")
        compose.onNodeWithText("温和档").assertExists()
        tap("运行中")
        tap("熔断并停止")
        compose.onNodeWithText("已结束").assertExists()
    }
}
