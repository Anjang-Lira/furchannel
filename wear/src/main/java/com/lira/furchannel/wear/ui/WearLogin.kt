package com.lira.furchannel.wear.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.lira.furchannel.data.FurApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 登录：手表上开不了浏览器走 OAuth，所以先用令牌登录。
 *
 * 令牌在手机版登录后拿得到，粘进手表就能直接用 —— 击爪、通知、扩列、发帖、
 * 云端档案这些要登录态的功能全部解锁。令牌只存本机 SharedPreferences。
 *
 * 下一步再做 Wearable Data Layer 一键同步：手机上登录，手表自动拿到同一份令牌。
 */
@Composable
fun WearLogin(onBack: () -> Unit, onLoggedIn: () -> Unit = {}) {
    val ctx = LocalContext.current
    val api = remember { FurApi(ctx.applicationContext) }
    val scope = rememberCoroutineScope()
    val state = rememberScalingLazyListState(0, 0)

    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var who by remember { mutableStateOf<String?>(null) }

    // 手表上没有长按粘贴这回事，令牌只能靠一个按钮从系统剪贴板拽进来
    val paste: () -> Unit = {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val t = cm?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty()
        if (t.isNotBlank()) {
            input = t
            error = null
        } else {
            error = "剪贴板里没有文本"
        }
    }

    val submit: () -> Unit = {
        val t = input.trim()
        if (t.isBlank()) {
            error = "先把令牌粘进来"
        } else if (!busy) {
            busy = true
            error = null
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { api.me(tokenOverride = t) } }
                busy = false
                result.onSuccess { profile ->
                    api.token = t
                    who = profile.displayName.ifBlank { profile.username }
                    onLoggedIn()
                }.onFailure { e ->
                    error = e.message ?: "令牌没通过校验"
                }
            }
        }
    }

    WearScreen(state = state) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = padding,
            autoCentering = null,
            verticalArrangement = Arrangement.spacedBy(WearSpace.m, Alignment.Top),
        ) {
            item { PageTop("令牌登录", onBack) }

            item {
                Text(
                    "在手机版「我的 → 设置」复制访问令牌，粘到下面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(WearRadius.pill))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (input.isBlank()) {
                        Text(
                            "粘贴令牌",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = {
                            input = it.trim()
                            error = null
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                Card(onClick = paste, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "从剪贴板粘贴",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            item {
                Card(
                    onClick = submit,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Text(
                            if (busy) "正在校验…" else "验证并登录",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (who != null) {
                            Text(
                                "已登录：$who",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else if (error != null) {
                            Text(
                                error ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "令牌等同密码：只存在这块表上，卸载即清空，别截图外发。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}
