package com.lira.furchannel.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.wear.ui.WearAbout
import com.lira.furchannel.wear.ui.WearDetail
import com.lira.furchannel.wear.ui.WearTheme
import com.lira.furchannel.wear.ui.WearToday

/** 手表端只有三页：今天、帖子、关于。没有底部导航，也没有抽屉 */
private sealed interface WearPage {
    data object Today : WearPage
    data class Detail(val post: TodayPost) : WearPage
    data object About : WearPage
}

class WearMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            WearTheme {
                // LocalContext.current 是 composable 属性，必须先取出来再进 remember，
                // 直接写在 remember 的 lambda 里会报「composable 调用不在 composable 上下文」
                val ctx = LocalContext.current
                val api = remember { FurApi(ctx.applicationContext) }
                var page by remember { mutableStateOf<WearPage>(WearPage.Today) }

                // 系统返回手势：只要不在首页，就退回今天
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
        }
    }
}
