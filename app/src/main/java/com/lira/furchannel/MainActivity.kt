package com.lira.furchannel

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Vdp
import com.lira.furchannel.ui.AppRoot
import com.lira.furchannel.ui.FurCardTheme

class MainActivity : ComponentActivity() {

    /** 外部浏览器 OAuth 回跳带进来的 code，交给 Compose 侧处理 */
    private var pendingLink by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingLink = intent?.data

        setContent {
            val ctx = LocalContext.current.applicationContext
            val prefs = remember { ctx.getSharedPreferences("furcard", MODE_PRIVATE) }
            var dynamicColor by remember { mutableStateOf(prefs.getBoolean("dynamic_color", true)) }
            var restoreTabs by remember { mutableStateOf(prefs.getBoolean("restore_tabs", true)) }
            var autoGroup by remember { mutableStateOf(prefs.getBoolean("auto_tab_group", true)) }

            // 大 DPI 模式（Chrome 平板那套做法）：平板/桌面窗口把 dp 压到 0.82 倍，
            // fontScale 反向补偿，结果是同屏塞下更多内容、字号不变。
            val base = LocalDensity.current
            val screenW = LocalConfiguration.current.screenWidthDp
            val density = remember(base, screenW) {
                if (screenW >= 600) Density(base.density * 0.86f, base.fontScale / 0.86f) else base
            }

            CompositionLocalProvider(LocalDensity provides density) {
                FurCardTheme(dynamic = dynamicColor) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        val api = remember { FurApi(ctx) }
                        val favs = remember { FavoriteStore(ctx) }
                        val vdp = remember { Vdp(ctx) }
                        AppRoot(
                            api = api,
                            favs = favs,
                            vdp = vdp,
                            dynamicColor = dynamicColor,
                            onToggleDynamic = { on ->
                                dynamicColor = on
                                prefs.edit().putBoolean("dynamic_color", on).apply()
                            },
                            deepLink = pendingLink,
                            onDeepLinkHandled = { pendingLink = null },
                            restoreTabs = restoreTabs,
                            onToggleRestoreTabs = { on ->
                                restoreTabs = on
                                prefs.edit().putBoolean("restore_tabs", on).apply()
                            },
                            autoGroup = autoGroup,
                            onToggleAutoGroup = { on ->
                                autoGroup = on
                                prefs.edit().putBoolean("auto_tab_group", on).apply()
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingLink = intent.data
    }
}
