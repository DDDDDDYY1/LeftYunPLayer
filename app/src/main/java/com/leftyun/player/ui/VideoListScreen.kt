package com.leftyun.player.ui

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.leftyun.player.data.SettingsRepository
import com.leftyun.player.data.VideoItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

private fun formatPlay(n: Int): String = when {
    n >= 10000 -> "%.1f万".format(Locale.CHINA, n / 10000f)
    else -> n.toString()
}

private fun formatDate(ts: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
    return fmt.format(Date(ts * 1000))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoListScreen(
    onOpenVideo: (String) -> Unit,
    repo: SettingsRepository
) {
    val vm: VideoListViewModel = viewModel()
    val state by vm.uiState.collectAsState()
    val progress by vm.progress.collectAsState()
    val gridState = rememberLazyGridState()
    var keyword by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }

    // 返回列表（从播放页 pop 回来）时刷新观看进度，让进度条更新
    LaunchedEffect(Unit) { vm.refreshProgress() }

    // 触底加载更多
    val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
    LaunchedEffect(lastVisible, state.items.size) {
        if (lastVisible >= state.items.size - 3) vm.loadMore()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("左程云专属") },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            // 搜索框（只在当前 UP 主范围内搜）
            OutlinedTextField(
                value = keyword,
                onValueChange = { keyword = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                placeholder = { Text("在「${state.uid}」的视频里搜索…") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.setKeyword(keyword.trim()) })
            )
            if (keyword.isNotBlank()) {
                TextButton(onClick = {
                    keyword = ""
                    vm.setKeyword("")
                }) { Text("清除搜索") }
            }

            if (state.error != null && state.items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.error ?: "出错", color = MaterialTheme.colorScheme.error)
                        Button(onClick = { vm.loadMore() }) { Text("重试") }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(state.items) { _, item ->
                        VideoCard(item, progress[item.bvid]) { onOpenVideo(item.bvid) }
                    }
                    if (state.loading) {
                        item { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator() } }
                    }
                }
            }
        }

        if (showSettings) {
            SettingsDialog(
                repo = repo,
                currentUid = state.uid,
                onUidChanged = { vm.reloadForUid(it) },
                onDismiss = { showSettings = false }
            )
        }
    }
}

@Composable
private fun VideoCard(item: VideoItem, progress: Float?, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp)
    ) {
        Box {
            AsyncImage(
                model = item.pic.replace("http://", "https://"),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            )
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
            ) {
                Text(
                    item.length,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Column(Modifier.padding(8.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 40.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${formatPlay(item.play)}播放 · ${formatDate(item.created)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            // 观看进度条（>0 才显示）
            if (progress != null && progress > 0f) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsDialog(
    repo: SettingsRepository,
    currentUid: String,
    onUidChanged: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var uid by remember { mutableStateOf(currentUid) }
    var sessdata by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf(80) }
    val scope = rememberCoroutineScope()

    // 初始化已保存的 sessdata / quality
    LaunchedEffect(Unit) {
        sessdata = repo.sessdataFlow.first()
        quality = repo.qualityFlow.first()
    }

    val qualityOptions = listOf(16 to "360P", 32 to "480P", 64 to "720P", 80 to "1080P", 112 to "1080P+")

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val newUid = uid.trim().ifBlank { SettingsRepository.DEFAULT_UID }
                    repo.saveSessdata(sessdata.trim())
                    repo.saveQuality(quality)
                    if (newUid != currentUid) onUidChanged(newUid) else repo.saveUid(newUid)
                    onDismiss()
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        title = { Text("设置") },
        text = {
            Column {
                Text("UP 主 UID（默认左程云 8888480）", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = uid,
                    onValueChange = { uid = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
                Text("B 站 SESSDATA（可选，填了能看更高清）", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = sessdata,
                    onValueChange = { sessdata = it },
                    singleLine = true,
                    placeholder = { Text("从浏览器 Cookie 里复制") },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
                Text("清晰度偏好", style = MaterialTheme.typography.labelMedium)
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it }
                ) {
                    OutlinedTextField(
                        value = qualityOptions.firstOrNull { it.first == quality }?.second
                            ?: qualityOptions.first().second,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        qualityOptions.forEach { (q, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = { quality = q; expanded = false }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "提示：马士兵官方账号(左程云) UID 是 1899706498，想看那个号把上面改掉即可。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    )
}
