package com.rally.tracker.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rally.tracker.MainActivity
import com.rally.tracker.MainViewModel
import com.rally.tracker.R
import com.rally.tracker.data.DateProvider
import com.rally.tracker.data.repo.MetricsRepository
import com.rally.tracker.ui.theme.Accent
import com.rally.tracker.ui.theme.RallyColors
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.format.TextStyle as JavaTextStyle

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun loader(): WidgetDataLoader
    fun metrics(): MetricsRepository
    fun dates(): DateProvider
}

private val SMALL = DpSize(120.dp, 120.dp)
private val WIDE = DpSize(250.dp, 120.dp)
private val TALL = DpSize(250.dp, 260.dp)

/**
 * "Today" home-screen widget. Its layout follows its size:
 * small shows what's up next, wide adds the exercise list, tall adds this week's strip.
 */
class RallyWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, WIDE, TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val loader = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).loader()
        val initial = loader.load()
        provideContent {
            // Collect inside the session so saves made while it is alive show up immediately.
            val state by loader.observe().collectAsState(initial)
            TodayWidgetContent(context, state)
        }
    }

    companion object {
        suspend fun refresh(context: Context) {
            RallyWidget().updateAll(context)
            RallyCalendarWidget().updateAll(context)
        }
    }
}

class RallyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RallyWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshScheduler.scheduleMidnightRefresh(context)
    }
}

/** Month calendar of workouts, coloured by session. */
class RallyCalendarWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val loader = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).loader()
        val initial = loader.load()
        provideContent {
            val state by loader.observe().collectAsState(initial)
            CalendarWidgetContent(context, state)
        }
    }
}

class RallyCalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RallyCalendarWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshScheduler.scheduleMidnightRefresh(context)
    }
}

private fun color(c: Color) = ColorProvider(c)

private fun openAppIntent(context: Context, exerciseId: String? = null): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (exerciseId != null) {
            action = Intent.ACTION_VIEW
            data = "${MainViewModel.DEEP_LINK_SCHEME}://log/$exerciseId".toUri()
        }
    }

