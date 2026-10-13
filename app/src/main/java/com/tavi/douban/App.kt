package com.tavi.douban

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.tavi.douban.data.DoubanApi
import com.tavi.douban.data.Prefs
import okhttp3.OkHttpClient

class App : Application(), SingletonImageLoader.Factory {
    lateinit var prefs: Prefs; private set
    lateinit var api: DoubanApi; private set

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        runCatching { CrashLog.install(this) }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        api = DoubanApi(cacheDir)
        // 只在用户开过提醒时才碰 WorkManager；出错也不影响启动
        if (prefs.releaseRemind) runCatching { ReleaseReminder.sync(this, true) }
    }

    /** 豆瓣图床（doubanio.com）不带 Referer 会返回 418，图片请求统一补上 */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val r = chain.request()
            chain.proceed(
                if (r.url.host.endsWith("doubanio.com")) r.newBuilder()
                    .header("Referer", DoubanApi.REFERER).header("User-Agent", DoubanApi.UA).build() else r
            )
        }.build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("img")).maxSizeBytes(200L shl 20).build() }
            .crossfade(true)
            .build()
    }
}
