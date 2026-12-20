package com.lira.furchannel.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lira.furchannel.data.FurApi

/**
 * 扩展：网页版发帖。
 *
 * 兽频道网页版把「发 Today」做成 /today 页里的弹层，没有独立的发帖路由；
 * 开放平台（VDP）也只提供读接口。所以这里不做假的原生编辑器，
 * 而是一个正经的网页宿主：原生只负责标题栏、进度、返回栈、外链策略和文件选择，
 * 内容的撰写与提交全部发生在官方页面上 —— 最后一次提交永远由用户自己点。
 *
 * 登录态：网页用的是自己的 cookie（不是 App 的 bearer token），
 * 首次需要在这个窗口里登录一次，之后由 CookieManager 持久化到 App 私有目录。
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPostScreen(
    onBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
) {
    val ctx = LocalContext.current

    var progress by remember { mutableIntStateOf(0) }
    var url by remember { mutableStateOf(FurApi.SITE + "/today") }
    var canGoBack by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val onLogin = url.contains("/login")

    // 网页 <input type=file> 只能靠系统文件选择器填，JS 设不了值
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        fileCallback?.onReceiveValue(uris?.toTypedArray() ?: emptyArray())
        fileCallback = null
    }

    val web = remember {
        WebView(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            // 深色主题下别闪一下白底
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                // 必须是浏览器 UA，否则 fursuit.tv 会当成爬虫直接白屏
                userAgentString = FurApi.UA
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                loadWithOverviewMode = true
            }
            // 网页登录靠 cookie，不是 App 的 bearer token：这里必须放行并持久化
            val self = this
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(self, true)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            web.stopLoading()
            web.webChromeClient = null
            web.webViewClient = WebViewClient()
            web.destroy()
            runCatching { CookieManager.getInstance().flush() }
        }
    }

    // 网页里点深了两下，返回手势先回网页历史，别一把把整个发帖页关掉
    BackHandler(enabled = canGoBack) {
        if (web.canGoBack()) web.goBack()
    }

    LaunchedEffect(Unit) {
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val target = request.url
                return if (allowedHost(target.host)) {
                    false
                } else {
                    // 站外链接交给系统浏览器，别让发帖窗口变成万能浏览器
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, target))
                    }
                    true
                }
            }

            override fun onPageStarted(view: WebView, u: String?, favicon: android.graphics.Bitmap?) {
                failed = false
                u?.let { url = it }
            }

            override fun onPageFinished(view: WebView, u: String?) {
                u?.let { url = it }
                canGoBack = view.canGoBack()
                runCatching { CookieManager.getInstance().flush() }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame) failed = true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress = newProgress
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams,
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                picker.launch("image/*")
                return true
            }
        }
        web.loadUrl(url)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clipToBounds()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            if (canGoBack) Icons.Filled.ArrowBack else Icons.Filled.Close,
                            "返回",
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("发 Today", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "网页版 · 你在网页上点提交",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { web.reload() }) {
                        Icon(
                            Icons.Filled.Refresh, "重新加载",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onOpenWeb(url) }) {
                        Icon(
                            Icons.Filled.OpenInNew, "在浏览器打开",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                    )
                } else {
                    Spacer(Modifier.height(2.dp))
                }
            }
        }

        if (onLogin) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Info, null,
                        Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "网页登录只在这个窗口里做一次，之后会记住。密码和验证码只由你自己填。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { web },
                modifier = Modifier.fillMaxSize().clipToBounds(),
            )

            if (failed) {
                Surface(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Info, null,
                                Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("网页没加载出来", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "可能被网络或网页的浏览器检测拦住了。用系统浏览器发一次，功能不会残留。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                failed = false
                                web.reload()
                            }) { Text("重试") }
                            FilledTonalButton(onClick = { onOpenWeb(url) }) { Text("用浏览器打开") }
                        }
                    }
                }
            }
        }
    }
}

/** 只放行兽频道自己的域；VDS 账户与开放平台域也留着，免得登录回跳被踢出去 */
private fun allowedHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val h = host.lowercase()
    return h == "fursuit.tv" ||
        h.endsWith(".fursuit.tv") ||
        h == "vdsentnet.com" ||
        h.endsWith(".vdsentnet.com") ||
        h == "vds.pub" ||
        h.endsWith(".vds.pub")
}

/** 给设置页用：扩展是否可用（当前版本恒可用，留着以后按版本收回） */
internal fun webPostAvailable(): Boolean = true

/** 扩展入口：默认落点 */
internal val webPostUrl: String get() = FurApi.SITE + "/today"

/** 供外部打开用的最小工具，避免各页面重复写 Intent */
internal fun openInBrowser(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
