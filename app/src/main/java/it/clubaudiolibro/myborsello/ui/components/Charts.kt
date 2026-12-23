package it.clubaudiolibro.myborsello.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.myborsello.core.BalanceCurve
import it.clubaudiolibro.myborsello.core.Curve
import it.clubaudiolibro.myborsello.core.Format
import it.clubaudiolibro.myborsello.core.Totals
import it.clubaudiolibro.myborsello.ui.theme.Marea
import it.clubaudiolibro.myborsello.ui.theme.Type
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** La comparsa della curva: una volta sola. Compose rispetta "rimuovi animazioni". */
@Composable
private fun reveal(animate: Boolean, onShown: () -> Unit): Float {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) progress.animateTo(1f, tween(400))
        onShown()
    }
    return progress.value
}

private fun linePath(points: List<Offset>, steps: Boolean): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (steps) {
        for (i in 1 until points.size) {
            path.lineTo(points[i].x, points[i - 1].y)
            path.lineTo(points[i].x, points[i].y)
        }
    } else {
        val xs = FloatArray(points.size) { points[it].x }
        val ys = FloatArray(points.size) { points[it].y }
        Curve.monotone(xs, ys).forEach { path.cubicTo(it.c1x, it.c1y, it.c2x, it.c2y, it.x, it.y) }
    }
    return path
}

private fun DrawScope.area(points: List<Offset>, steps: Boolean) {
    if (points.size < 2) return
    val path = linePath(points, steps)
    path.lineTo(points.last().x, size.height)
    path.lineTo(points.first().x, size.height)
    path.close()
    drawPath(path, Marea.surface)
}

private fun DrawScope.stroke(
    points: List<Offset>, color: Color, width: Float, steps: Boolean = false, dash: PathEffect? = null,
) {
    drawPath(
        linePath(points, steps), color,
        style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash),
    )
}

private fun DrawScope.dot(center: Offset) {
    drawCircle(Marea.background, 7.dp.toPx(), center)
    drawCircle(Marea.accent, 7.dp.toPx(), center, style = Stroke(3.dp.toPx()))
}

/** Etichette in basso: si saltano quelle che si sovrapporrebbero. */
private fun DrawScope.labels(measurer: TextMeasurer, items: List<Triple<Float, String, Color>>) {
    val drawn = mutableListOf<ClosedFloatingPointRange<Float>>()
    for ((x, text, color) in items) {
        val layout = measurer.measure(text, Type.caption.copy(color = color), maxLines = 1)
        val w = layout.size.width.toFloat()
        val margin = 24.dp.toPx()
        val left = (x - w / 2).coerceIn(margin, maxOf(margin, size.width - margin - w))
        val range = left - 6.dp.toPx()..left + w + 6.dp.toPx()
        if (drawn.none { it.start < range.endInclusive && range.start < it.endInclusive }) {
            drawText(layout, topLeft = Offset(left, size.height - layout.size.height - 2.dp.toPx()))
            drawn += range
        }
    }
}

private class Scale(values: List<Long>, private val top: Float, private val bottom: Float) {
    private val min = values.minOrNull() ?: 0L
    private val max = values.maxOrNull() ?: 0L
    fun y(value: Long): Float =
        if (max == min) (top + bottom) / 2 else bottom - (value - min).toFloat() / (max - min) * (bottom - top)
}

/** La curva del saldo del mese: piena fino a oggi, tratteggiata per la stima. */
@Composable
fun BalanceChart(
    curve: BalanceCurve,
    month: YearMonth,
    today: LocalDate,
    animate: Boolean,
    onShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by remember(month) { mutableStateOf<LocalDate?>(null) }
    val measurer = rememberTextMeasurer()
    val progress = reveal(animate, onShown)
    val points = (curve.actual + curve.forecast).associate { it.date to it.cents }
    val days = month.lengthOfMonth()

    val description = buildString {
        append("Andamento del saldo di ${Format.month(month, today).lowercase()}. ")
        curve.actual.firstOrNull()?.let { append("All'inizio ${Format.euro(it.cents)}. ") }
        curve.actual.lastOrNull()?.let { append("${if (it.date == today) "Oggi" else "Alla fine"} ${Format.euro(it.cents)}. ") }
        curve.forecast.lastOrNull()?.let { append("Previsto a fine mese ${Format.euro(it.cents)}.") }
    }

    Column(modifier.fillMaxWidth()) {
        val day = selected?.takeIf { it in points }
        Text(
            day?.let { "${Format.date(it)}  ·  ${Format.euro(points.getValue(it))}" + if (it > today) " (previsto)" else "" } ?: " ",
            Modifier.fillMaxWidth().padding(horizontal = Marea.margin),
            style = Type.caption.copy(color = Marea.textDim),
        )
        fun dayAt(x: Float, width: Int): LocalDate? {
            val index = if (days > 1) Math.round(x / width * (days - 1)) else 0
            val wanted = month.atDay(index.coerceIn(0, days - 1) + 1)
            return points.keys.minByOrNull { Math.abs(ChronoUnit.DAYS.between(it, wanted)) }
        }
        Canvas(
            Modifier.fillMaxWidth().height(150.dp)
                .semantics { contentDescription = description }
                .pointerInput(month, points) { detectTapGestures { selected = dayAt(it.x, size.width) } }
                .pointerInput(month, points) {
                    detectHorizontalDragGestures { change, _ -> selected = dayAt(change.position.x, size.width) }
                },
        ) {
            val scale = Scale(points.values.toList(), 14.dp.toPx(), size.height - 30.dp.toPx())
            fun x(date: LocalDate) = (date.dayOfMonth - 1f) / (days - 1) * size.width
            fun at(date: LocalDate, cents: Long) = Offset(x(date), scale.y(cents))
            val actual = curve.actual.map { at(it.date, it.cents) }
            val forecast = curve.forecast.map { at(it.date, it.cents) }

            clipRect(right = size.width * progress) {
                area(actual, false)
                // con un saldo negativo si vede la linea dello zero
                if (points.values.any { it < 0 } && points.values.any { it >= 0 }) {
                    drawLine(Marea.forecast, Offset(0f, scale.y(0)), Offset(size.width, scale.y(0)), 1.dp.toPx())
                }
                stroke(actual, Marea.accent, 3.dp.toPx())
                stroke(
                    forecast, Marea.forecast, 2.dp.toPx(),
                    dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx())),
                )
                selected?.let { s ->
                    points[s]?.let { drawCircle(Marea.text, 4.dp.toPx(), at(s, it)) }
                }
                val now = curve.actual.lastOrNull()?.takeIf { it.date == today }
                if (now != null) {
                    val p = at(now.date, now.cents)
                    drawLine(
                        Marea.accent, Offset(p.x, p.y), Offset(p.x, size.height), 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())),
                    )
                    dot(p)
                } else if (actual.size == 1) {
                    drawCircle(Marea.accent, 3.dp.toPx(), actual[0])
                }
            }
            val end = size.width // dentro buildList "size" è quello della lista
            val items = buildList {
                if (YearMonth.from(today) == month) add(Triple(x(today), "oggi", Marea.text))
                add(Triple(0f, "1", Marea.textDim))
                add(Triple(end, "$days", Marea.textDim))
                add(Triple(x(month.atDay(15)), "15", Marea.textDim))
            }
            labels(measurer, items)
        }
    }
}

