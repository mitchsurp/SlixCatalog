package dev.slixcatalog.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dev.slixcatalog.app.data.db.SlixCatalogDatabase
import dev.slixcatalog.app.data.prefs.AppPreferences
import dev.slixcatalog.app.data.repository.CatalogRepository
import dev.slixcatalog.app.data.sync.CatalogSyncManager
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class SlixCatalogApp : Application(), ImageLoaderFactory {

    lateinit var httpClient: OkHttpClient
        private set

    lateinit var database: SlixCatalogDatabase
        private set

    lateinit var preferences: AppPreferences
        private set

    lateinit var repository: CatalogRepository
        private set

    override fun onCreate() {
        super.onCreate()
        httpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        database = SlixCatalogDatabase.getInstance(this)
        preferences = AppPreferences(this)
        repository = CatalogRepository(
            context = this,
            db = database,
            prefs = preferences,
            syncManager = CatalogSyncManager(httpClient),
        )
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(httpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, IMAGE_CACHE_DIR))
                    .maxSizeBytes(100L * 1024L * 1024L) // 100 MB cap
                    .build()
            }
            .crossfade(true)
            .build()
    }

    fun getImageCacheSizeBytes(): Long {
        val dir = File(cacheDir, IMAGE_CACHE_DIR)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearImageCache() {
        File(cacheDir, IMAGE_CACHE_DIR).deleteRecursively()
    }

    companion object {
        private const val IMAGE_CACHE_DIR = "figurine_image_cache"
    }
}
