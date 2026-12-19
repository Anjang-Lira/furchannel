package com.lira.furchannel.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.lira.furchannel.data.FurApi
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
 * 页面内探针：把 localStorage / sessionStorage 里像 JWT 的值抛给原生，
 * 由原生再请求一次 /api/auth/me 校验，避免误判。
 */
private const val PROBE_JS = """
(function(){
  try{
    var out=[];
    var scan=function(store){
      if(!store) return;
      for(var i=0;i<store.length;i++){
        var k=store.key(i)||'';
        var v=store.getItem(k)||'';
        if(v.length>40 && v.split('.').length===3){ out.push(v); }
        else if(v.length>24 && /token|jwt|auth/i.test(k)){ out.push(v); }
      }
    };
    scan(window.localStorage); scan(window.sessionStorage);
    if(window.FurCardBridge && out.length){ window.FurCardBridge.candidate(out[0]); }
  }catch(e){}
})();
"""
