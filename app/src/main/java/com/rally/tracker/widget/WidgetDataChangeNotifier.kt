package com.rally.tracker.widget

import android.content.Context
import com.rally.tracker.data.DataChangeNotifier
import com.rally.tracker.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Refreshes the home-screen widget whenever workout data changes (coalescing bursts of saves). */
@Singleton
class WidgetDataChangeNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope scope: CoroutineScope,
) : DataChangeNotifier {
    private val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        scope.launch {
            requests.collectLatest {
                delay(COALESCE_MS)
                runCatching { RallyWidget.refresh(context) }
            }
        }
    }

    override fun onWorkoutDataChanged() {
        requests.tryEmit(Unit)
    }

    private companion object {
        const val COALESCE_MS = 300L
    }
}
