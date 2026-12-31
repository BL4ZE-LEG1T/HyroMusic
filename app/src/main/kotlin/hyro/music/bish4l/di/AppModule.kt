

package hyro.music.bish4l.di

import android.content.Context
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.room.Room
import hyro.music.bish4l.constants.MaxSongCacheSizeKey
import hyro.music.bish4l.db.InternalDatabase
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.listentogether.ListenTogetherManager
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope {
        return CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Singleton
    @Provides
    fun provideDao(
        database: InternalDatabase,
    ) = database.dao


    @Singleton
    @Provides
    fun provideDatabase(
        internalDatabase: InternalDatabase,
    ): MusicDatabase = MusicDatabase(internalDatabase)

    @Singleton
    @Provides
    fun provideInternalDatabase(
        @ApplicationContext context: Context,
    ): InternalDatabase = Room
        .databaseBuilder(context, InternalDatabase::class.java, InternalDatabase.DB_NAME)
        .openHelperFactory(hyro.music.bish4l.db.LibraryRescueFactory())
        .addMigrations(
            hyro.music.bish4l.db.MIGRATION_1_2,
            hyro.music.bish4l.db.MIGRATION_21_24,
            hyro.music.bish4l.db.MIGRATION_22_24,
            hyro.music.bish4l.db.MIGRATION_24_25,
            hyro.music.bish4l.db.MIGRATION_27_28,
            hyro.music.bish4l.db.MIGRATION_28_29,
            hyro.music.bish4l.db.MIGRATION_29_30,
            hyro.music.bish4l.db.MIGRATION_31_32,
            hyro.music.bish4l.db.MIGRATION_36_37,
            hyro.music.bish4l.db.MIGRATION_37_38,
            hyro.music.bish4l.db.MIGRATION_38_39,
            hyro.music.bish4l.db.MIGRATION_39_40,
            hyro.music.bish4l.db.MIGRATION_40_41,
            hyro.music.bish4l.db.MIGRATION_41_42,
            hyro.music.bish4l.db.MIGRATION_42_43,
            hyro.music.bish4l.db.MIGRATION_43_44,
            hyro.music.bish4l.db.MIGRATION_44_45,
        )
        .setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        .setTransactionExecutor(java.util.concurrent.Executors.newFixedThreadPool(4))
        .setQueryExecutor(java.util.concurrent.Executors.newFixedThreadPool(4))
        .addCallback(object : androidx.room.RoomDatabase.Callback() {
            override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                super.onOpen(db)
                try {
                    db.query("PRAGMA busy_timeout = 60000").close()
                    db.query("PRAGMA cache_size = -16000").close()
                    db.query("PRAGMA wal_autocheckpoint = 1000").close()
                    db.query("PRAGMA synchronous = NORMAL").close()
                } catch (e: Exception) {
                    timber.log.Timber.tag("MusicDatabase").e(e, "Failed to set PRAGMA settings")
                }
            }
        })
        .build()

    @Singleton
    @Provides
    fun provideDatabaseProvider(
        @ApplicationContext context: Context,
    ): DatabaseProvider = StandaloneDatabaseProvider(context)

    @Singleton
    @Provides
    @PlayerCache
    fun providePlayerCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
    ): SimpleCache {
        val cacheSize = context.dataStore[MaxSongCacheSizeKey] ?: 1024
        return SimpleCache(
            context.filesDir.resolve("exoplayer"),
            when (cacheSize) {
                -1 -> NoOpCacheEvictor()
                else -> LeastRecentlyUsedCacheEvictor(cacheSize * 1024 * 1024L)
            },
            databaseProvider,
        )
    }

    @Singleton
    @Provides
    @DownloadCache
    fun provideDownloadCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
    ): SimpleCache {
        return SimpleCache(
            context.filesDir.resolve("download"),
            NoOpCacheEvictor(),
            databaseProvider
        )
    }

    @Singleton
    @Provides
    fun provideListenTogetherManager(
        @ApplicationContext context: Context,
    ): ListenTogetherManager = ListenTogetherManager(context)
}
