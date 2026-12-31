package com.leftyun.player.data

import com.google.gson.annotations.SerializedName

/* ---------- nav / WBI ---------- */
data class NavResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("data") val data: NavData?
)
data class NavData(
    @SerializedName("wbi_img") val wbiImg: WbiImg?
)
data class WbiImg(
    @SerializedName("img_url") val imgUrl: String,
    @SerializedName("sub_url") val subUrl: String
)

/* ---------- 视频列表（space/wbi/arc/search） ---------- */
data class ArcSearchResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: ArcData?
)
data class ArcData(
    @SerializedName("list") val list: ArcList?,
    @SerializedName("page") val page: ArcPage?
)
data class ArcList(
    @SerializedName("vlist") val vlist: List<VideoItem>?
)
data class ArcPage(
    @SerializedName("count") val count: Int,
    @SerializedName("pn") val pn: Int,
    @SerializedName("ps") val ps: Int
)
data class VideoItem(
    @SerializedName("aid") val aid: Long,
    @SerializedName("bvid") val bvid: String,
    @SerializedName("title") val title: String,
    @SerializedName("author") val author: String,
    @SerializedName("pic") val pic: String,
    @SerializedName("created") val created: Long,
    @SerializedName("length") val length: String,   // "mm:ss"
    @SerializedName("play") val play: Int,
    @SerializedName("duration") val duration: Int
)

/* ---------- 视频详情（web-interface/view）拿 cid ---------- */
data class ViewResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("data") val data: ViewData?
)
data class ViewData(
    @SerializedName("bvid") val bvid: String,
    @SerializedName("title") val title: String,
    @SerializedName("cid") val cid: Long,
    @SerializedName("duration") val duration: Int,
    @SerializedName("pages") val pages: List<ViewPage>?
)
data class ViewPage(
    @SerializedName("cid") val cid: Long,
    @SerializedName("page") val page: Int,
    @SerializedName("part") val part: String
)

/* ---------- 播放地址（player/playurl） ---------- */
data class PlayUrlResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: PlayData?
)
data class PlayData(
    // 回包自带的 cid：视频流实际用的 cid，与请求 cid 比对可发现 getView 给的 cid 是否漂移。
    @SerializedName("cid") val cid: Long? = null,
    @SerializedName("durl") val durl: List<Durl>?,
    @SerializedName("dash") val dash: Dash?,
    @SerializedName("quality") val quality: Int,
    @SerializedName("accept_description") val acceptDescription: List<String>?
)
data class Durl(
    @SerializedName("url") val url: String,
    @SerializedName("backup_url") val backupUrl: List<String>?
)
data class Dash(
    @SerializedName("video") val video: List<DashItem>,
    @SerializedName("audio") val audio: List<DashItem>
)
data class DashItem(
    @SerializedName("baseUrl") val baseUrl: String,
    @SerializedName("backupUrl") val backupUrl: List<String>?,
    @SerializedName("bandwidth") val bandwidth: Int,
    @SerializedName("id") val id: Int
)

/* ---------- 字幕（player/v2） ---------- */
data class PlayerV2Response(
    @SerializedName("code") val code: Int,
    @SerializedName("data") val data: PlayerV2Data?
)
data class PlayerV2Data(
    // 回包自带的 cid：用来和「我们请求时用的 cid」比对，定位字幕串台是不是 cid 错配。
    @SerializedName("cid") val cid: Long? = null,
    @SerializedName("subtitle") val subtitle: SubtitleInfo?,
    @SerializedName("ai_subtitle") val aiSubtitle: AiSubtitle?
)
data class SubtitleInfo(
    // 真实字段名是 subtitles（复数），不是 list！之前读 list 永远为 null -> list=0。
    @SerializedName("subtitles") val subtitles: List<SubtitleItem>?
)
data class SubtitleItem(
    @SerializedName("id") val id: Long,
    @SerializedName("id_str") val idStr: String? = null,
    @SerializedName("lan") val lan: String,
    @SerializedName("lan_doc") val lanDoc: String,
    @SerializedName("subtitle_url") val subtitleUrl: String,
    @SerializedName("type") val type: Int = 0,        // 1 = AI 字幕
    @SerializedName("ai_type") val aiType: Int? = null,
    @SerializedName("ai_status") val aiStatus: Int? = null
)
data class AiSubtitle(
    // 部分视频的 AI 字幕单独放这里（键是 ai_url）；但多数视频 AI 字幕直接挂在 subtitle.subtitles 里。
    @SerializedName("ai_url") val subtitleUrl: String?,
    @SerializedName("type") val type: Int?
)

/* ---------- 字幕内容（subtitle json 本体） ---------- */
data class BiliSubtitle(
    @SerializedName("body") val body: List<SubtitleLine>?
)
data class SubtitleLine(
    @SerializedName("from") val from: Double,
    @SerializedName("to") val to: Double,
    @SerializedName("content") val content: String,
    @SerializedName("location") val location: Int?
)
