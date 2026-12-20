package com.lira.furchannel

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Vdp
import com.lira.furchannel.ui.AppRoot
import com.lira.furchannel.ui.FrameMeterOverlay
import com.lira.furchannel.ui.FurCardTheme
import com.lira.furchannel.ui.Motion
import com.lira.furchannel.ui.Palette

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
            var themeMode by remember {
                mutableStateOf(prefs.getString("theme_mode", "system") ?: "system")
            }
            // 扩展开关：默认关闭，只在你打开后才注册入口
            var webPost by remember { mutableStateOf(prefs.getBoolean("ext_web_post", false)) }
            // 全文搜索扩展：本地索引，默认关闭（会短暂渲染网页版）
            var searchExt by remember { mutableStateOf(prefs.getBoolean("ext_search", false)) }
            // 全局配色扩展：Android 12 以下没有动态取色，靠预设方案兜住
            var paletteExt by remember {
                mutableStateOf(prefs.getBoolean("ext_palette", android.os.Build.VERSION.SDK_INT < 31))
            }
            var palette by remember { mutableStateOf(Palette.of(prefs.getString("palette", null))) }
            // 云端档案扩展：足迹 / 名片夹 / 权益，服务端同步 + 本地缓存，默认关闭
            var cloudExt by remember { mutableStateOf(prefs.getBoolean("ext_cloud", false)) }
            // 社交扩展：通知中心 + 扩列，默认关闭
            var socialExt by remember { mutableStateOf(prefs.getBoolean("ext_social", false)) }
            // 附近扩展：实验功能，默认关闭，读过的免责声明版本存在 prefs
            // Today 互动扩展：击爪（评论官方没有接口，见设置页说明）
            var extPaw by remember { mutableStateOf(prefs.getBoolean("ext_paw", true)) }
            // 动效模块：整套手感的总开关，默认开。关掉只退动效、不改布局
            var motionOn by remember { mutableStateOf(prefs.getBoolean("ext_motion", true)) }
            // 帧耗时浮层：自己看卡不卡用，默认关
            var meterOn by remember { mutableStateOf(prefs.getBoolean("motion_meter", false)) }
            val dark = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }

            // 状态栏 / 导航栏图标的深浅要跟着「应用内的主题」走，而不是系统主题：
            // enableEdgeToEdge() 只在 onCreate 按系统 uiMode 定一次，
            // 所以强制深色（或强制浅色）时状态栏图标会留在错误的颜色上。
            val view = LocalView.current
            SideEffect {
                val activity = view.context.findActivity() ?: return@SideEffect
                WindowCompat.getInsetsController(activity.window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }

            // 动效单例与 prefs 对齐：页面里直接读 Motion.enabled，不必层层传参
            SideEffect {
                Motion.enabled = motionOn
                Motion.meter = meterOn
            }

            FurCardTheme(dark = dark, dynamic = dynamicColor, palette = palette) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Box(Modifier.fillMaxSize()) {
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
                        themeMode = themeMode,
                        onThemeMode = { mode ->
                            themeMode = mode
                            prefs.edit().putString("theme_mode", mode).apply()
                        },
                        webPostEnabled = webPost,
                        onToggleWebPost = { on ->
                            webPost = on
                            prefs.edit().putBoolean("ext_web_post", on).apply()
                        },
                        searchEnabled = searchExt,
                        onToggleSearch = { on ->
                            searchExt = on
                            prefs.edit().putBoolean("ext_search", on).apply()
                        },
                        cloudEnabled = cloudExt,
                        onToggleCloud = { on ->
                            cloudExt = on
                            prefs.edit().putBoolean("ext_cloud", on).apply()
                        },
                        socialEnabled = socialExt,
                        onToggleSocial = { on ->
                            socialExt = on
                            prefs.edit().putBoolean("ext_social", on).apply()
                        },
                        paletteEnabled = paletteExt,
                        palette = palette,
                        onPickPalette = { p ->
                            palette = p
                            prefs.edit().putString("palette", p.name).apply()
                        },
                        onTogglePalette = { on ->
                            paletteExt = on
                            prefs.edit().putBoolean("ext_palette", on).apply()
                        },
                        pawEnabled = extPaw,
                        onTogglePaw = { on ->
                            extPaw = on
                            prefs.edit().putBoolean("ext_paw", on).apply()
                        },
                        motionEnabled = motionOn,
                        onToggleMotion = { on ->
                            motionOn = on
                            prefs.edit().putBoolean("ext_motion", on).apply()
                        },
                        meterEnabled = meterOn,
                        onToggleMeter = { on ->
                            meterOn = on
                            prefs.edit().putBoolean("motion_meter", on).apply()
                        },
                        deepLink = pendingLink,
                        onDeepLinkHandled = { pendingLink = null },
                    )
                    if (meterOn) {
                        FrameMeterOverlay(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 44.dp, end = 10.dp),
                        )
                    }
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

/** 从 Compose 的 context 往回到 Activity（中间可能套了 ContextThemeWrapper） */
private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
