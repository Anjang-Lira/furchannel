package com.lira.furchannel.wear

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.wear.ui.WatchFrame
import com.lira.furchannel.wear.ui.WearAbout
import com.lira.furchannel.wear.ui.WearDetail
import com.lira.furchannel.wear.ui.WearTheme
import com.lira.furchannel.wear.ui.WearToday

/** 手表端三页：今天、帖子、关于。没有底部导航，也没有抽屉 */
private sealed interface WearPage {
    data object Today : WearPage
    data class Detail(val post: TodayPost) : WearPage
    data object About : WearPage
}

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
                    var page by remember { mutableStateOf<WearPage>(WearPage.Today) }

                    BackHandler(enabled = page !is WearPage.Today) { page = WearPage.Today }

                    when (val current = page) {
                        WearPage.Today -> WearToday(
                            api = api,
                            onOpen = { page = WearPage.Detail(it) },
                            onAbout = { page = WearPage.About },
                        )

                        is WearPage.Detail -> WearDetail(
                            post = current.post,
                            onBack = { page = WearPage.Today },
                        )

                        WearPage.About -> WearAbout(onBack = { page = WearPage.Today })
                    }
                }

                // 手机上跑：画一个 204dp 的圆，按 1.7 倍放大，里面按手表规格排版
                if (isWatch) shell() else WatchFrame(shell)
            }
        }
    }
}
