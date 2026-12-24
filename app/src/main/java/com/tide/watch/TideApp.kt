package com.tide.watch
import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/** 本机应用依赖容器。 */
@HiltAndroidApp
class TideApp : Application() {
    internal val storage by lazy { com.tide.watch.ui.screens.LocalState(this) }
}
