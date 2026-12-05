package com.rally.tracker.ui.common

import com.rally.tracker.data.repo.DeletedSnapshot
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class UndoEvent(val message: String, val snapshot: DeletedSnapshot)

/**
 * App-wide "deleted · Undo" messages. Lives outside any screen so an undo still works after the
 * screen that deleted something has been closed.
 */
@Singleton
class UndoManager @Inject constructor(
    private val workouts: WorkoutRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<UndoEvent> = _events.asSharedFlow()

    fun offer(message: String, snapshot: DeletedSnapshot) {
        _events.tryEmit(UndoEvent(message, snapshot))
    }

    fun undo(event: UndoEvent) {
        scope.launch { workouts.restore(event.snapshot) }
    }
}