@Composable
private fun TodayWidgetContent(context: Context, state: WidgetState) {
    val accent = state.colorToken?.let { Accent.fromToken(it) } ?: Accent.Mint
    val size = LocalSize.current
    val compact = size.width < WIDE.width
    val tall = size.height >= TALL.height
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(RallyColors.Surface),
    ) {
        Header(context, state, accent, compact)
        if (tall) {
            WeekStrip(state.week, GlanceModifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
        if (state.isRestDay) {
            if (compact) {
                CompactMessage("Rest day", state.nextTraining ?: "Physio ${state.physio.count { it.second }}/${state.physio.size}", context)
            } else {
                PhysioList(state)
            }
            return@Column
        }
        val upNext = state.upNext
        if (compact) {
            if (upNext != null) {
                UpNextBlock(context, upNext, accent, compact = true)
            } else {
                CompactMessage("All done", "Nice work today", context)
            }
            return@Column
        }
        if (upNext != null) UpNextBlock(context, upNext, accent, compact = false)
        LazyColumn(GlanceModifier.fillMaxSize().padding(vertical = 2.dp)) {
            items(state.exercises.filter { it.id != state.upNextId }, itemId = { it.id.hashCode().toLong() }) { exercise ->
                WidgetRow(
                    title = exercise.name,
                    subtitle = null,
                    trailing = exercise.trailing,
                    trailingColor = accent.ink,
                    icon = when {
                        exercise.done -> R.drawable.ic_widget_check
                        exercise.skipped -> R.drawable.ic_widget_skip
                        else -> R.drawable.ic_widget_circle
                    },
                    modifier = GlanceModifier.clickable(actionStartActivity(openAppIntent(context, exercise.id))),
                )
            }
        }
    }
}

@Composable
private fun Header(context: Context, state: WidgetState, accent: Accent, compact: Boolean) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(accent.color)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clickable(actionStartActivity(openAppIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (compact) state.sessionName ?: "Rest day" else state.header,
            maxLines = 1,
            style = TextStyle(color = color(accent.onColor), fontSize = 15.sp, fontWeight = FontWeight.Bold),
            modifier = GlanceModifier.defaultWeight(),
        )
        if (!state.isRestDay) {
            Text(
                "${state.doneCount}/${state.exercises.size}",
                style = TextStyle(color = color(accent.onColor), fontSize = 13.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}

@Composable
private fun UpNextBlock(context: Context, exercise: WidgetExercise, accent: Accent, compact: Boolean) {
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clickable(actionStartActivity(openAppIntent(context, exercise.id))),
    ) {
        Column(
            GlanceModifier.fillMaxWidth().cornerRadius(14.dp).background(accent.tint).padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text("UP NEXT", style = TextStyle(color = color(accent.ink), fontSize = 11.sp, fontWeight = FontWeight.Bold))
            Text(
                exercise.name,
                maxLines = if (compact) 2 else 1,
                style = TextStyle(color = color(RallyColors.TextPrimary), fontSize = 15.sp, fontWeight = FontWeight.Bold),
            )
            Text(exercise.trailing, maxLines = 1, style = TextStyle(color = color(accent.ink), fontSize = 13.sp, fontWeight = FontWeight.Medium))
        }
    }
}

@Composable
private fun CompactMessage(title: String, subtitle: String, context: Context) {
    Column(
        GlanceModifier.fillMaxSize().padding(14.dp).clickable(actionStartActivity(openAppIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = TextStyle(color = color(RallyColors.TextPrimary), fontSize = 15.sp, fontWeight = FontWeight.Bold))
        Text(subtitle, maxLines = 2, style = TextStyle(color = color(RallyColors.TextSecondaryAccessible), fontSize = 12.sp))
    }
}

@Composable
private fun PhysioList(state: WidgetState) {
    LazyColumn(GlanceModifier.fillMaxSize().padding(vertical = 4.dp)) {
        items(state.physio, itemId = { it.first.key.hashCode().toLong() }) { (item, done) ->
            WidgetRow(
                title = item.title,
                subtitle = item.detail,
                trailing = null,
                icon = if (done) R.drawable.ic_widget_check else R.drawable.ic_widget_circle,
                modifier = GlanceModifier.clickable(
                    actionRunCallback<TogglePhysioAction>(actionParametersOf(TogglePhysioAction.KEY to item.key)),
                ),
            )
        }
    }
}

/** Monday to Sunday: solid dot = trained, faint dot = planned, bold letter = today. */
@Composable
private fun WeekStrip(week: List<WidgetDay>, modifier: GlanceModifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        week.forEach { day ->
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    day.date.dayOfWeek.getDisplayName(JavaTextStyle.NARROW, androidx.glance.LocalContext.current.resources.configuration.locales[0]),
                    style = TextStyle(
                        color = color(if (day.isToday) RallyColors.TextPrimary else RallyColors.TextSecondaryAccessible),
                        fontSize = 11.sp,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    ),
                )
                Spacer(GlanceModifier.height(3.dp))
                DayDot(day, 20.dp)
            }
        }
    }
}

@Composable
private fun DayDot(day: WidgetDay, size: androidx.compose.ui.unit.Dp) {
    val fill = when {
        day.trainedToken != null -> Accent.fromToken(day.trainedToken).color
        day.plannedToken != null && !day.isPast -> Accent.fromToken(day.plannedToken).tint
        else -> RallyColors.Background
    }
    Box(GlanceModifier.size(size).cornerRadius(size / 2).background(fill)) {}
}

@Composable
private fun CalendarWidgetContent(context: Context, state: WidgetState) {
    val month = state.month
    val first = month.firstOrNull()?.date ?: return
    val leading = first.dayOfWeek.value - 1 // Monday-first grid
    val cells: List<WidgetDay?> = List(leading) { null } + month
    val weeks = cells.chunked(7).map { it + List(7 - it.size) { null } }
    Column(
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(RallyColors.Surface)
            .padding(12.dp)
            .clickable(actionStartActivity(openAppIntent(context))),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                first.month.getDisplayName(JavaTextStyle.FULL, androidx.glance.LocalContext.current.resources.configuration.locales[0]),
                style = TextStyle(color = color(RallyColors.TextPrimary), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                "${state.monthWorkouts} ${if (state.monthWorkouts == 1) "workout" else "workouts"} · ${state.weekWorkouts} this week",
                maxLines = 1,
                style = TextStyle(color = color(RallyColors.TextSecondaryAccessible), fontSize = 12.sp),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            java.time.DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(JavaTextStyle.NARROW, androidx.glance.LocalContext.current.resources.configuration.locales[0]),
                    style = TextStyle(color = color(RallyColors.TextSecondaryAccessible), fontSize = 11.sp, textAlign = TextAlign.Center),
                    modifier = GlanceModifier.defaultWeight(),
                )
            }
        }
        // Glance containers hold at most 10 children, so the weeks get their own column (up to 6 rows).
        Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
            weeks.forEach { week ->
                Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    week.forEach { day ->
                        Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                            if (day != null) CalendarCell(day)
                        }
                    }
                }
            }
        }
        state.nextTraining?.let {
            Text(
                it,
                maxLines = 1,
                style = TextStyle(color = color(RallyColors.TextSecondaryAccessible), fontSize = 12.sp),
                modifier = GlanceModifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun CalendarCell(day: WidgetDay) {
    val trained = day.trainedToken?.let { Accent.fromToken(it) }
    val planned = day.plannedToken?.takeIf { trained == null && !day.isPast }?.let { Accent.fromToken(it) }
    val background = trained?.color ?: planned?.tint ?: if (day.isToday) RallyColors.Divider else RallyColors.Surface
    val textColor = trained?.onColor ?: if (day.isToday) RallyColors.TextPrimary else RallyColors.TextSecondaryAccessible
    Box(GlanceModifier.size(26.dp).cornerRadius(13.dp).background(background), contentAlignment = Alignment.Center) {
        Text(
            day.date.dayOfMonth.toString(),
            style = TextStyle(
                color = color(textColor),
                fontSize = 11.sp,
                fontWeight = if (trained != null || day.isToday) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
private fun WidgetRow(
    title: String,
    subtitle: String?,
    trailing: String?,
    icon: Int,
    modifier: GlanceModifier,
    trailingColor: Color = RallyColors.TextSecondaryAccessible,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            modifier = GlanceModifier.size(20.dp),
        )
        Spacer(GlanceModifier.width(10.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(title, maxLines = 1, style = TextStyle(color = color(RallyColors.TextPrimary), fontSize = 14.sp, fontWeight = FontWeight.Medium))
            if (subtitle != null) {
                Spacer(GlanceModifier.height(1.dp))
                Text(subtitle, maxLines = 1, style = TextStyle(color = color(RallyColors.TextSecondaryAccessible), fontSize = 12.sp))
            }
        }
        if (trailing != null) {
            Spacer(GlanceModifier.width(8.dp))
            Text(trailing, maxLines = 1, style = TextStyle(color = color(trailingColor), fontSize = 13.sp, fontWeight = FontWeight.Medium))
        }
    }
}

/** Ticks a physio item straight from the widget on rest days. */
class TogglePhysioAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val key = parameters[KEY] ?: return
        val entryPoint = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val today = entryPoint.dates().today()
        val current = entryPoint.metrics().physio(today).first()
        entryPoint.metrics().setPhysio(today, key, current[key] != true)
        RallyWidget.refresh(context)
    }

    companion object {
        val KEY = ActionParameters.Key<String>("physio_key")
    }
}
