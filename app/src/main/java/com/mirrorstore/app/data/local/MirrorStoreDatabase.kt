package com.mirrorstore.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.mirrorstore.app.data.local.dao.DownloadDao
import com.mirrorstore.app.data.local.dao.FavoriteAppDao
import com.mirrorstore.app.data.local.dao.InstalledAppDao
import com.mirrorstore.app.data.local.dao.PageCacheDao
import com.mirrorstore.app.data.local.dao.SearchHistoryDao
import com.mirrorstore.app.data.local.entity.DownloadEntity
import com.mirrorstore.app.data.local.entity.FavoriteAppEntity
import com.mirrorstore.app.data.local.entity.InstalledAppEntity
import com.mirrorstore.app.data.local.entity.PageCacheEntity
import com.mirrorstore.app.data.local.entity.SearchHistoryEntity

@Database(
    entities = [
        DownloadEntity::class,
        InstalledAppEntity::class,
        FavoriteAppEntity::class,
        SearchHistoryEntity::class,
        PageCacheEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class MirrorStoreDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun installedAppDao(): InstalledAppDao
    abstract fun favoriteAppDao(): FavoriteAppDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun pageCacheDao(): PageCacheDao
}
