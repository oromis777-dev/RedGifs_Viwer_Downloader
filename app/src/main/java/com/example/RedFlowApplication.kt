package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.room.Room
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.AppDatabase
import com.example.data.local.BookmarksRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.network.RedGifsApiService
import com.example.data.network.RedGifsAuthManager
import com.example.data.network.RedGifsRepository
import com.example.download.DownloadCoordinator
import com.example.download.MediaStoreExporter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class AppContainer(application: Application) {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val sharedConnectionPool = ConnectionPool(8, 5, TimeUnit.MINUTES)

    val authManager: RedGifsAuthManager = RedGifsAuthManager(moshi, sharedConnectionPool)

    val apiOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(application.cacheDir, "redflow_http_cache"), 25L * 1024L * 1024L))
        .connectionPool(sharedConnectionPool)
        .addInterceptor(authManager.authInterceptor)
        .authenticator(authManager.tokenAuthenticator)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(sharedConnectionPool)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /**
     * Спільний дисковий LRU-кеш Media3 (120 МБ) для плавного зациклення та миттєвого повторного
     * відтворення відео у вертикальній стрічці без повторних мережевих запитів.
     */
    val videoCache: SimpleCache by lazy {
        val cacheDir = File(application.cacheDir, "redflow_video_cache").apply { mkdirs() }
        SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(120L * 1024L * 1024L),
            StandaloneDatabaseProvider(application)
        )
    }

    val videoDataSourceFactory: CacheDataSource.Factory by lazy {
        val upstream = OkHttpDataSource.Factory(mediaOkHttpClient)
            .setUserAgent(RedGifsAuthManager.USER_AGENT)
            .setDefaultRequestProperties(mapOf("Referer" to "https://www.redgifs.com/"))

        CacheDataSource.Factory()
            .setCache(videoCache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(RedGifsAuthManager.BASE_URL)
        .client(apiOkHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val apiService: RedGifsApiService = retrofit.create(RedGifsApiService::class.java)

    val mediaRepository: RedGifsRepository = RedGifsRepository(apiService)

    val database: AppDatabase = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        "redflow_downloads.db"
    )
        .addMigrations(AppDatabase.MIGRATION_1_2)
        .build()

    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(application)

    val bookmarksRepository: BookmarksRepository = BookmarksRepository(database.bookmarkDao())

    private val mediaStoreExporter: MediaStoreExporter = MediaStoreExporter(application)

    val downloadCoordinator: DownloadCoordinator = DownloadCoordinator(
        context = application,
        downloadDao = database.downloadDao(),
        bookmarkDao = database.bookmarkDao(),
        preferencesRepository = preferencesRepository,
        okHttpClient = mediaOkHttpClient,
        exporter = mediaStoreExporter
    )
}

class RedFlowApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { container.mediaOkHttpClient }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "redflow_image_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        }
    }
}
