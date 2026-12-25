package com.tide.watch.ui
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.tide.watch.navigation.TideNavigation
import com.tide.watch.ui.components.TideToggle
import com.tide.watch.ui.theme.TideTheme
import org.junit.Rule
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35], application = android.app.Application::class)
class ControlsTest {
    @get:Rule
    val compose = createComposeRule()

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
