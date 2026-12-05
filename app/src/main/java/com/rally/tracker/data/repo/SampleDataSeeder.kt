package com.rally.tracker.data.repo

import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.domain.ScheduleResolver
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Debug-only helper that fills the last six weeks with plausible workouts and body weights,
 * so charts and history can be tried out. Uses the normal save path, so PRs are computed as usual.
 */
@Singleton
class SampleDataSeeder @Inject constructor(
    private val plan: PlanRepository,
    private val workouts: WorkoutRepository,
    private val metrics: MetricsRepository,
    private val dates: DateProvider,
) {
    suspend fun seed() {
        val today = dates.today()
        val schedule = plan.getSchedule() ?: return
        val start = today.minusWeeks(6)
        var sessionIndex = 0
        var day: LocalDate = start
        while (day.isBefore(today)) {
            val sessionId = ScheduleResolver.sessionIdFor(day, schedule)
            if (sessionId != null) {
                plan.getSessionExercises(sessionId).forEachIndexed { i, exercise ->
                    val progress = sessionIndex / 4
                    val sets = when (exercise.type) {
                        ExerciseType.WEIGHT -> {
                            val base = 20.0 + i * 10 + progress * exercise.progressionStepLb
                            List(exercise.defaultSets) { s -> SetInput(base + s * 5, exercise.targetReps ?: 10, null) }
                        }
                        ExerciseType.BODYWEIGHT -> List(exercise.defaultSets) { SetInput(null, (exercise.targetReps ?: 10) + progress, null) }
                        ExerciseType.TIMED -> List(exercise.defaultSets) { SetInput(null, null, (exercise.targetSeconds ?: 25) + progress * 5) }
                        ExerciseType.CARDIO -> listOf(SetInput(null, null, exercise.targetSeconds ?: 900))
                    }
                    workouts.saveEntry(day, exercise.id, sessionId, sets, note = "", painFlag = false)
                }
                sessionIndex++
            }
            if (day.dayOfWeek.value == 1) metrics.addBodyMetric(day, 182.0 - sessionIndex * 0.4, 34.5 - sessionIndex * 0.05)
            day = day.plusDays(1)
        }
    }
}
