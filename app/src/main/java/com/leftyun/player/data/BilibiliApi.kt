package com.leftyun.player.data

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Url

interface BilibiliApi {

    /** 获取 WBI 签名所需的 wbi_img（无需签名） */
    @GET("x/web-interface/nav")
    suspend fun getNav(): NavResponse

    /** 某 UP 主的投稿列表（需要 WBI 签名） */
    @GET("x/space/wbi/arc/search")
    suspend fun getArcSearch(
        @QueryMap(encoded = true) params: Map<String, String>
    ): ArcSearchResponse

    /** 视频详情，拿 cid（需要 WBI 签名） */
    @GET("x/web-interface/view")
    suspend fun getView(
        @QueryMap(encoded = true) params: Map<String, String>
    ): ViewResponse

    /** 播放地址（需要 WBI 签名） */
    @GET("x/player/playurl")
    suspend fun getPlayUrl(
        @QueryMap(encoded = true) params: Map<String, String>
    ): PlayUrlResponse

    /** 字幕列表 / AI 字幕（需要 WBI 签名）。
     *  注意：用移动端同款接口 x/player/wbi/v2，而非网页版 x/player/v2。
     *  实测网页版 v2 返回的 ai-zh 字幕文件 URL 指向串台的错误版本，
     *  而移动端 wbi/v2 返回正确的 ai-zh 文件。 */
    @GET("x/player/wbi/v2")
    suspend fun getPlayerV2(
        @QueryMap(encoded = true) params: Map<String, String>
    ): PlayerV2Response

    /** 调试用：返回 x/player/wbi/v2 的原始 JSON 字符串（不改 Gson 解析） */
    @GET("x/player/wbi/v2")
    suspend fun getPlayerV2Raw(
        @QueryMap(encoded = true) params: Map<String, String>
    ): ResponseBody

    /** 拉取字幕 json 本体（字幕文件在 hdslb.com 上） */
    @GET
    suspend fun getSubtitle(@Url url: String): BiliSubtitle
}