/** Valore degli investimenti nel tempo, con il capitale investito a gradini. */
@Composable
fun ValueChart(
    history: List<Pair<LocalDate, Totals>>,
    today: LocalDate,
    animate: Boolean,
    onShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (history.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val progress = reveal(animate, onShown)
    val first = history.first().first
    val last = history.last().first
    val span = ChronoUnit.DAYS.between(first, last).coerceAtLeast(1)
    val description = "Valore degli investimenti dal ${Format.date(first)} al ${Format.date(last)}: " +
        "da ${Format.euro(history.first().second.valueCents)} a ${Format.euro(history.last().second.valueCents)}. " +
        "Capitale investito ${Format.euro(history.last().second.investedCents)}."

    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = description }) {
            val values = history.flatMap { listOf(it.second.valueCents, it.second.investedCents) }
            val scale = Scale(values, 14.dp.toPx(), size.height - 32.dp.toPx())
            val right = size.width - 24.dp.toPx()
            fun x(date: LocalDate) = ChronoUnit.DAYS.between(first, date).toFloat() / span * right
            val value = history.map { Offset(x(it.first), scale.y(it.second.valueCents)) }
            val invested = history.map { Offset(x(it.first), scale.y(it.second.investedCents)) }
            clipRect(right = size.width * progress) {
                area(value, false)
                stroke(
                    invested, Marea.invested, 1.75.dp.toPx(), steps = true,
                    dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())),
                )
                stroke(value, Marea.accent, 3.dp.toPx())
                dot(value.last())
            }
            val items = buildList {
                if (history.size > 1) {
                    add(Triple(value.last().x, if (last == today) "oggi" else Format.shortMonth(last), Marea.text))
                    add(Triple(0f, Format.shortMonth(first), Marea.textDimOnSurface))
                    for (i in 1..2) {
                        val day = first.plusDays(span * i / 3)
                        add(Triple(x(day), Format.shortMonth(day), Marea.textDimOnSurface))
                    }
                } else {
                    add(Triple(0f, "oggi", Marea.text))
                }
            }
            labels(measurer, items)
        }
        Row(Modifier.padding(horizontal = Marea.margin, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(16.dp, 3.dp)) {
                drawLine(Marea.accent, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, StrokeCap.Round)
            }
            Spacer(Modifier.width(7.dp))
            Text("Valore", style = Type.caption.copy(color = Marea.textDimOnSurface))
            Spacer(Modifier.width(18.dp))
            Canvas(Modifier.size(16.dp, 3.dp)) {
                drawLine(
                    Marea.invested, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(),
                    StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())),
                )
            }
            Spacer(Modifier.width(7.dp))
            Text("Investito ${Format.euro(history.last().second.investedCents)}", style = Type.caption.copy(color = Marea.textDimOnSurface))
        }
    }
}

/** La piccola curva di un investimento, solo con almeno 7 valori salvati. */
@Composable
fun Sparkline(values: List<Long>, positive: Boolean, steps: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.size(56.dp, 28.dp)) {
        if (values.size < 7) return@Canvas
        val pad = 2.dp.toPx()
        val scale = Scale(values, pad, size.height - pad)
        val points = values.mapIndexed { i, v ->
            Offset(pad + i.toFloat() / (values.size - 1) * (size.width - 2 * pad), scale.y(v))
        }
        stroke(points, if (positive) Marea.positive else Marea.accent, 2.25.dp.toPx(), steps = steps)
    }
}
