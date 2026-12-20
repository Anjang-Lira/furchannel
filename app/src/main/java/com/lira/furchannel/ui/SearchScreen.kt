package com.lira.furchannel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.SearchIndex
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.WebFeed
import com.lira.furchannel.data.toPost
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 扩展·全文搜索。
 *
 * 官方没有全局搜索，我们靠隐藏 WebView 渲染网页版 /today，把卡片落进本地 SQLite 后自己查。
 * 抓取是手动的：点一次往下滚几屏，避免给服务器添压力，也不至于被风控。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    index: SearchIndex,
    webFeed: WebFeed?,
    onBack: () -> Unit,
    onOpenPost: (TodayPost, Rect?) -> Unit,
    onOpenProfile: (com.lira.furchannel.data.Profile) -> Unit,
    onMessage: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var grabbing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var depth by remember { mutableIntStateOf(2) }

    fun reload() {
        total = index.count()
        hits = if (q.isBlank()) {
            index.search("", 60).map { it.toPost() }
        } else {
            index.search(q, 60).map { it.toPost() }
        }
    }

    LaunchedEffect(Unit) { reload() }
    // 输入停顿后再查，避免每敲一个字都扫一次库
    LaunchedEffect(q) {
        delay(220)
        reload()
    }

    fun grabMore() {
        val feed = webFeed ?: run {
            onMessage("网页源还没准备好，稍后再试")
            return
        }
        if (grabbing) return
        grabbing = true
        progress = "正在渲染网页版今天…"
        depth = (depth + 4).coerceAtMost(16)
        scope.launch {
            val cards = runCatching { feed.cards(limit = 80, scrolls = depth) }.getOrNull()
            if (cards == null) {
                progress = ""
                grabbing = false
                onMessage("没抓到网页内容，可能被风控了，过一会儿再试")
                return@launch
            }
            progress = "写入索引…"
            val added = index.upsert(cards)
            reload()
            progress = ""
            grabbing = false
            onMessage(if (added > 0) "新增 $added 条，共 $total 条" else "没有新内容，共 $total 条")
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("全文搜索") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { grabMore() }, enabled = !grabbing) {
                        Icon(Icons.Filled.Sync, "抓取更多")
                    }
                    IconButton(
                        onClick = {
                            index.clear()
                            reload()
                            onMessage("索引已清空")
                        },
                    ) {
                        Icon(Icons.Filled.DeleteSweep, "清空索引")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TextField(
                value = q,
                onValueChange = { q = it },
                placeholder = { Text("搜正文 / 作者 / 昵称") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (grabbing) progress else "索引 $total 条 · 命中 ${hits.size} 条",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (grabbing) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    OutlinedButton(onClick = { grabMore() }) { Text("抓取更多") }
                }
            }

            if (total == 0 && !grabbing) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "索引还是空的",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "点右上角「抓取更多」把网页版今天的卡片抓下来\n抓得越勤，能搜到的越多",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { grabMore() }) { Text("开始抓取") }
                    }
                }
            } else {
                ListViewport {
        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(hits, key = { it.id }) { post ->
                                PostCard(
                                    post = post,
                                    onClick = { rect -> onOpenPost(post, rect) },
                                    onAuthor = { onOpenProfile(post.user) },
                                )
                            }
                            if (hits.isEmpty()) {
                                item("empty") {
                                    Text(
                                        "没有命中。换个词，或者再抓一批。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 24.dp),
                                    )
                                }
                            }
                        }
                }
            }
            Spacer(Modifier.width(0.dp))
        }
    }
}
