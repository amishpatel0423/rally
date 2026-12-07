package com.rally.tracker.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.SystemDateProvider
import com.rally.tracker.data.backup.drive.DriveApi
import com.rally.tracker.data.backup.drive.DriveAuthorizer
import com.rally.tracker.data.backup.drive.GoogleDriveAuthorizer
import com.rally.tracker.data.backup.drive.RestDriveApi
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.widget.WidgetDataChangeNotifier
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RallyDatabase =
        Room.databaseBuilder(context, RallyDatabase::class.java, RallyDatabase.NAME)
            .addMigrations(*RallyDatabase.MIGRATIONS)
            .addCallback(RallyDatabase.CALLBACK)
            .build()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("rally_prefs") })

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    abstract fun bindDateProvider(impl: SystemDateProvider): DateProvider

    @Binds
    abstract fun bindDataChangeNotifier(impl: WidgetDataChangeNotifier): DataChangeNotifier

    @Binds
    abstract fun bindDriveApi(impl: RestDriveApi): DriveApi

    @Binds
    abstract fun bindDriveAuthorizer(impl: GoogleDriveAuthorizer): DriveAuthorizer
}
