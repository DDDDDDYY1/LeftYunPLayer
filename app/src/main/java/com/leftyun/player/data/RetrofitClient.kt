package com.leftyun.player.data

import com.google.android.exoplayer2.upstream.DefaultHttpDataSource
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/** 全局登录态（SESSDATA）。设置里填了就会带 cookie，能解锁更高清晰度。 */
object AuthState {
    var sessdata: String = ""
}

object RetrofitClient {

    private const val BASE = "https://api.bilibili.com/"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val headerInterceptor = Interceptor { chain ->
        val req = chain.request().newBuilder()
            .header("User-Agent", UA)
            .header("Referer", "https://www.bilibili.com")
        if (AuthState.sessdata.isNotBlank()) {
            req.header("Cookie", "SESSDATA=${AuthState.sessdata}")
        }
        chain.proceed(req.build())
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(headerInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val api: BilibiliApi = Retrofit.Builder()
        .baseUrl(BASE)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
        .build()
        .create(BilibiliApi::class.java)

    /** 给 ExoPlayer 用的数据源工厂：必须带 UA + Referer，否则 B 站 CDN 会拒绝。 */
    fun mediaDataSourceFactory(): DefaultHttpDataSource.Factory {
        return DefaultHttpDataSource.Factory()
            .setUserAgent(UA)
            .setDefaultRequestProperties(
                mapOf(
                    "Referer" to "https://www.bilibili.com",
                    "User-Agent" to UA
                )
            )
    }
}
