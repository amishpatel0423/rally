package com.rally.tracker.widget

import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.EntryStatus
import com.rally.tracker.data.db.ExerciseEntity
import com.rally.tracker.data.db.ExerciseType
import com.rally.tracker.data.prefs.SettingsRepository
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.data.repo.PlanRepository
import com.rally.tracker.data.repo.WorkoutRepository
import com.rally.tracker.data.seed.PhysioItem
import com.rally.tracker.data.seed.SeedPlan
import com.rally.tracker.domain.NextExercisePredictor
import com.rally.tracker.domain.Progression
import com.rally.tracker.domain.ScheduleResolver
import com.rally.tracker.domain.SuggestionReason
import com.rally.tracker.domain.WeightUnit
import com.rally.tracker.domain.formatNumber
import com.rally.tracker.domain.formatWeight
import com.rally.tracker.domain.shortDayName
import com.rally.tracker.domain.targetLabel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

data class WidgetExercise(
    val id: String,
    val name: String,
    val done: Boolean,
    val skipped: Boolean,
    /** Suggested weight (or reps/time) shown on the right. */
    val trailing: String,
)

/** One day in the week strip or month grid. */
data class WidgetDay(
    val date: LocalDate,
    /** Colour of the session trained that day, or null if nothing was logged. */
    val trainedToken: String?,
    /** Colour of the session the schedule plans for that day (for upcoming days). */
    val plannedToken: String?,
    val isToday: Boolean,
    val isPast: Boolean = false,
)

data class WidgetState(
    val header: String,
    val colorToken: String?,
    val exercises: List<WidgetExercise>,
    val physio: List<Pair<PhysioItem, Boolean>>,
    val sessionName: String? = null,
    /** Predicted next exercise (see NextExercisePredictor). */
    val upNextId: String? = null,
    /** Monday to Sunday of this week. */
    val week: List<WidgetDay> = emptyList(),
    /** Every day of this month. */
    val month: List<WidgetDay> = emptyList(),
    val nextTraining: String? = null,
) {
    val upNext: WidgetExercise? get() = exercises.firstOrNull { it.id == upNextId }
    val weekWorkouts: Int get() = week.count { it.trainedToken != null }
    val monthWorkouts: Int get() = month.count { it.trainedToken != null }

    val isRestDay: Boolean get() = colorToken == null
    val doneCount: Int get() = exercises.count { it.done || it.skipped }
}

/** Builds what the widget shows for today, mirroring the Today screen. */
class WidgetDataLoader @Inject constructor(
    private val plan: PlanRepository,
    private val workouts: WorkoutRepository,
    private val metrics: MetricsRepository,
    private val settings: SettingsRepository,
    private val dates: DateProvider,
) {
    /** Re-loads whenever the date, logged workouts, plan, schedule, settings or physio checks change. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<WidgetState> = dates.todayFlow().flatMapLatest { date ->
        combine(
            workouts.daySummaries,
            workouts.entriesForDate(date),
            plan.schedule,
            plan.sessionExerciseCounts,
            combine(settings.settings, metrics.physio(date)) { a, b -> a to b },
        ) { _, _, _, _, _ -> }
            .mapLatest { load() }
    }

    suspend fun load(): WidgetState {
        plan.ensureSeeded()
        val date = dates.today()
        val day = workouts.dayByDate(date).first()
        val schedule = plan.getSchedule()
        val scheduledId = schedule?.let { ScheduleResolver.sessionIdFor(date, it) }
        val session = (day?.sessionId ?: scheduledId)?.let { plan.getSession(it) }
        val dayLabel = shortDayName(date.dayOfWeek)

        // Week strip and month grid: what was trained, and what the schedule has planned.
        val tokens = plan.getSessions().associate { it.id to it.colorToken }
        val trained = workouts.daySummaries.first()
            .filter { it.doneCount > 0 }
            .associate { it.date to (it.colorToken ?: "sky") }
        fun dayInfo(d: LocalDate) = WidgetDay(
            date = d,
            trainedToken = trained[d.toString()],
            plannedToken = schedule?.let { ScheduleResolver.sessionIdFor(d, it) }?.let { tokens[it] },
            isToday = d == date,
            isPast = d < date,
        )
        val monday = date.with(DayOfWeek.MONDAY)
        val week = (0L until 7L).map { dayInfo(monday.plusDays(it)) }
        val month = (1..date.lengthOfMonth()).map { dayInfo(date.withDayOfMonth(it)) }
        val nextTraining = schedule?.let { ScheduleResolver.nextTrainingDay(date, it) }?.let { (d, id) ->
            plan.getSession(id)?.let { "Next: ${it.name} ${shortDayName(d.dayOfWeek)}" }
        }

        if (session == null) {
            val physio = metrics.physio(date).first()
            return WidgetState(
                header = "$dayLabel · Rest day · Physio",
                colorToken = null,
                exercises = emptyList(),
                physio = SeedPlan.physioItems.map { it to (physio[it.key] == true) },
                week = week,
                month = month,
                nextTraining = nextTraining,
            )
        }

        val unit = settings.currentSettings().unit
        val exercises = plan.getSessionExercises(session.id)
        val today = workouts.entriesForDate(date).first().associateBy { it.entry.exerciseId }
        val last = workouts.lastDoneBefore(exercises.map { it.id }, date).first()
        val todayEntries = workouts.entriesForDate(date).first()
        val upNext = NextExercisePredictor.predict(
            planOrder = exercises.map { it.id },
            doneToday = todayEntries.sortedBy { it.entry.createdAt }.map { it.entry.exerciseId },
            history = workouts.sessionLogOrder(session.id, date).first(),
        )
        return WidgetState(
            header = "$dayLabel · ${session.name}",
            colorToken = session.colorToken,
            sessionName = session.name,
            upNextId = upNext?.exerciseId,
            week = week,
            month = month,
            exercises = exercises.map { exercise ->
                val entry = today[exercise.id]
                WidgetExercise(
                    id = exercise.id,
                    name = exercise.name,
                    done = entry?.entry?.status == EntryStatus.DONE,
                    skipped = entry?.entry?.status == EntryStatus.SKIPPED,
                    trailing = trailingFor(exercise, last[exercise.id]?.let { Progression.suggest(exercise, it.sets, it.entry.painFlag) }, unit),
                )
            },
            physio = emptyList(),
        )
    }

    private fun trailingFor(exercise: ExerciseEntity, suggestion: com.rally.tracker.domain.Suggestion?, unit: WeightUnit): String {
        val first = suggestion?.takeIf { it.reason != SuggestionReason.FIRST_TIME }?.sets?.lastOrNull()
            ?: return exercise.targetLabel()
        return when (exercise.type) {
            ExerciseType.WEIGHT -> first.weightLb?.let { "${formatWeight(it, unit)} ${unit.label}" } ?: exercise.targetLabel()
            ExerciseType.BODYWEIGHT -> "${first.reps ?: 0} reps"
            ExerciseType.TIMED -> "${first.seconds ?: 0} sec"
            ExerciseType.CARDIO -> "${formatNumber((first.seconds ?: 0) / 60.0)} min"
        }
    }
}
