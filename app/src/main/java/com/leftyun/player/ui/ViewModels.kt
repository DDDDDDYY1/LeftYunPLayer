package com.leftyun.player.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.text.Cue
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory
import com.google.android.exoplayer2.source.MergingMediaSource
import com.google.android.exoplayer2.source.ProgressiveMediaSource
import com.google.android.exoplayer2.source.SingleSampleMediaSource
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector
import com.google.android.exoplayer2.upstream.DefaultDataSource
import com.google.android.exoplayer2.util.MimeTypes
import com.leftyun.player.data.BiliSubtitle
import com.leftyun.player.data.PlayerV2Data
import com.leftyun.player.data.RetrofitClient
import com.leftyun.player.data.SettingsRepository
import com.leftyun.player.data.SubtitleParser
import com.leftyun.player.data.VideoItem
import com.leftyun.player.data.WbiSigner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/* ===================== 视频列表 ===================== */

data class VideoListUiState(
    val items: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val finished: Boolean = false,
    val error: String? = null,
    val uid: String = SettingsRepository.DEFAULT_UID,
    val keyword: String = ""
)

class VideoListViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = SettingsRepository(app)
    private val _uiState = MutableStateFlow(VideoListUiState())
    val uiState: StateFlow<VideoListUiState> = _uiState

    /** 各视频的观看进度（0~1），用于列表卡片底部进度条。 */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress

    fun refreshProgress() {
        viewModelScope.launch {
            val items = _uiState.value.items
            if (items.isEmpty()) return@launch
            val all = repo.getAllProgress()
            val map = mutableMapOf<String, Float>()
            for (item in items) {
                val ms = all[item.bvid] ?: continue
                if (item.duration > 0) {
                    val frac = (ms / 1000f) / item.duration.toFloat()
                    map[item.bvid] = frac.coerceIn(0f, 1f)
                }
            }
            _progress.value = map
        }
    }

    private var page = 1
    private var currentUid = SettingsRepository.DEFAULT_UID
    private var currentKeyword = ""

    init {
        viewModelScope.launch {
            currentUid = repo.getUid()
            _uiState.value = _uiState.value.copy(uid = currentUid)
            loadMore()
        }
    }

    fun setKeyword(kw: String) {
        currentKeyword = kw
        page = 1
        _uiState.value = _uiState.value.copy(
            items = emptyList(), keyword = kw, finished = false, error = null
        )
        loadMore()
    }

    fun reloadForUid(newUid: String) {
        viewModelScope.launch {
            repo.saveUid(newUid)
            currentUid = newUid
            page = 1
            _uiState.value = _uiState.value.copy(
                uid = newUid, items = emptyList(), finished = false, error = null
            )
            loadMore()
        }
    }

    fun loadMore() {
        if (_uiState.value.loading || _uiState.value.finished) return
        _uiState.value = _uiState.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val params = mutableMapOf(
                    "mid" to currentUid,
                    "ps" to "30",
                    "pn" to page.toString(),
                    "order" to "pubdate"
                )
                if (currentKeyword.isNotBlank()) params["keyword"] = currentKeyword
                val resp = RetrofitClient.api.getArcSearch(WbiSigner.sign(params))
                if (resp.code != 0 || resp.data == null) {
                    _uiState.value = _uiState.value.copy(
                        loading = false, error = resp.message ?: "拉取失败(code=${resp.code})"
                    )
                    return@launch
                }
                val new = resp.data.list?.vlist ?: emptyList()
                val total = _uiState.value.items + new
                val count = resp.data.page?.count ?: 0
                val finished = new.isEmpty() || count <= total.size
                page++
                _uiState.value = _uiState.value.copy(
                    items = total, loading = false, finished = finished
                )
                refreshProgress()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    loading = false, error = e.message ?: "网络错误"
                )
            }
        }
    }
}

/* ===================== 播放器 ===================== */

data class PlayerUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val title: String = "",
    val hasSubtitle: Boolean = false,
    val isAiSubtitle: Boolean = false,
    val subtitleNote: String = "",   // 诊断：字幕到底发生了什么
    val resumeFromSec: Int = 0,      // 诊断：本次打开读到的续播点（秒）
    val debugJson: String = ""       // 调试：x/player/v2 原始 JSON
)

class PlayerViewModel(app: Application, private val bvid: String) : AndroidViewModel(app) {

    private val repo = SettingsRepository(app)

