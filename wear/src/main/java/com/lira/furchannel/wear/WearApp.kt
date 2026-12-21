package com.lira.furchannel.wear

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * 图片缓存的唯一入口。
 *
 * 手表只有 2G 内存、404mAh 电池，图每次重新下载 + 解码是最贵的两件事：
 * - 内存池按屏占比给（不会把 Dalvik 堆吃满）
 * - 磁盘 32MB，跨启动复用；关掉 crossfade，少一帧合成
 * - respectCacheHeaders = false：站点返回的图片常常没有缓存头，按不缓存处理就白下了
 */
class WearApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.12)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(32L * 1024 * 1024)
                .build()
        }
        .respectCacheHeaders(false)
        .crossfade(false)
        .build()
}
