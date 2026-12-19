package com.lira.furchannel.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.FurApi
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 登录：官方组件表单。两条路径 —— 浏览器 OAuth（回跳由 AppRoot 处理），
 * 或从桌面 Chrome 的 localStorage 复制 fursuit_token 手动填入。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    api: FurApi,
    onDone: (Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var msgIsError by remember { mutableStateOf(false) }

    fun verify() {
        if (token.isBlank()) {
            msg = "先粘贴 token"
            msgIsError = true
            return
        }
        scope.launch {
            busy = true
            msg = null
            runCatching { api.me(token.trim()) }
                .onSuccess { p ->
                    api.token = token.trim()
                    msg = "登录成功：${p.displayName}"
                    msgIsError = false
                    onDone(true)
                }
                .onFailure {
                    msg = "校验失败：${it.message}"
                    msgIsError = true
                }
            busy = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("登录兽频道") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, "取消") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                "登录是可选的。不登录也能浏览今天、探索与聚会；登录后才能看自己的主页、时间线与收藏同步。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = {
                    val state = UUID.randomUUID().toString()
                    val url = FurApi.authorizeUrl(state)
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                    msg = "已打开浏览器。完成授权、回到兽名片后会自动登录。"
                    msgIsError = false
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.OpenInBrowser, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("用浏览器登录")
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(20.dp))

            Text("或者手动填入 Token", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "在电脑 Chrome 打开 fursuit.tv → F12 → Application → Local Storage → 复制 fursuit_token 的值",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("fursuit_token") },
                placeholder = { Text("eyJhbGciOi…") },
                leadingIcon = { Icon(Icons.Filled.VpnKey, null) },
                minLines = 2,
                maxLines = 4,
                visualTransformation = PasswordVisualTransformation(),
                shape = MaterialTheme.shapes.medium,
            )

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = { verify() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (busy) "校验中…" else "验证并登录")
            }

            msg?.let {
                Spacer(Modifier.height(14.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (msgIsError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(32.dp))
            Text(
                "本客户端只读，不会代你发帖、点赞或改资料。Token 只存在本机。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}
