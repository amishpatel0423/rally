package com.rally.tracker.testutil

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.RallyDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

fun inMemoryDb(): RallyDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), RallyDatabase::class.java)
        .allowMainThreadQueries()
        .addCallback(RallyDatabase.CALLBACK)
        .build()

class FakeDates(var date: LocalDate = LocalDate.of(2026, 12, 4), var millis: Long = 1_000L) : DateProvider {
    override fun today(): LocalDate = date
    override fun nowMillis(): Long = millis++
    override fun todayFlow(): Flow<LocalDate> = flowOf(date)
}

class CountingNotifier : DataChangeNotifier {
    var count = 0
    override fun onWorkoutDataChanged() {
        count++
    }
}
