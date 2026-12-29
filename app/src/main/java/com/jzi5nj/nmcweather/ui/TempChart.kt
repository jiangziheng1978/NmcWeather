package com.jzi5nj.nmcweather.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.jzi5nj.nmcweather.data.DayForecast
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private data class TempPoint(val date: String, val day: Double?, val night: Double?)

private fun fmtTemp(v: Double?): String =
    if (v == null) "--" else if (v % 1 == 0.0) "${v.toInt()}°" else "%.1f°".format(v)

private fun nearestIndex(n: Int, px: Float, width: Float): Int {
    val l = 34f
    val r = 16f
    val band = (width - l - r) / maxOf(n - 1, 1)
    return ((px - l) / band).roundToInt().coerceIn(0, n - 1)
}

/**
 * 7-day temperature curve: day-high and night-low as two smoothed lines.
 * Tap / horizontal drag moves a crosshair readout; the forecast list above
 * doubles as the table view for every plotted value. Axis text is drawn with
 * the native canvas paint (no text-measurer dependency).
 */
@Composable
fun TempChartCard(forecast: List<DayForecast>) {
    val days = remember(forecast) {
        forecast.map { d ->
            TempPoint(
                d.date,
                d.dayTemp.toDoubleOrNull()?.takeIf { it != 9999.0 },
                d.nightTemp.toDoubleOrNull()?.takeIf { it != 9999.0 },
            )
        }
    }
    val vals = days.flatMap { listOfNotNull(it.day, it.night) }
    if (vals.isEmpty()) return

    val dark = isSystemInDarkTheme()
    val dayC = if (dark) Color(0xFFE76624) else Color(0xFFF47230)
    val nightC = if (dark) Color(0xFF338CED) else Color(0xFF257DE0)
    val gridC = MaterialTheme.colorScheme.outlineVariant
    val tickC = MaterialTheme.colorScheme.onSurfaceVariant
    val inkC = MaterialTheme.colorScheme.onSurface
    val surfaceC = MaterialTheme.colorScheme.surface
    val paint = remember { Paint().apply { isAntiAlias = true } }
    var sel by remember(forecast) { mutableStateOf(-1) }

    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(20.dp)) {
            Text("7天温度曲线", style = MaterialTheme.typography.titleMedium)
            Text(
                "白天最高 / 夜间最低 · °C · 点按或拖动查看",
                style = MaterialTheme.typography.bodySmall,
                color = tickC,
            )
            Row(
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 14.dp, height = 2.dp).background(dayC))
                    Text("白天", style = MaterialTheme.typography.bodySmall, color = tickC)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 14.dp, height = 2.dp).background(nightC))
                    Text("夜间", style = MaterialTheme.typography.bodySmall, color = tickC)
                }
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .pointerInput(days) {
                        detectTapGestures { sel = nearestIndex(days.size, it.x, size.width.toFloat()) }
                    }
                    .pointerInput(days) {
                        detectHorizontalDragGestures { change, _ ->
                            sel = nearestIndex(days.size, change.position.x, size.width.toFloat())
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val l = 34f
                val r = 16f
                val t = 18f
                val b = 36f
                val lo = floor((vals.min() - 1) / 2).toInt() * 2
                val hi = ceil((vals.max() + 1) / 2).toInt() * 2
                fun y(v: Double): Float = t + (hi - v).toFloat() / (hi - lo) * (h - t - b)
                fun x(i: Int): Float = l + i * (w - l - r) / maxOf(days.size - 1, 1)
                val tickPx = with(density) { 10.dp.toPx() }
                val endPx = with(density) { 11.dp.toPx() }
                fun label(text: String, cx: Float, baseline: Float, color: Color, px: Float, align: Paint.Align) {
                    paint.color = color.toArgb()
                    paint.textSize = px
                    paint.textAlign = align
                    drawIntoCanvas { it.nativeCanvas.drawText(text, cx, baseline, paint) }
                }

                val step = listOf(1, 2, 5, 10, 20).firstOrNull { (hi - lo) / it <= 5 } ?: 20
                var tick = floor(lo.toDouble() / step).toInt() * step
                while (tick <= hi) {
                    drawLine(gridC, Offset(l, y(tick.toDouble())), Offset(w - r, y(tick.toDouble())), 1f)
                    label("$tick", l - 6f, y(tick.toDouble()) + tickPx / 3, tickC, tickPx, Paint.Align.RIGHT)
                    tick += step
                }

                // Smoothed line per series, split at missing values (Catmull-Rom).
                fun linePath(key: (TempPoint) -> Double?): Path {
                    val path = Path()
                    var run = mutableListOf<Offset>()
                    fun flush() {
                        if (run.size > 1) {
                            path.moveTo(run[0].x, run[0].y)
                            for (i in 0 until run.size - 1) {
                                val p0 = run[maxOf(i - 1, 0)]
                                val p1 = run[i]
                                val p2 = run[i + 1]
                                val p3 = run[minOf(i + 2, run.size - 1)]
                                path.cubicTo(
                                    p1.x + (p2.x - p0.x) / 6, p1.y + (p2.y - p0.y) / 6,
                                    p2.x - (p3.x - p1.x) / 6, p2.y - (p3.y - p1.y) / 6,
                                    p2.x, p2.y,
                                )
                            }
                        }
                        run = mutableListOf()
                    }
                    days.forEachIndexed { i, d ->
                        val v = key(d)
                        if (v == null) flush() else run.add(Offset(x(i), y(v)))
                    }
                    flush()
                    return path
                }
                drawPath(linePath { it.night }, nightC, style = Stroke(2f, cap = StrokeCap.Round))
                drawPath(linePath { it.day }, dayC, style = Stroke(2f, cap = StrokeCap.Round))

                // Markers with a 2px surface ring; end value labels only.
                val series = listOf<Pair<(TempPoint) -> Double?, Color>>(
                    { d: TempPoint -> d.night } to nightC,
                    { d: TempPoint -> d.day } to dayC,
                )
                series.forEachIndexed { si, (key, color) ->
                    var last = -1
                    days.forEachIndexed { i, d ->
                        val v = key(d) ?: return@forEachIndexed
                        last = i
                        drawCircle(surfaceC, 6f, Offset(x(i), y(v)))
                        drawCircle(color, 4f, Offset(x(i), y(v)))
                    }
                    if (last >= 0) {
                        val v = key(days[last])!!
                        val dy = if (si == 1) -10f else 16f
                        label(fmtTemp(v), x(last), y(v) + dy + endPx / 3, inkC, endPx, Paint.Align.CENTER)
                    }
                }

                days.forEachIndexed { i, d ->
                    label(dateLabel(d.date), x(i), h - 14f, tickC, tickPx, Paint.Align.CENTER)
                }

                if (sel >= 0) {
                    drawLine(tickC, Offset(x(sel), t), Offset(x(sel), h - b), 1f)
                }
            }
            Text(
                if (sel >= 0) {
                    val d = days[sel]
                    "${dateLabel(d.date)}  白天 ${fmtTemp(d.day)}  夜间 ${fmtTemp(d.night)}"
                } else {
                    "点按或拖动曲线查看每日温度"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (sel >= 0) inkC else tickC,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}