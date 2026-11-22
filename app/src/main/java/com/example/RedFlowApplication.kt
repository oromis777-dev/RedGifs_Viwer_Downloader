package com.example

import android.app.Application
import androidx.room.Room
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.network.RedGifsApiService
import com.example.data.network.RedGifsAuthManager
import com.example.data.network.RedGifsRepository
import com.example.download.DownloadCoordinator
import com.example.download.MediaStoreExporter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val authManager: RedGifsAuthManager = RedGifsAuthManager(moshi)

    val apiOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authManager.authInterceptor)
        .authenticator(authManager.tokenAuthenticator)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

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
    ).fallbackToDestructiveMigration(dropAllTables = true).build()

    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(application)

    private val mediaStoreExporter: MediaStoreExporter = MediaStoreExporter(application)

    val downloadCoordinator: DownloadCoordinator = DownloadCoordinator(
        context = application,
        downloadDao = database.downloadDao(),
        preferencesRepository = preferencesRepository,
        okHttpClient = mediaOkHttpClient,
        exporter = mediaStoreExporter
    )
}

class RedFlowApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
