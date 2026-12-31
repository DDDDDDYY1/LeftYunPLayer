package com.leftyun.player.data

import java.io.File

object SubtitleParser {

    /**
     * 从 player/v2 的结果里挑一条最合适的中文字幕，返回整条条目，便于诊断。
     * 优先级：手动中文(zh) > AI 中文(ai-zh) > 其它 AI 字幕 > 兜底任意一条。
     *
     * 为什么手动优先：用户反馈「部分视频字幕内容像抓了别的视频的」——排查后确认不是
     * cid 取错（否则视频画面也会错），而是 B站 服务端给该 cid 挂的 AI(ai-zh) 字幕本身
     * 错绑（B站 AI 字幕批量生成的常见坑）。手动中文(zh) 是创作者自己上传的，必定与视频
     * 对得上，所以优先用它即可规避这批串台；只在没有手动时才退用 AI。
     */
    fun pickSubtitleItem(data: PlayerV2Data?): SubtitleItem? {
        // 真实结构：字幕（含 AI 字幕）都在 subtitle.subtitles 里，lan 常为 "ai-zh"，type=1
        val subs = data?.subtitle?.subtitles ?: return null
        val valid = subs.filter { it.subtitleUrl.isNotBlank() }
        if (valid.isEmpty()) return null
        // 1) 手动中文：创作者上传，保证与视频一致（最可靠，优先用它避免 AI 串台）
        valid.firstOrNull { it.lan.equals("zh", ignoreCase = true) }?.let { return it }
        // 2) AI 中文：没有手动时才用 AI
        valid.firstOrNull { it.lan.equals("ai-zh", ignoreCase = true) }?.let { return it }
        // 3) 其它 AI 字幕（兜底，可能非中文 / 也可能串台）
        valid.firstOrNull { it.type == 1 || it.lan.startsWith("ai", ignoreCase = true) }?.let { return it }
        // 4) 实在没有中文，随便一条，至少把字幕挂上
        return valid.first()
    }

    /** 从 player/v2 的结果里挑一个最合适的中文字幕，优先 AI 字幕。 */
    fun pickSubtitleUrl(data: PlayerV2Data?): String? {
        val chosen = pickSubtitleItem(data)
        if (chosen != null) return fixUrl(chosen.subtitleUrl)
        // 兜底：极少数视频 AI 字幕单独放在 ai_subtitle.ai_url
        val aiFallback = data?.aiSubtitle?.subtitleUrl
        if (!aiFallback.isNullOrBlank()) return fixUrl(aiFallback)
        return null
    }

    private fun fixUrl(u: String?): String? {
        if (u.isNullOrBlank()) return null
        return if (u.startsWith("//")) "https:$u" else u
    }

    /** 单独的 AI 字幕地址（用于判断当前挂的是不是 AI 字幕）。 */
    fun aiSubtitleUrl(data: PlayerV2Data?): String? {
        val ai = pickSubtitleItem(data)
        if (ai != null) return fixUrl(ai.subtitleUrl)
        return fixUrl(data?.aiSubtitle?.subtitleUrl)
    }

    /** B 站字幕 json -> WebVTT 文本 */
    fun toWebVtt(sub: BiliSubtitle?): String {
        val sb = StringBuilder("WEBVTT\n\n")
        val body = sub?.body ?: return sb.toString()
        body.forEachIndexed { i, line ->
            sb.append("${i + 1}\n")
            sb.append("${fmt(line.from)} --> ${fmt(line.to)}\n")
            sb.append("${line.content}\n\n")
        }
        return sb.toString()
    }

    fun writeVtt(cacheDir: File, cid: Long, vtt: String): File {
        val file = File(cacheDir, "sub_$cid.vtt")
        file.writeText(vtt)
        return file
    }

    private fun fmt(sec: Double): String {
        val ms = (sec * 1000).toLong().coerceAtLeast(0)
        val h = ms / 3_600_000
        val m = (ms % 3_600_000) / 60_000
        val s = (ms % 60_000) / 1000
        val milli = ms % 1000
        return "%02d:%02d:%02d.%03d".format(h, m, s, milli)
    }
}
