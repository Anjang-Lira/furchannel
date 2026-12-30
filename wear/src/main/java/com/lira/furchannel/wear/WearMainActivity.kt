package com.lira.furchannel.wear

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.lira.furchannel.data.CloudStore
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp
import com.lira.furchannel.wear.ui.WatchFrame
import com.lira.furchannel.wear.ui.WearApp
import com.lira.furchannel.wear.ui.WearBadge
import com.lira.furchannel.wear.ui.WearCloud
import com.lira.furchannel.wear.ui.WearCompose
import com.lira.furchannel.wear.ui.WearExplore
import com.lira.furchannel.wear.ui.WearFavs
import com.lira.furchannel.wear.ui.WearGather
import com.lira.furchannel.wear.ui.WearHeat
import com.lira.furchannel.wear.ui.WearHomePager
import com.lira.furchannel.wear.ui.WearLogin
import com.lira.furchannel.wear.ui.WearMine
import com.lira.furchannel.wear.ui.WearPost
import com.lira.furchannel.wear.ui.WearRandom
import com.lira.furchannel.wear.ui.WearSearch
import com.lira.furchannel.wear.ui.WearSettings
import com.lira.furchannel.wear.ui.WearSocial
import androidx.wear.compose.foundation.hierarchicalFocusGroup
import com.lira.furchannel.wear.ui.WearTab
import com.lira.furchannel.wear.ui.WearTheme
import com.lira.furchannel.wear.ui.WearToday
import com.lira.furchannel.wear.ui.WearUser

/**
 * 覆盖层：跟手机版一一对应。
 * 手机版有 13 种覆盖层（帖子 / 主页 / 收藏 / 随机 / 热力图 / 设置 / 搜索 / 云端 / 名片 / 社交 / 发帖 / 编辑 / 网页帖），
 * 手表上「编辑 / 网页帖」在登录与 WebView 两条路打通之前没有意义，其余十一种全部保留。
 */
private sealed interface Over {
    data class Post(val post: TodayPost) : Over
    data class User(val key: String, val seed: Profile) : Over
    data object Favs : Over
    data object Random : Over
    data object Heat : Over
    data object Settings : Over
    data object Search : Over
    data object Cloud : Over
    data object Badge : Over
    data object Social : Over
    data object Login : Over
    data object Compose : Over
}

class WearMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isWatch = packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)

        setContent {
            WearTheme {
                val ctx = LocalContext.current
                val api = remember { FurApi(ctx.applicationContext) }
                val vdp = remember { Vdp(ctx.applicationContext) }
                val favs = remember { FavoriteStore(ctx.applicationContext) }
                val cloudStore = remember { CloudStore(ctx.applicationContext) }

                val shell: @Composable () -> Unit = {
                    // 整个 App 只有一个 AppScaffold：TimeText 钉在顶部，翻页与返回时都不动
                    WearApp {
                        var tab by remember { mutableIntStateOf(0) }
                        val stack = remember { mutableStateListOf<Over>() }
                        var me by remember { mutableStateOf<Profile?>(null) }
                        var loggedIn by remember { mutableStateOf(api.loggedIn) }
                        var favVersion by remember { mutableIntStateOf(0) }

                        // 已经登录过（令牌在本地）就把自己的档案读回来
                        LaunchedEffect(loggedIn) {
                            if (loggedIn && me == null) {
                                me = runCatching { api.me() }.getOrNull()
                            }
                        }

                        val push: (Over) -> Unit = { stack.add(it) }
                        val pop: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
                        BackHandler(enabled = stack.isNotEmpty()) { pop() }

                        val openUser: (Profile) -> Unit = { p ->
                            push(Over.User(p.username.ifBlank { p.id }, p))
                        }

                        val top = stack.lastOrNull()
                        // 首页 pager 的状态提到这一层：二级页打开时首页不再被卸载，
                        // 返回后还停在原来那一页、列表也还停在原来那一行。
                        val homePager = androidx.wear.compose.foundation.pager.rememberPagerState(
                            pageCount = { WearTab.entries.size },
                        )

                        androidx.compose.foundation.layout.Box(
                            androidx.compose.ui.Modifier.fillMaxSize(),
                        ) {
                            // 一级页与二级页是焦点树里的两个兄弟分组。
                            // hierarchicalFocusGroup 是官方用来「在几个子页面间转移
                            // 焦点」的机制：谁 active = true，焦点就落在谁内部的
                            // requestFocusOnHierarchyActive 上（列表的 rotary 就挂在那）。
                            // 之前二级页是直接叠一个 Box，没有分组 —— 打开详情页时焦点
                            // 跑到详情页，返回时那个分组整棵被移除，官方协调器只会
                            // onFocusChanged(false)，不会把焦点还给还在的页面，
                            // 于是「拨表冠没反应」，只能重启 App。
                            // 现在两个分组一直都在，只切 active，焦点就能自己走回来。
                            androidx.compose.foundation.layout.Box(
                                androidx.compose.ui.Modifier
                                    .fillMaxSize()
                                    .hierarchicalFocusGroup(active = top == null),
                            ) {
                            // 一级页：翻页入口只走 WearHomePager 自己的手势
                            WearHomePager(
                                pagerState = homePager,
                                active = top == null,
                                onSettle = { tab = it },
                            ) { index ->
                                when (WearTab.entries.getOrNull(index) ?: WearTab.Today) {
                                    WearTab.Today -> WearToday(
                                        api = api,
                                        onOpen = { push(Over.Post(it)) },
                                        onRandom = { push(Over.Random) },
                                        onCompose = { push(Over.Compose) },
                                        me = me,
                                        onOpenBadge = {
                                            if (me == null) push(Over.Login)
                                            else push(Over.Badge)
                                        },
                                    )

                                    WearTab.Gather -> WearGather(vdp)

                                    WearTab.Explore -> WearExplore(
                                        vdp = vdp,
                                        onOpenUser = openUser,
                                        onOpenSearch = { push(Over.Search) },
                                    )

                                    WearTab.Me -> WearMine(
                                        api = api,
                                        me = me,
                                        loggedIn = loggedIn,
                                        favCount = favs.count(),
                                        onLogin = { push(Over.Login) },
                                        onLogout = {
                                            api.token = null
                                            loggedIn = false
                                            me = null
                                        },
                                        onOpenBadge = {
                                            val self = me
                                            if (self == null) push(Over.Login) else push(Over.Badge)
                                        },
                                        onOpenFavs = { push(Over.Favs) },
                                        onOpenRandom = { push(Over.Random) },
                                        onOpenHeat = { push(Over.Heat) },
                                        onOpenSearch = { push(Over.Search) },
                                        onOpenCloud = { push(Over.Cloud) },
                                        onOpenSocial = { push(Over.Social) },
                                        onOpenSettings = { push(Over.Settings) },
                                    )
                                }
                            }
                            }

                            androidx.compose.foundation.layout.Box(
                                androidx.compose.ui.Modifier
                                    .fillMaxSize()
                                    .hierarchicalFocusGroup(active = top != null),
                            ) {
                            if (top != null) androidx.compose.foundation.layout.Box(
                                androidx.compose.ui.Modifier
                                    .fillMaxSize()
                                    // 底色必须跟 AppScaffold 一致：AppScaffold 默认用的是
                                    // colorScheme.background（一级页看到的纯黑就是它）。
                                    // 这里原来写的是 surfaceContainer —— MD3 里它是
                                    // 「比 surface 抬高一层的灰」，叠在纯黑上面就成了
                                    // 一块发灰的圆，右侧 ScrollIndicator 的轨道/滑块本来是
                                    // 按 background 的对比度配的，落到灰底上就糊在一起。
                                    .background(androidx.wear.compose.material3.MaterialTheme.colorScheme.background),
                            ) {
                                when (top) {
                            is Over.Post -> WearPost(
                                api = api,
                                seed = top.post,
                                loggedIn = loggedIn,
                                onBack = pop,
                                onOpenProfile = openUser,
                                onOpenPost = { push(Over.Post(it)) },
                            )

                            is Over.User -> WearUser(
                                api = api,
                                favs = favs,
                                key = top.key,
                                seed = top.seed,
                                loggedIn = loggedIn,
                                onBack = pop,
                                onFavorite = { favVersion++ },
                                onOpenPost = { push(Over.Post(it)) },
                                onOpenProfile = openUser,
                            )

                            is Over.Favs -> WearFavs(
                                favs = favs,
                                version = favVersion,
                                onBack = pop,
                                onOpen = openUser,
                            )

                            is Over.Random -> WearRandom(
                                api = api,
                                onBack = pop,
                                onOpenPost = { push(Over.Post(it)) },
                            )

                            is Over.Heat -> WearHeat(
                                api = api,
                                username = me?.username?.takeIf { it.isNotBlank() },
                                onBack = pop,
                            )

                            is Over.Settings -> WearSettings(
                                api = api,
                                favCount = favs.count(),
                                onBack = pop,
                                onOpenBadge = {
                                    val self = me
                                    if (self == null) push(Over.Login) else push(Over.Badge)
                                },
                                onOpenFavs = { push(Over.Favs) },
                            )

                            is Over.Search -> WearSearch(
                                api = api,
                                vdp = vdp,
                                onBack = pop,
                                onOpenUser = openUser,
                            )

                            is Over.Cloud -> WearCloud(
                                api = api,
                                store = cloudStore,
                                loggedIn = loggedIn,
                                onBack = pop,
                                onOpenUser = openUser,
                            )

                            is Over.Badge -> {
                                val self = me
                                if (self == null) {
                                    WearLogin(onBack = pop, onLoggedIn = { loggedIn = true })
                                } else {
                                    WearBadge(self, onBack = pop)
                                }
                            }

                            is Over.Social -> WearSocial(
                                api = api,
                                loggedIn = loggedIn,
                                onBack = pop,
                                onOpenPost = { uuid ->
                                    push(
                                        Over.Post(
                                            TodayPost(
                                                id = uuid,
                                                text = "",
                                                images = emptyList(),
                                                user = Profile(),
                                                likes = 0,
                                                comments = 0,
                                                views = 0,
                                                date = null,
                                            ),
                                        ),
                                    )
                                },
                            )

                            is Over.Login -> WearLogin(
                                        onBack = pop,
                                        onLoggedIn = {
                                            loggedIn = true
                                            pop()
                                        },
                                    )

                                    else -> WearCompose(onBack = pop)
                                }
                            }
                            }
                        }
                    }
                }

                if (isWatch) shell() else WatchFrame(shell)
            }
        }
    }
}
