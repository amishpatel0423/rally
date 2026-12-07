package com.rally.tracker.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.rally.tracker.domain.ChartPoint
import com.rally.tracker.domain.formatNumber
import com.rally.tracker.ui.common.shortDateFormat
import com.rally.tracker.ui.theme.Inter
import com.rally.tracker.ui.theme.RallyColors
import com.rally.tracker.ui.theme.RallyType
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Line chart of one value per workout, evenly spaced, with date labels underneath.
 * Shows a friendly hint until there are at least two points.
 */
@Composable
fun TrendChart(
    points: List<ChartPoint>,
    color: Color,
    unitLabel: String,
    modifier: Modifier = Modifier,
    /** Optional second line drawn over the same dates, such as diastolic under systolic. Same length as [points]. */
    secondary: List<ChartPoint> = emptyList(),
    secondaryColor: Color = color,
) {
    if (points.size < 2) {
        Box(modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
            Text(
                if (points.isEmpty()) "No data yet" else "Log this one more time to see a trend",
                style = RallyType.Caption,
            )
        }
        return
    }
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(points, secondary) {
        producer.runTransaction {
            lineModel {
                series(x = points.indices.toList(), y = points.map { it.value })
                if (secondary.isNotEmpty()) series(x = secondary.indices.toList(), y = secondary.map { it.value })
            }
        }
    }
    val minValue = (points + secondary).minOf { it.value }
    val maxValue = (points + secondary).maxOf { it.value }
    val step = niceStep(maxValue - minValue)
    val axisMin = (floor(minValue / step) - 1).coerceAtLeast(0.0) * step
    val axisMax = (ceil(maxValue / step) + 1) * step
    val labelStyle = TextStyle(fontFamily = Inter, fontSize = 11.sp, color = RallyColors.TextSecondaryAccessible)
    val dates = points.map { it.date }
    val chart = rememberCartesianChart(
        rememberLineCartesianLayer(
            lineProvider = LineCartesianLayer.LineProvider.series(
                LineCartesianLayer.rememberLine(
                    fill = remember(color) { LineCartesianLayer.LineFill.single(Fill(color)) },
                    areaFill = remember(color) {
                        LineCartesianLayer.AreaFill.single(
                            Fill(Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), color.copy(alpha = 0f)))),
                            splitY = { axisMin },
                        )
                    },
                    pointProvider = LineCartesianLayer.PointProvider.single(
                        LineCartesianLayer.Point(rememberShapeComponent(Fill(color), CircleShape), size = 7.dp),
                    ),
                    interpolator = LineCartesianLayer.Interpolator.cubic(),
                ),
                *listOfNotNull(
                    if (secondary.isEmpty()) null else LineCartesianLayer.rememberLine(
                        fill = remember(secondaryColor) { LineCartesianLayer.LineFill.single(Fill(secondaryColor)) },
                        pointProvider = LineCartesianLayer.PointProvider.single(
                            LineCartesianLayer.Point(rememberShapeComponent(Fill(secondaryColor), CircleShape), size = 7.dp),
                        ),
                        interpolator = LineCartesianLayer.Interpolator.cubic(),
                    ),
                ).toTypedArray(),
            ),
            rangeProvider = remember(axisMin, axisMax) { CartesianLayerRangeProvider.fixed(minY = axisMin, maxY = axisMax) },
        ),
        startAxis = VerticalAxis.rememberStart(
            line = null,
            tick = null,
            label = rememberAxisLabelComponent(style = labelStyle),
            guideline = rememberAxisGuidelineComponent(fill = Fill(RallyColors.Divider)),
            valueFormatter = remember { CartesianValueFormatter { _, value, _ -> formatNumber(value) } },
            itemPlacer = remember(step) { VerticalAxis.ItemPlacer.step(step = { step }) },
        ),
        bottomAxis = HorizontalAxis.rememberBottom(
            line = rememberAxisGuidelineComponent(fill = Fill(RallyColors.Divider)),
            tick = null,
            guideline = null,
            label = rememberAxisLabelComponent(style = labelStyle),
            valueFormatter = remember(dates) {
                CartesianValueFormatter { _, value, _ -> dates.getOrNull(value.toInt())?.format(shortDateFormat) ?: "" }
            },
            itemPlacer = remember(dates.size) {
                HorizontalAxis.ItemPlacer.aligned(spacing = { (dates.size / 4).coerceAtLeast(1) })
            },
        ),
    )
    val latest = points.last()
    CartesianChartHost(
        chart = chart,
        modelProducer = producer,
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .semantics {
                contentDescription = "Trend chart with ${points.size} workouts, from ${formatNumber(points.first().value)} " +
                    "to ${formatNumber(latest.value)} $unitLabel"
            },
        scrollState = rememberVicoScrollState(scrollEnabled = false),
        zoomState = rememberVicoZoomState(zoomEnabled = false),
    )
}

/** A round axis step (1, 2, 2.5 or 5 × 10ⁿ) giving roughly three intervals across [range]. */
private fun niceStep(range: Double): Double {
    val raw = (range / 3).coerceAtLeast(0.5)
    val magnitude = 10.0.pow(floor(log10(raw)))
    val fraction = raw / magnitude
    val nice = when {
        fraction <= 1 -> 1.0
        fraction <= 2 -> 2.0
        fraction <= 2.5 -> 2.5
        fraction <= 5 -> 5.0
        else -> 10.0
    }
    return nice * magnitude
}
