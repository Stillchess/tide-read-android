package com.tide.watch.ui
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.tide.watch.navigation.TideNavigation
import com.tide.watch.ui.components.TideToggle
import com.tide.watch.ui.theme.TideTheme
import org.junit.Rule
import org.junit.Test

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
}