    // 用 DefaultTrackSelector 在构造时就强制优先选中中文字幕轨道，
    // 比 prepare() 之后再 setPreferredTextLanguage 更可靠（避免时序问题导致字幕轨不被选中）。
    private val trackSelector = DefaultTrackSelector(app).apply {
        setParameters(buildUponParameters().setPreferredTextLanguage("zh"))
    }
    val exoPlayer = ExoPlayer.Builder(app).setTrackSelector(trackSelector).build().apply { playWhenReady = true }

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState

    // 自己渲染字幕：收集 ExoPlayer 的当前 cue，交给 Compose 层绘制，避免 PlayerView 旋转后字幕丢失。
    private val _cues = MutableStateFlow<List<Cue>>(emptyList())
    val cues: StateFlow<List<Cue>> = _cues

    init { load() }

    private fun load() {
        viewModelScope.launch {
            try {
                val viewResp = RetrofitClient.api.getView(WbiSigner.sign(mapOf("bvid" to bvid)))
                val data = viewResp.data
                val cid = data?.cid ?: data?.pages?.firstOrNull()?.cid
                    ?: throw Exception("获取视频信息失败")
                val reqCid = cid   // 请求字幕 / 播放地址时用的 cid
                _uiState.value = _uiState.value.copy(title = data?.title ?: "")

                val quality = repo.getQuality()
                val playResp = RetrofitClient.api.getPlayUrl(
                    WbiSigner.sign(
                        mapOf(
                            "bvid" to bvid,
                            "cid" to cid.toString(),
                            "qn" to quality.toString(),
                            "fnval" to "16",
                            "fourk" to "1"
                        )
                    )
                )
                val playCid = playResp.data?.cid   // 播放地址回包里视频流实际用的 cid

                val dsf = RetrofitClient.mediaDataSourceFactory()
                val sources = mutableListOf<com.google.android.exoplayer2.source.MediaSource>()

                val dash = playResp.data?.dash
                if (dash != null && dash.video.isNotEmpty()) {
                    val videoUrl = dash.video.maxByOrNull { it.bandwidth }?.baseUrl
                        ?: throw Exception("无可用视频流")
                    val audioUrl = dash.audio.maxByOrNull { it.bandwidth }?.baseUrl
                    sources.add(
                        ProgressiveMediaSource.Factory(dsf)
                            .createMediaSource(MediaItem.fromUri(videoUrl))
                    )
                    audioUrl?.let {
                        sources.add(
                            ProgressiveMediaSource.Factory(dsf)
                                .createMediaSource(MediaItem.fromUri(it))
                        )
                    }
                } else {
                    val url = playResp.data?.durl?.firstOrNull()?.url
                        ?: throw Exception("无可用播放地址")
                    sources.add(
                        ProgressiveMediaSource.Factory(dsf)
                            .createMediaSource(MediaItem.fromUri(url))
                    )
                }

                // 字幕（优先 AI 字幕）
                var hasSub = false
                var isAi = false
                var subNote = "该视频无字幕"
                var debugRaw = ""   // 调试：x/player/v2 原始 JSON（在 try 内赋值，外面也要用）
                try {
                    // 用移动端同款参数请求 wbi/v2：qn/fnval/fourk/session 模拟官方客户端，
                    // 否则网页版 v2 会返回串台的错误 ai-zh 文件 URL。
                    val session = System.currentTimeMillis().toString()
                    val v2 = RetrofitClient.api.getPlayerV2(
                        WbiSigner.sign(
                            mapOf(
                                "bvid" to bvid,
                                "cid" to cid.toString(),
                                "qn" to "80",
                                "fnval" to "16",
                                "fourk" to "1",
                                "session" to session,
                                "voice_balance" to "0",
                                "web_location" to "//www.bilibili.com/video/$bvid"
                            )
                        )
                    )
                    // 调试：抓一份 x/player/wbi/v2 原始 JSON，供定位字幕字段结构
                    debugRaw = runCatching {
                        RetrofitClient.api.getPlayerV2Raw(
                            WbiSigner.sign(
                                mapOf(
                                    "bvid" to bvid,
                                    "cid" to cid.toString(),
                                    "qn" to "80",
                                    "fnval" to "16",
                                    "fourk" to "1",
                                    "session" to session,
                                    "voice_balance" to "0",
                                    "web_location" to "//www.bilibili.com/video/$bvid"
                                )
                            )
                        ).string()
                    }.getOrElse { "RAW_FAIL: ${it.message}" }
                    val v2Cid = v2.data?.cid   // 字幕回包里字幕实际归属的 cid
                    val picked = SubtitleParser.pickSubtitleItem(v2.data)  // 我们到底挑了哪条
                    val mismatch = (playCid != null && playCid != reqCid) || (v2Cid != null && v2Cid != reqCid)
                    val cidTag = "${if (mismatch) "⚠️cid不一致! " else ""}[req=$reqCid play=$playCid v2=$v2Cid]"
                    val url = SubtitleParser.pickSubtitleUrl(v2.data)
                    if (url != null) {
                        isAi = url == SubtitleParser.aiSubtitleUrl(v2.data)
                        val sub: BiliSubtitle = RetrofitClient.api.getSubtitle(url)
                        val vtt = SubtitleParser.toWebVtt(sub)
                        if (vtt.trim().length > "WEBVTT".length) {
                            val file = SubtitleParser.writeVtt(getApplication<Application>().cacheDir, cid, vtt)
                            val subUri = android.net.Uri.fromFile(file)
                            val subtitle = MediaItem.Subtitle(
                                subUri,
                                MimeTypes.TEXT_VTT,
                                "zh",
                                C.SELECTION_FLAG_DEFAULT
                            )
                            val subDsf = DefaultDataSource.Factory(getApplication(), dsf)
                            sources.add(
                                SingleSampleMediaSource.Factory(subDsf).createMediaSource(subtitle, C.TIME_UNSET)
                            )
                            hasSub = true
                            val pickTag = if (picked != null) " pick=${picked.lan}/t${picked.type}" else ""
                            subNote = (if (isAi) "AI字幕已挂" else "字幕已挂") + " " + cidTag + pickTag
                        } else {
                            subNote = "字幕内容为空 $cidTag"
                        }
                    } else {
                        // url 为 null：把接口真实情况打出来，定位是风控还是结构问题
                        val ai = v2.data?.aiSubtitle?.subtitleUrl
                        val subObjNull = v2.data?.subtitle == null
                        val subsSize = v2.data?.subtitle?.subtitles?.size ?: 0
                        subNote = "无字幕(code=${v2.code},ai=${if (ai.isNullOrBlank()) "空" else "有"},subs=$subsSize${if (subObjNull) ",subObj=null" else ""}) $cidTag"
                    }
                } catch (e: Exception) {
                    subNote = "字幕拉取失败: ${e.message} [req=$reqCid play=$playCid]"
                }

                val mediaSource = if (sources.size == 1) sources[0]
                else MergingMediaSource(*sources.toTypedArray())

                // 续播：先读出上次进度，等播放器真正 ready 后再 seek。
                // 直接在 prepare() 后 seekTo 有时会被播放器丢掉，用监听器更稳。
                val savedPos = repo.getProgress(bvid)
                var pendingSeek = savedPos
                exoPlayer.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY && pendingSeek > 0) {
                            exoPlayer.seekTo(pendingSeek)
                            pendingSeek = 0
                        }
                    }
                    override fun onCues(cues: List<Cue>) {
                        _cues.value = cues
                    }
                })

                exoPlayer.setMediaSource(mediaSource)
                exoPlayer.prepare()

                // 字幕轨双重保险：构造时已设中文偏好，这里 ready 前再强制一次
                try {
                    val ts = exoPlayer.trackSelector as? DefaultTrackSelector
                    ts?.setParameters(
                        ts.buildUponParameters()
                            .setPreferredTextLanguage("zh")
                            .setSelectUndeterminedTextLanguage(true)
                    )
                } catch (_: Exception) { }

                // 播放中每 5 秒保存一次进度
                startProgressSave()
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    hasSubtitle = hasSub,
                    isAiSubtitle = isAi,
                    subtitleNote = subNote,
                    resumeFromSec = (savedPos / 1000).toInt(),
                    debugJson = debugRaw
                )

            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    loading = false, error = e.message ?: "播放失败"
                )
            }
        }
    }

    private fun startProgressSave() {
        viewModelScope.launch {
            while (true) {
                delay(5000)
                if (exoPlayer.isPlaying) repo.saveProgress(bvid, exoPlayer.currentPosition)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        runBlocking { repo.saveProgress(bvid, exoPlayer.currentPosition) }
        exoPlayer.release()
    }
}

class PlayerViewModelFactory(
    private val app: Application,
    private val bvid: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return PlayerViewModel(app, bvid) as T
    }
}
