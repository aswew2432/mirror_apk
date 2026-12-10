package com.mirrorstore.app.core.di

import android.content.Context
import androidx.room.Room
import com.mirrorstore.app.core.network.WebKitCookieBridgeJar
import com.mirrorstore.app.core.util.AndroidDeviceSpecProvider
import com.mirrorstore.app.core.util.DeviceSpecProvider
import com.mirrorstore.app.data.local.MirrorStoreDatabase
import com.mirrorstore.app.data.local.dao.DownloadDao
import com.mirrorstore.app.data.local.dao.FavoriteAppDao
import com.mirrorstore.app.data.local.dao.InstalledAppDao
import com.mirrorstore.app.data.local.dao.PageCacheDao
import com.mirrorstore.app.data.local.dao.SearchHistoryDao
import com.mirrorstore.app.data.source.apkmirror.ApkMirrorSource
import com.mirrorstore.app.data.source.custom.DynamicApkSourceRouter
import com.mirrorstore.app.domain.source.ApkSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppProvidersModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideHttpCache(@ApplicationContext context: Context): Cache {
        val cacheDir = File(context.cacheDir, "okhttp_mirror_cache")
        return Cache(cacheDir, 30L * 1024L * 1024L) // 30 MB HTTP cache
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(cache: Cache): OkHttpClient {
        return OkHttpClient.Builder()
            .cache(cache)
            .cookieJar(WebKitCookieBridgeJar())
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", ApkMirrorSource.USER_AGENT)
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MirrorStoreDatabase {
        return Room.databaseBuilder(
            context,
            MirrorStoreDatabase::class.java,
            "mirrorstore.db"
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideDownloadDao(db: MirrorStoreDatabase): DownloadDao = db.downloadDao()

    @Provides
    fun provideInstalledAppDao(db: MirrorStoreDatabase): InstalledAppDao = db.installedAppDao()

    @Provides
    fun provideFavoriteAppDao(db: MirrorStoreDatabase): FavoriteAppDao = db.favoriteAppDao()

    @Provides
    fun provideSearchHistoryDao(db: MirrorStoreDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides
    fun providePageCacheDao(db: MirrorStoreDatabase): PageCacheDao = db.pageCacheDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindingsModule {

    @Binds
    @Singleton
    abstract fun bindApkSource(router: DynamicApkSourceRouter): ApkSource

    @Binds
    @Singleton
    abstract fun bindDeviceSpecProvider(impl: AndroidDeviceSpecProvider): DeviceSpecProvider
}
