package com.leftyun.player.ui

import android.app.Application
import android.view.ViewGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector
import com.google.android.exoplayer2.ui.PlayerView
import com.google.android.exoplayer2.ui.SubtitleView
import com.google.android.exoplayer2.text.Cue
import android.widget.Toast
import android.view.View
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Context

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    bvid: String,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as Application
    // 在 NavHost 内，viewModel() 会自动作用在当前目的地的返回栈上，
    // 返回（pop）时该 ViewModel 被清除 -> onCleared -> ExoPlayer.release()
    val vm: PlayerViewModel = viewModel(factory = PlayerViewModelFactory(app, bvid))
    val uiState by vm.uiState.collectAsState()
    val cues by vm.cues.collectAsState()

    var speed by remember { mutableStateOf(1f) }
    var showSpeed by remember { mutableStateOf(false) }
    var subOn by remember { mutableStateOf(true) }
    var showDebug by remember { mutableStateOf(false) }
    val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

    // 诊断：打开后把字幕/续播情况弹出来，方便定位问题
    LaunchedEffect(uiState.loading) {
        if (!uiState.loading && uiState.error == null) {
            val msg = buildString {
                append(uiState.subtitleNote)
                if (uiState.resumeFromSec > 0) append("｜续播点 ${uiState.resumeFromSec}s")
            }
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        uiState.title.ifBlank { "播放中" },
                        maxLines = 1,
                        style = MaterialTheme.typography.titleSmall
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showSpeed = true }) {
                        Text("${speed}x", style = MaterialTheme.typography.labelMedium)
                    }
                    if (uiState.hasSubtitle) {
                        FilterChip(
                            selected = subOn,
                            onClick = {
                                subOn = !subOn
                                val ts = vm.exoPlayer.trackSelector as? DefaultTrackSelector
                                ts?.setParameters(
                                    ts.buildUponParameters()
                                        .setPreferredTextLanguage(if (subOn) "zh" else null)
                                        .setSelectUndeterminedTextLanguage(subOn)
                                )
                            },
                            label = { Text(if (uiState.isAiSubtitle) "AI字幕" else "字幕") },
                            modifier = Modifier.height(28.dp)
                        )
                    }
                    TextButton(onClick = { showDebug = true }) {
                        Text("调试", style = MaterialTheme.typography.labelMedium)
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            // 播放器画面
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp)),
                factory = { c ->
                    PlayerView(c).apply {
                        player = vm.exoPlayer
                        useController = true
                        setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                        // 禁用内置字幕渲染，改由 Compose 层绘制，避免旋转/重建后字幕丢失
                        findSubtitleView()?.visibility = View.GONE
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { playerView ->
                    playerView.findSubtitleView()?.visibility = View.GONE
                }
            )

            // 自绘字幕：Compose 层渲染 ExoPlayer 当前 cue，旋转不会丢
            if (subOn && cues.isNotEmpty()) {
                val text = cues.joinToString("\n") { it.text?.toString() ?: "" }
                Text(
                    text = text,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 40.dp, start = 16.dp, end = 16.dp)
                        .background(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Color.White,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        shadow = Shadow(Color.Black, Offset(1f, 1f), 4f)
                    )
                )
            }

            if (uiState.loading) {
                CircularProgressIndicator()
            }
            if (uiState.error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(uiState.error ?: "播放失败", color = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onBack) { Text("返回列表") }
                    }
                }
            }
        }
    }

    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            confirmButton = {},
            title = { Text("播放速度") },
            text = {
                Column {
                    speeds.forEach { s ->
                        TextButton(
                            onClick = {
                                speed = s
                                vm.exoPlayer.setPlaybackSpeed(s)
                                showSpeed = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (s == 1f) "1.0x（默认）" else "${s}x",
                                color = if (s == speed) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        )
    }

    if (showDebug) {
        AlertDialog(
            onDismissRequest = { showDebug = false },
            confirmButton = {
                TextButton(onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("player_v2_json", uiState.debugJson))
                    Toast.makeText(ctx, "已复制原始 JSON 到剪贴板", Toast.LENGTH_SHORT).show()
                }) { Text("复制") }
            },
            dismissButton = { TextButton(onClick = { showDebug = false }) { Text("关闭") } },
            title = { Text("x/player/v2 原始 JSON") },
            text = {
                val vs = rememberScrollState()
                val hs = rememberScrollState()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    Text(
                        text = uiState.debugJson.ifBlank { "（无数据）" },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .verticalScroll(vs)
                            .horizontalScroll(hs)
                    )
                }
            }
        )
    }
}

/** 递归查找 PlayerView 内置的 SubtitleView，用来禁掉它，改由 Compose 自绘字幕。 */
private fun View.findSubtitleView(): SubtitleView? {
    if (this is SubtitleView) return this
    if (this is ViewGroup) {
        for (i in 0 until childCount) {
            getChildAt(i).findSubtitleView()?.let { return it }
        }
    }
    return null
}
