package com.tide.watch
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import com.tide.watch.navigation.TideNavigation
import com.tide.watch.ui.screens.DemoModel
import com.tide.watch.ui.theme.TideTheme
import dagger.hilt.android.AndroidEntryPoint

/** 所有手机页面共用的入口。 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        com.tide.watch.service.WatchService.homeVisible()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (hasWindowFocus()) com.tide.watch.service.WatchService.homeVisible()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model by viewModels<DemoModel>()
        setContent {
            TideTheme {
                LaunchedEffect(model) { model.attach((application as TideApp).storage) }
                when {
                    model.storageError -> Text("本机存储读写失败，请检查剩余空间并重新打开。")
                    model.loaded -> TideNavigation(model)
                    else -> Text("正在加载本机数据…")
                }
            }
        }
    }
}
