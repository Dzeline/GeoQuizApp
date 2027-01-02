package com.example.geoquiz.di

import android.content.Context
import androidx.room.Room
import com.example.geoquiz.data.local.database.ContactKeyDao
import com.example.geoquiz.data.local.database.FingerprintDao
import com.example.geoquiz.data.local.database.GeoQuizDatabase
import com.example.geoquiz.data.local.database.PlaceDao
import com.example.geoquiz.data.local.database.LocationLogDao
import com.example.geoquiz.data.local.database.MessageDao
import com.example.geoquiz.data.local.database.RiderDao
import com.example.geoquiz.data.local.repository.LocationLogRepositoryImpl
import com.example.geoquiz.data.local.repository.MessageRepositoryImpl
import com.example.geoquiz.data.local.repository.RiderRepositoryImpl
import com.example.geoquiz.domain.repository.LocationLogRepository
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** A scope that lives as long as the app, for work that must finish even if a screen closes. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** The dispatcher for blocking I/O (location and telephony lookups). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    @Suppress("DEPRECATION")
    fun provideDatabase(@ApplicationContext context: Context): GeoQuizDatabase =
        Room.databaseBuilder(context, GeoQuizDatabase::class.java, GeoQuizDatabase.NAME)
            .addMigrations(GeoQuizDatabase.MIGRATION_1_2, GeoQuizDatabase.MIGRATION_2_3, GeoQuizDatabase.MIGRATION_3_4)
            .fallbackToDestructiveMigration() // Wipes data only if no migration exists.
            .build()

    @Provides
    fun provideMessageDao(db: GeoQuizDatabase): MessageDao = db.messageDao()

    @Provides
    fun provideLocationLogDao(db: GeoQuizDatabase): LocationLogDao = db.locationLogDao()

    @Provides
    fun provideRiderDao(db: GeoQuizDatabase): RiderDao = db.riderDao()

    @Provides
    fun provideContactKeyDao(db: GeoQuizDatabase): ContactKeyDao = db.contactKeyDao()

    @Provides
    fun providePlaceDao(db: GeoQuizDatabase): PlaceDao = db.placeDao()

    @Provides
    fun provideFingerprintDao(db: GeoQuizDatabase): FingerprintDao = db.fingerprintDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindMessageRepository(impl: MessageRepositoryImpl): MessageRepository

    @Binds
    @Singleton
    abstract fun bindLocationLogRepository(impl: LocationLogRepositoryImpl): LocationLogRepository

    @Binds
    @Singleton
    abstract fun bindRiderRepository(impl: RiderRepositoryImpl): RiderRepository
}

@Module
@InstallIn(SingletonComponent::class)
object CoroutinesModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
