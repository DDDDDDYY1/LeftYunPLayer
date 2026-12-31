package com.leftyun.player.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "leftyun_settings")

/**
 * 设置存储（DataStore）：
 * - uid：要看的 UP 主，默认左程云 8888480
 * - sessdata：B 站登录 cookie，填了能看更高清晰度
 * - quality：清晰度偏好（16=360p 32=480p 64=720p 80=1080p 112=1080p+）
 */
class SettingsRepository(private val context: Context) {

    companion object {
        val UID = stringPreferencesKey("uid")
        val SESSDATA = stringPreferencesKey("sessdata")
        val QUALITY = intPreferencesKey("quality")
        const val DEFAULT_UID = "8888480"
    }

    val uidFlow: Flow<String> = context.dataStore.data.map { it[UID] ?: DEFAULT_UID }
    val sessdataFlow: Flow<String> = context.dataStore.data.map { it[SESSDATA] ?: "" }
    val qualityFlow: Flow<Int> = context.dataStore.data.map { it[QUALITY] ?: 80 }

    suspend fun getUid(): String = uidFlow.first()
    suspend fun getQuality(): Int = qualityFlow.first()

    suspend fun saveUid(v: String) = context.dataStore.edit { it[UID] = v }
    suspend fun saveQuality(v: Int) = context.dataStore.edit { it[QUALITY] = v }

    suspend fun saveSessdata(v: String) {
        context.dataStore.edit { it[SESSDATA] = v }
        AuthState.sessdata = v
    }

    /** 启动时把已保存的 SESSDATA 同步给网络层 */
    suspend fun applyAuth() {
        AuthState.sessdata = sessdataFlow.first()
    }

    /* ---------- 播放进度（续播）：按 bvid 记忆上次看到的位置（毫秒） ---------- */
    private fun progressKey(bvid: String) = longPreferencesKey("progress_$bvid")

    suspend fun getProgress(bvid: String): Long =
        context.dataStore.data.first()[progressKey(bvid)] ?: 0L

    suspend fun saveProgress(bvid: String, posMs: Long) =
        context.dataStore.edit { it[progressKey(bvid)] = posMs }

    /** 一次性读出所有已记忆的播放进度：bvid -> 已看毫秒数。供列表页画进度条用。 */
    suspend fun getAllProgress(): Map<String, Long> {
        val prefs = context.dataStore.data.first()
        val map = mutableMapOf<String, Long>()
        prefs.asMap().forEach { (key, value) ->
            val name = key.name
            if (name.startsWith("progress_") && value is Long) {
                map[name.removePrefix("progress_")] = value
            }
        }
        return map
    }
}
