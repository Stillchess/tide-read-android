package com.tide.watch.navigation
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import androidx.navigation.compose.*
import com.tide.watch.R
import com.tide.watch.ui.components.*
import com.tide.watch.ui.screens.*
import com.tide.watch.ui.theme.*

internal enum class Page(val title: String, val tab: String = "", val icon: Int = 0) {
    START("启动与须知"),
    HOME("今日概览", "首页", R.drawable.home),
    CONTENT("赛道与内容"),
    PACE("浏览节奏"),
    RUN("运行中"),
    OVERLAY("悬浮窗"),
    SEARCH("关键词浏览"),
    ERRORS("异常处理"),
    WORDS("关键词库"),
    CHECK("任务设置", "策略", R.drawable.alerts),
    LOG("审计日志", "日志", R.drawable.logs),
    ALERT("告警中心"),
    DEVICE("账号与设备"),
    SETTINGS("设置", "设置", R.drawable.me),
    STATS("数据与效果"),
}

@Composable
internal fun TideNavigation(model: DemoModel = androidx.lifecycle.viewmodel.compose.viewModel()) {
    val nav = rememberNavController()
    NavHost(
        nav,
        Page.START.name,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
    ) {
        Page.entries.forEach { page ->
            composable(page.name) {
                Frame(model, page, { nav.popBackStack() }) { next ->
                    nav.navigate(next.name) {
                        if (next.tab.isNotEmpty()) popUpTo(Page.HOME.name)
                        launchSingleTop = true
                    }
                }
            }
        }
    }
}

@Composable
private fun Frame(
    model: DemoModel,
    page: Page,
    back: () -> Unit,
    open: (Page) -> Unit,
) {
    if (page == Page.RUN) {
        RunScreen(model, back)
        return
    }
    if (page == Page.OVERLAY) {
        OverlayScreen(back)
        return
    }
    Scaffold(bottomBar = { if (page.tab.isNotEmpty()) TideBottomNav(page, open, model.pending) }) { padding ->
        if (page == Page.CHECK || page == Page.SEARCH) {
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (page == Page.SEARCH) {
                    Box(Modifier.padding(horizontal = Gutter)) { TideTopBar(page.title, back) }
                    SearchScreen(model)
                } else {
                    CheckScreen(model)
                }
            }
            return@Scaffold
        }
        if (page == Page.LOG) {
            Column(Modifier.padding(padding).fillMaxSize()) {
                Spacer(Modifier.height(12.dp))
                LogScreen(model)
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(Gutter),
            verticalArrangement = Arrangement.spacedBy(Gap),
        ) {
            if (page !in listOf(Page.START, Page.HOME, Page.CONTENT, Page.WORDS, Page.PACE)) {
                TideTopBar(
                    page.title,
                    back,
                )
            }
            when (page) {
                Page.START -> WelcomeScreen { open(Page.HOME) }
                Page.HOME -> if (model.local == null) HomeScreen(open, model) else ActualScreen(model, false, open)
                Page.CONTENT -> ContentScreen(model, back) { open(Page.WORDS) }
                Page.PACE -> PaceScreen(model, back)
                Page.WORDS -> WordsScreen(model, back)
                Page.SETTINGS -> SettingsScreen(model, open)
                Page.OVERLAY -> Unit
                Page.RUN -> Unit
                Page.LOG -> Unit
                Page.ALERT -> AlertScreen(model, open)
                Page.CHECK -> Unit
                Page.DEVICE -> DeviceScreen(model)
                Page.STATS -> ActualScreen(model, true, open)
                Page.SEARCH -> Unit
                Page.ERRORS -> ErrorsScreen(model)
            }
        }
    }
}

@Composable
private fun TideTopBar(
    title: String,
    back: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(back, contentPadding = PaddingValues(0.dp)) { Text("‹", fontSize = 32.sp, color = Ink) }
        Text(title, style = Heading)
    }
}

@Composable
private fun TideBottomNav(
    page: Page,
    open: (Page) -> Unit,
    pending: Boolean,
) {
    Row(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) {
        Page.entries.filter { it.tab.isNotEmpty() }.forEach { item ->
            val tint = if (item == page) Crimson else Ink3
            Column(
                Modifier.weight(1f).clickable(enabled = item != page) {
                    open(item)
                }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BadgedBox(badge = { if (item == Page.ALERT && pending) Badge { Text("1") } }) {
                    Icon(painterResource(item.icon), null, tint = tint)
                }
                Text(item.tab, fontSize = 10.sp, color = tint)
            }
        }
    }
}
