package com.tide.watch
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tide.watch.navigation.TideNavigation
import com.tide.watch.ui.screens.DemoModel
import com.tide.watch.ui.screens.StartupScreen
import com.tide.watch.ui.theme.TideTheme
import dagger.hilt.android.AndroidEntryPoint

/** 所有手机页面共用的入口。 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        com.tide.watch.service.WatchService.homeVisible(this)
    }

    override fun onPause() {
        com.tide.watch.service.WatchService.homeHidden(this)
        super.onPause()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (hasWindowFocus()) com.tide.watch.service.WatchService.homeVisible(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model by viewModels<DemoModel>()
        setContent {
            TideTheme {
                var retry by remember { mutableIntStateOf(0) }
                LaunchedEffect(model, retry) { model.attach((application as TideApp).storage) }
                when {
                    model.storageError ->
                        StartupScreen(true) {
                            model.storageError = false
                            model.loaded = false
                            model.local = null
                            retry++
                        }
                    model.loaded -> TideNavigation(model)
                    else -> StartupScreen(false) {}
                }
            }
        }
    }
}
