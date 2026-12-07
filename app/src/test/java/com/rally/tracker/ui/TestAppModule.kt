package com.rally.tracker.ui

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.RallyDatabase
import com.rally.tracker.di.AppModule
import com.rally.tracker.di.ApplicationScope
import com.rally.tracker.di.BindingsModule
import com.rally.tracker.data.backup.drive.DriveApi
import com.rally.tracker.data.backup.drive.DriveAuthorizer
import com.rally.tracker.testutil.FakeDates
import com.rally.tracker.testutil.FakeDriveApi
import com.rally.tracker.testutil.FakeDriveAuthorizer
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.time.LocalDate
import java.util.UUID
import javax.inject.Singleton

/** Replaces the real database, DataStore, clock and widget notifier in Hilt UI tests. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AppModule::class, BindingsModule::class])
object TestAppModule {
    /** Monday, so the Upper A session is scheduled. */
    val TEST_DATE: LocalDate = LocalDate.of(2026, 12, 7)

    @Provides
    @Singleton
    fun db(@ApplicationContext context: Context): RallyDatabase =
        Room.inMemoryDatabaseBuilder(context, RallyDatabase::class.java).allowMainThreadQueries().build()

    @Provides
    @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(produceFile = { File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb") })

    @Provides
    @Singleton
    @ApplicationScope
    fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun dates(): DateProvider = FakeDates(TEST_DATE)

    @Provides
    @Singleton
    fun notifier(): DataChangeNotifier = DataChangeNotifier {}

    @Provides
    @Singleton
    fun driveApi(): DriveApi = FakeDriveApi()

    @Provides
    @Singleton
    fun driveAuthorizer(): DriveAuthorizer = FakeDriveAuthorizer()
}
