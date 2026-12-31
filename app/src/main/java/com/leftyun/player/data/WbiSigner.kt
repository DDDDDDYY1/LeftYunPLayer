package com.leftyun.player.data

import android.util.Log
import com.leftyun.player.data.RetrofitClient.api
import java.math.BigInteger
import java.security.MessageDigest

/**
 * B 站 WBI 签名工具。
 * 参考官方流程：取 nav 接口的 wbi_img -> 拼出 mixinKey -> 对参数排序后加 w_rid。
 */
object WbiSigner {

    private const val TAG = "WbiSigner"

    // 官方固定的 64 位重排表
    private val MIXIN_KEY_ENC_TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
        27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
        37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
        22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
    )

    @Volatile private var cachedMixinKey: String? = null
    @Volatile private var cacheTime = 0L

    /** 取 mixinKey，10 分钟内复用 */
    suspend fun getMixinKey(): String {
        val now = System.currentTimeMillis()
        val cached = cachedMixinKey
        if (cached != null && now - cacheTime < 10 * 60 * 1000) return cached

        val nav = api.getNav()
        val img = nav.data?.wbiImg?.imgUrl ?: error("无法获取 wbi_img")
        val sub = nav.data?.wbiImg?.subUrl ?: error("无法获取 wbi_img")
        val imgKey = img.substringAfterLast("/").substringBefore(".")
        val subKey = sub.substringAfterLast("/").substringBefore(".")
        val raw = imgKey + subKey
        // 官方算法：重排后只取前 32 位作为 mixinKey（少这步签名会全部失败）
        val mixinKey = MIXIN_KEY_ENC_TAB.map { raw[it] }.joinToString("").take(32)
        cachedMixinKey = mixinKey
        cacheTime = now
        Log.d(TAG, "mixinKey 已刷新")
        return mixinKey
    }

    /**
     * 对参数做 WBI 签名，返回带 w_rid 的新参数表。
     * 注意：值需要先经过 RFC3986 编码（与 JS encodeURIComponent 一致）。
     */
    suspend fun sign(params: Map<String, String>): Map<String, String> {
        val mixinKey = getMixinKey()
        val wts = (System.currentTimeMillis() / 1000).toString()
        val base = params.toMutableMap().apply { this["wts"] = wts }
        val sorted = base.toSortedMap()
        val query = sorted.entries.joinToString("&") { "${it.key}=${encode(it.value)}" }
        val wRid = md5(query + mixinKey)
        return sorted.toMutableMap().apply { put("w_rid", wRid) }
    }

    private fun encode(value: String): String = buildString {
        for (c in value) {
            if (c.isLetterOrDigit() || c in "!'()*-._~") append(c)
            else append("%" + c.code.toString(16).uppercase().padStart(2, '0'))
        }
    }

    private fun md5(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
