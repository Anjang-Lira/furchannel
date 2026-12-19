package com.lira.furchannel.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.lira.furchannel.data.FurApi
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * 可选登录。
 *
 * 判定"登没登上"的唯一标准：拿 token 请求 /api/auth/me 能返回账号。
 * 网页里出现任何疑似 token 的字符串都不算数（上一版就是在这里误报的）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    api: FurApi,
    onDone: (Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var webRef by remember { mutableStateOf<WebView?>(null) }
    var status by remember { mutableStateOf("在下方完成登录，成功后会自动识别") }
    var verified by remember { mutableStateOf(false) }
    var showDiag by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var lastCandidate by remember { mutableStateOf("") }
    var manualOpen by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }
    var manualError by remember { mutableStateOf<String?>(null) }

    val logs = remember { mutableStateListOf<String>() }
    val time = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    fun log(msg: String) {
        if (logs.size > 80) logs.removeAt(0)
        logs.add("${time.format(Date())}  $msg")
    }

    /** 只有 /api/auth/me 认可，才算登录成功 */
    fun accept(t: String) {
        if (verified || checking) return
        if (t.isBlank() || t == lastCandidate) return
        lastCandidate = t
        scope.launch {
            checking = true
            val p = runCatching { api.me(t) }.getOrNull()
            if (p != null && (p.username.isNotBlank() || p.id.isNotBlank())) {
                api.token = t
                verified = true
                status = "已登录：${p.displayName}（@${p.username}）"
                log("token 校验通过")
            } else {
                log("候选 token 校验未通过，继续等待")
            }
            checking = false
        }
    }

    /** 外部浏览器 OAuth：授权完官方会跳 fursuit.tv/auth/app/callback?code=…，由 Deep Link 接回 App */
    fun startBrowserLogin() {
        val state = UUID.randomUUID().toString().replace("-", "")
        ctx.getSharedPreferences("furcard", Context.MODE_PRIVATE)
            .edit().putString("oauth_state", state).apply()
        val url = FurApi.authorizeUrl(state)
        runCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            status = "已打开浏览器，授权完成后自动跳回兽名片"
            log("打开授权页（浏览器）")
        }.onFailure {
            status = "打不开浏览器：${it.message}"
        }
    }

    fun openLinkSettings() {
        runCatching {
            ctx.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${ctx.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        status = "在「默认打开 / 支持的链接」里允许一次"
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {

        TopAppBar(
            title = { Text("登录兽频道", fontSize = 16.sp) },
            navigationIcon = {
                IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, "关闭") }
            },
            actions = {
                TextButton(onClick = { onDone(verified) }) {
                    Text(if (verified) "完成" else "跳过")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
        )

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (checking) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(13.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                status,
                fontSize = 11.5.sp,
                color = if (verified) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { showDiag = !showDiag }) {
                Text(if (showDiag) "收起" else "诊断", fontSize = 11.5.sp)
            }
        }

        // 主推：外部浏览器登录，靠 Deep Link 把 code 带回来
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Column(Modifier.padding(13.dp)) {
                Text("推荐：用浏览器登录", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(
                    "网页登录要过腾讯验证码，WebView 容易被判成风险环境卡在转圈。" +
                        "交给 Chrome 最稳，授权完成会自动跳回 App。",
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = { startBrowserLogin() }) {
                        Text("用浏览器登录", fontSize = 12.5.sp)
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { openLinkSettings() }) {
                        Text("允许链接打开", fontSize = 11.5.sp)
                    }
                }
            }
        }

        if (showDiag) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 140.dp)
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                if (logs.isEmpty()) {
                    Text("暂无日志", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                logs.forEach {
                    Text(
                        it,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { c: Context ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    // 让 window.open 在当前窗口完成，避免弹窗把 opener 弄丢后卡成白页
                    settings.setSupportMultipleWindows(false)
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.userAgentString = FurApi.UA

                    CookieManager.getInstance().setAcceptCookie(true)
                    // account.vds.pub 是第三方域，不放开这里登录态写不进去
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    WebView.setWebContentsDebuggingEnabled(true)

                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(m: ConsoleMessage?): Boolean {
                            m?.let {
                                if (it.messageLevel() != ConsoleMessage.MessageLevel.LOG) {
                                    log("console[${it.messageLevel()}] ${it.message().take(120)}")
                                }
                            }
                            return true
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(v: WebView?, url: String?) {
                            log("加载完成 ${url?.take(90)}")
                            v?.evaluateJavascript(PROBE_JS, null)
                        }

                        override fun onReceivedError(
                            v: WebView?,
                            req: WebResourceRequest?,
                            err: WebResourceError?,
                        ) {
                            if (req?.isForMainFrame == true) {
                                val d = err?.description?.toString() ?: "未知"
                                log("主框架错误 $d")
                                status = "页面加载失败：$d"
                            }
                        }

                        override fun shouldInterceptRequest(
                            v: WebView?,
                            req: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val u = req?.url?.toString().orEmpty()
                            if (u.startsWith(FurApi.BASE)) {
                                val h = req?.requestHeaders?.entries
                                    ?.firstOrNull { it.key.equals("Authorization", true) }
                                    ?.value
                                if (h != null && h.startsWith("Bearer ")) {
                                    val t = h.removePrefix("Bearer ").trim()
                                    if (t.length > 24) v?.post { accept(t) }
                                }
                            }
                            return null
                        }
                    }

                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun candidate(value: String?) {
                                if (value.isNullOrBlank() || value.length < 24) return
                                post { accept(value) }
                            }
                        },
                        "FurCardBridge",
                    )

                    loadUrl("${FurApi.SITE}/login")
                    webRef = this
                }
            },
        )

        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = {
                runCatching {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("${FurApi.SITE}/login"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }) { Text("在浏览器打开", fontSize = 11.5.sp) }

            TextButton(onClick = { manualOpen = true; manualError = null }) {
                Text("粘贴 Token", fontSize = 11.5.sp)
            }

            Spacer(Modifier.weight(1f))

            TextButton(onClick = { webRef?.reload() }) {
                Text("重载", fontSize = 11.5.sp)
            }
        }
    }

    if (manualOpen) {
        AlertDialog(
            onDismissRequest = { manualOpen = false },
            title = { Text("手动填入 Token", fontSize = 16.sp) },
            text = {
                Column {
                    Text(
                        "在电脑浏览器登录 fursuit.tv，从 localStorage 里复制 access token 粘进来。" +
                            "适合 WebView 里登不上的情况。",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = manualText,
                        onValueChange = { manualText = it.trim(); manualError = null },
                        placeholder = { Text("eyJhbGciOi…", fontSize = 12.sp) },
                        singleLine = false,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                    )
                    manualError?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = manualText.length > 20 && !checking,
                    onClick = {
                        scope.launch {
                            checking = true
                            val p = runCatching { api.me(manualText.trim()) }.getOrNull()
                            checking = false
                            if (p != null && (p.username.isNotBlank() || p.id.isNotBlank())) {
                                api.token = manualText.trim()
                                verified = true
                                status = "已登录：${p.displayName}（@${p.username}）"
                                manualOpen = false
                            } else {
                                manualError = "这个 token 无效或已过期"
                            }
                        }
                    },
                ) { Text("验证") }
            },
            dismissButton = {
                TextButton(onClick = { manualOpen = false }) { Text("取消") }
            },
        )
    }
}

/**
 * 页面内探针：优先读官方写入 localStorage 的 fursuit_token（键名从前端 bundle 里确认过），
 * 读不到再扫一遍像 JWT 的值。拿到的候选一律由原生请求 /api/auth/me 校验，避免误判。
 */
private const val PROBE_JS = """
(function(){
  try{
    var v=null;
    try{ v=window.localStorage.getItem('fursuit_token'); }catch(e){}
    if(!v || v.length<16){
      var out=[];
      var scan=function(store){
        if(!store) return;
        for(var i=0;i<store.length;i++){
          var k=store.key(i)||'';
          var val=store.getItem(k)||'';
          if(val.length>40 && val.split('.').length===3){ out.push(val); }
          else if(val.length>24 && /token|jwt|auth/i.test(k)){ out.push(val); }
        }
      };
      scan(window.localStorage); scan(window.sessionStorage);
      if(out.length) v=out[0];
    }
    if(v && window.FurCardBridge){ window.FurCardBridge.candidate(v); }
  }catch(e){}
})();
"""
