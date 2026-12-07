package com.rally.tracker.ui.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.db.HabitEntity
import com.rally.tracker.data.repo.HabitRepository
import com.rally.tracker.domain.HabitDayStatus
import com.rally.tracker.domain.bestStreak
import com.rally.tracker.domain.habitDayStatus
import com.rally.tracker.domain.streak
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/** One habit on one day. */
data class HabitDay(val habit: HabitEntity, val count: Int, val status: HabitDayStatus) {
    val target: Int get() = habit.targetPerDay.coerceAtLeast(1)
}

/** One calendar day: every habit's status that day (only the chosen one when filtered). */
data class CalendarDayCell(val date: LocalDate, val habits: List<HabitDay>) {
    private val counted get() = habits.filter { it.status != HabitDayStatus.NOT_DUE }
    val due: Int get() = counted.size
    val done: Int get() = counted.count { it.status == HabitDayStatus.DONE }
    val anyProgress: Boolean get() = habits.any { it.count > 0 }
    /** 0..1 share of due habits done, or null when nothing was due. */
    val fraction: Float? get() = if (due == 0) null else done / due.toFloat()
}

data class HabitStats(
    /** Due days so far this month that were done, and how many were due (today counts once it's done). */
    val monthDone: Int,
    val monthDue: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    /** Days with every due habit done this month (All view only). */
    val perfectDays: Int,
)

data class HabitCalendarUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    val month: YearMonth = YearMonth.now(),
    val habits: List<HabitEntity> = emptyList(),
    /** Null shows every habit. */
    val filter: HabitEntity? = null,
    val cells: Map<LocalDate, CalendarDayCell> = emptyMap(),
    val stats: HabitStats = HabitStats(0, 0, 0, 0, 0),
    val selected: CalendarDayCell? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HabitCalendarViewModel @Inject constructor(
    private val repo: HabitRepository,
    private val dates: DateProvider,
) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.from(dates.today()))
    private val filterId = MutableStateFlow<String?>(null)
    private val selectedDate = MutableStateFlow<LocalDate?>(dates.today())

    private val inputs = combine(month, filterId, selectedDate) { m, f, s -> Triple(m, f, s) }

    val state: StateFlow<HabitCalendarUiState> = combine(
        repo.habits,
        repo.countsSince(LocalDate.of(2000, 1, 1)),
        dates.todayFlow(),
        inputs,
    ) { habits, counts, today, (m, fId, sel) ->
        val filter = habits.firstOrNull { it.id == fId }
        val shown = filter?.let(::listOf) ?: habits
        fun cell(date: LocalDate) = CalendarDayCell(
            date,
            shown.map { h ->
                val c = counts[h.id]?.get(date) ?: 0
                HabitDay(h, c, habitDayStatus(h, c, date, today, createdOn(h)))
            },
        )
        val cells = (1..m.lengthOfMonth()).map { m.atDay(it) }.associateWith(::cell)
        val soFar = cells.values.filter { !it.date.isAfter(today) }
        val stats = HabitStats(
            monthDone = soFar.sumOf { it.done },
            monthDue = soFar.sumOf { c -> c.habits.count { it.status == HabitDayStatus.DONE || it.status == HabitDayStatus.PARTIAL || it.status == HabitDayStatus.MISSED } },
            currentStreak = filter?.let { streak(it, counts[it.id].orEmpty(), today) } ?: 0,
            bestStreak = filter?.let { bestStreak(it, counts[it.id].orEmpty(), today) } ?: 0,
            perfectDays = soFar.count { it.due > 0 && it.done == it.due },
        )
        HabitCalendarUiState(
            loading = false,
            today = today,
            month = m,
            habits = habits,
            filter = filter,
            cells = cells,
            stats = stats,
            selected = sel?.let { cells[it] ?: cell(it) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitCalendarUiState())

    private fun createdOn(habit: HabitEntity): LocalDate =
        if (habit.createdAt <= 0) LocalDate.MIN else Instant.ofEpochMilli(habit.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()

    fun shiftMonth(by: Long) {
        month.value = month.value.plusMonths(by)
        // Keep the day panel on a day of the month being shown.
        selectedDate.value = if (month.value == YearMonth.from(dates.today())) dates.today() else null
    }

    fun setFilter(habitId: String?) {
        filterId.value = habitId
    }

    fun select(date: LocalDate) {
        selectedDate.value = if (selectedDate.value == date) null else date
    }

    /** Fill in a missed day, or fix one: ticks a once-a-day habit on or off, adds one to a counted habit. */
    fun tap(day: HabitDay, date: LocalDate) {
        if (date.isAfter(dates.today())) return
        viewModelScope.launch {
            when {
                day.target == 1 -> repo.addToCount(day.habit.id, if (day.count >= 1) -1 else 1, date)
                day.count < day.target -> repo.addToCount(day.habit.id, 1, date)
            }
        }
    }

    fun undoOne(day: HabitDay, date: LocalDate) {
        if (day.count > 0) viewModelScope.launch { repo.addToCount(day.habit.id, -1, date) }
    }
}
