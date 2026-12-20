package com.lira.furchannel.wear

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.wear.ui.WatchFrame
import com.lira.furchannel.wear.ui.WearDetail
import com.lira.furchannel.wear.ui.WearExplore
import com.lira.furchannel.wear.ui.WearMe
import com.lira.furchannel.wear.ui.WearNavBar
import com.lira.furchannel.wear.ui.WearTab
import com.lira.furchannel.wear.ui.WearTheme
import com.lira.furchannel.wear.ui.WearToday

class WearMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 是不是真的装在手表的表上
        val isWatch = packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)

        setContent {
            WearTheme {
                val ctx = LocalContext.current
                val api = remember { FurApi(ctx.applicationContext) }

                val shell: @Composable () -> Unit = {
                    var tab by remember { mutableStateOf(WearTab.Today) }
                    var open by remember { mutableStateOf<TodayPost?>(null) }

                    // 详情页盖在上面，返回键先退回列表
                    BackHandler(enabled = open != null) { open = null }

                    Box(Modifier.fillMaxSize()) {
                        when (tab) {
                            WearTab.Today -> WearToday(
                                api = api,
                                onOpen = { open = it },
                            )

                            WearTab.Explore -> WearExplore(
                                api = api,
                                onOpen = { open = it },
                            )

                            WearTab.Me -> WearMe()
                        }

                        // 详情是全屏一层，不再带导航条
                        open?.let { post ->
                            WearDetail(post = post, onBack = { open = null })
                        }

                        if (open == null) {
                            WearNavBar(
                                current = tab,
                                onSelect = { tab = it },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp),
                            )
                        }
                    }
                }

                // 手机上跑：按 204dp 的圆画，里面按手表规格排版，整体放大到看得清
                if (isWatch) shell() else WatchFrame(shell)
            }
        }
    }
}
