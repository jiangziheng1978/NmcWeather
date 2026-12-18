package com.jzi5nj.nmcweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hand-drawn weather icons (no image assets), keyed by NMC "img" codes
 * (numeric strings without zero padding). Drawn in a 24x24 unit space.
 * Night variants swap sun -> moon for clear / partly-cloudy.
 */
object WeatherIcons {

    enum class Kind { SUN, PARTLY, CLOUD, RAIN1, RAIN2, RAIN3, SNOW1, SNOW2, SNOW3, SLEET, THUNDER, FOG, DUST }

    private val MAP = mapOf(
        0 to Kind.SUN, 1 to Kind.PARTLY, 2 to Kind.CLOUD, 3 to Kind.RAIN1,
        4 to Kind.THUNDER, 5 to Kind.THUNDER, 6 to Kind.SLEET,
        7 to Kind.RAIN1, 8 to Kind.RAIN2, 9 to Kind.RAIN3, 10 to Kind.RAIN3,
        11 to Kind.RAIN3, 12 to Kind.RAIN3, 13 to Kind.SNOW1, 14 to Kind.SNOW1,
        15 to Kind.SNOW2, 16 to Kind.SNOW3, 17 to Kind.SNOW3, 18 to Kind.FOG,
        19 to Kind.SLEET, 20 to Kind.DUST, 21 to Kind.RAIN2, 22 to Kind.RAIN3,
        23 to Kind.RAIN3, 24 to Kind.RAIN3, 25 to Kind.RAIN3,
        26 to Kind.SNOW1, 27 to Kind.SNOW2, 28 to Kind.SNOW3,
        29 to Kind.DUST, 30 to Kind.DUST, 31 to Kind.DUST, 32 to Kind.FOG,
        49 to Kind.FOG, 53 to Kind.FOG, 54 to Kind.FOG, 55 to Kind.FOG,
        56 to Kind.FOG, 57 to Kind.FOG, 58 to Kind.FOG,
        301 to Kind.RAIN2, 302 to Kind.SNOW2,
    )

    private val LABELS = mapOf(
        0 to "晴", 1 to "多云", 2 to "阴", 3 to "阵雨", 4 to "雷阵雨", 5 to "雷阵雨伴冰雹",
        6 to "雨夹雪", 7 to "小雨", 8 to "中雨", 9 to "大雨", 10 to "暴雨", 11 to "大暴雨",
        12 to "特大暴雨", 13 to "阵雪", 14 to "小雪", 15 to "中雪", 16 to "大雪", 17 to "暴雪",
        18 to "雾", 19 to "冻雨", 20 to "沙尘暴", 21 to "小到中雨", 22 to "中到大雨",
        23 to "大到暴雨", 24 to "暴雨到大暴雨", 25 to "大暴雨到特大暴雨",
        26 to "小到中雪", 27 to "中到大雪", 28 to "大到暴雪", 29 to "浮尘", 30 to "扬沙",
        31 to "强沙尘暴", 32 to "浓雾", 49 to "强浓雾", 53 to "霾", 54 to "中度霾",
        55 to "重度霾", 56 to "严重霾", 57 to "大雾", 58 to "特强浓雾", 301 to "雨", 302 to "雪",
    )

    fun kind(code: String?): Kind? = code?.toIntOrNull()?.let { MAP[it] }

    fun label(code: String?): String? = code?.toIntOrNull()?.let { LABELS[it] }

    private class Palette(val sun: Color, val cloud: Color, val rain: Color, val snow: Color)

    @Composable
    fun Icon(code: String?, night: Boolean, size: Dp, modifier: Modifier = Modifier) {
        val k = kind(code) ?: return
        val dark = isSystemInDarkTheme()
        val pal = if (dark) {
            Palette(Color(0xFFD28E05), Color(0xFF9AA0A6), Color(0xFF64B5F6), Color(0xFF9DC8F7))
        } else {
            Palette(Color(0xFFF2A600), Color(0xFF8A9099), Color(0xFF1E88E5), Color(0xFF519CED))
        }
        val cutout = MaterialTheme.colorScheme.surface
        Canvas(modifier.size(size)) {
            val s = this.size.minDimension / 24f
            scale(s, s) { draw(k, night, pal, cutout) }
        }
    }

    // ---- Drawing (24x24 unit space) ------------------------------------------

    private fun DrawScope.draw(k: Kind, night: Boolean, p: Palette, cutout: Color) {
        val w = 1.8f
        val stroke = Stroke(w, cap = StrokeCap.Round)

        fun cloud(dy: Float, fill: Color?) {
            translate(0f, dy) {
                val path = cloudPath()
                if (fill != null) drawPath(path, fill)
                drawPath(path, p.cloud, style = stroke)
            }
        }

        fun sun(cx: Float, cy: Float, r: Float, rays: Boolean) {
            drawCircle(p.sun, r, Offset(cx, cy), style = stroke)
            if (rays) {
                for (i in 0 until 8) {
                    val a = Math.PI / 4 * i
                    val dx = cos(a).toFloat()
                    val dy = sin(a).toFloat()
                    drawLine(
                        p.sun,
                        Offset(cx + dx * (r + 2f), cy + dy * (r + 2f)),
                        Offset(cx + dx * (r + 4f), cy + dy * (r + 4f)),
                        strokeWidth = w,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        fun moon(cx: Float, cy: Float, r: Float) {
            drawCircle(p.sun, r, Offset(cx, cy))
            drawCircle(cutout, r * 0.82f, Offset(cx + r * 0.42f, cy - r * 0.42f))
        }

        fun drops(xs: List<Triple<Float, Float, Float>>) {
            for ((x, y1, y2) in xs) {
                drawLine(p.rain, Offset(x, y1), Offset(x, y2), strokeWidth = w, cap = StrokeCap.Round)
            }
        }

        fun flakes(xs: List<Pair<Float, Float>>) {
            for ((x, y) in xs) drawCircle(p.snow, 1.1f, Offset(x, y))
        }

        when (k) {
            Kind.SUN -> if (night) moon(12f, 12f, 8f) else sun(12f, 12f, 4.5f, true)
            Kind.PARTLY -> {
                if (night) moon(8f, 7f, 4f) else sun(8f, 8f, 3.2f, false).also {
                    // four short rays on the exposed side
                    drawLine(p.sun, Offset(8f, 1.8f), Offset(8f, 3.4f), strokeWidth = 1.6f, cap = StrokeCap.Round)
                    drawLine(p.sun, Offset(1.8f, 8f), Offset(3.4f, 8f), strokeWidth = 1.6f, cap = StrokeCap.Round)
                    drawLine(p.sun, Offset(3.6f, 3.6f), Offset(4.7f, 4.7f), strokeWidth = 1.6f, cap = StrokeCap.Round)
                    drawLine(p.sun, Offset(12.4f, 3.6f), Offset(11.3f, 4.7f), strokeWidth = 1.6f, cap = StrokeCap.Round)
                }
                translate(2.5f, 3f) { scale(0.88f, 0.88f) { cloud(0f, cutout) } }
            }
            Kind.CLOUD -> cloud(0f, null)
            Kind.RAIN1 -> { cloud(-3.5f, null); drops(listOf(Triple(9f, 18f, 20.5f), Triple(15f, 18f, 20.5f))) }
            Kind.RAIN2 -> { cloud(-3.5f, null); drops(listOf(Triple(8f, 18f, 20.5f), Triple(12f, 19f, 21.5f), Triple(16f, 18f, 20.5f))) }
            Kind.RAIN3 -> {
                cloud(-3.5f, null)
                drops(listOf(Triple(7f, 17.5f, 20.5f), Triple(11f, 18.5f, 21.5f), Triple(15f, 17.5f, 20.5f), Triple(19f, 16.5f, 19.5f)))
            }
            Kind.SNOW1 -> { cloud(-3.5f, null); flakes(listOf(9f to 19f, 15f to 19f)) }
            Kind.SNOW2 -> { cloud(-3.5f, null); flakes(listOf(8f to 19f, 12f to 20.5f, 16f to 19f)) }
            Kind.SNOW3 -> {
                cloud(-3.5f, null)
                flakes(listOf(7.5f to 18.5f, 12f to 18.5f, 16.5f to 18.5f, 9.75f to 21.5f, 14.25f to 21.5f))
            }
            Kind.SLEET -> {
                cloud(-3.5f, null)
                drops(listOf(Triple(9f, 18f, 20.5f)))
                flakes(listOf(15f to 19f))
            }
            Kind.THUNDER -> {
                cloud(-3.5f, null)
                val bolt = Path().apply {
                    moveTo(13f, 13f); lineTo(9f, 19f); lineTo(12f, 19f)
                    lineTo(11f, 23f); lineTo(15f, 17f); lineTo(12f, 17f); close()
                }
                drawPath(bolt, p.sun)
            }
            Kind.FOG -> {
                cloud(-3.5f, null)
                drawLine(p.cloud, Offset(5f, 19f), Offset(19f, 19f), strokeWidth = w, cap = StrokeCap.Round)
                drawLine(p.cloud, Offset(7f, 22f), Offset(17f, 22f), strokeWidth = w, cap = StrokeCap.Round)
            }
            Kind.DUST -> {
                drawLine(p.sun, Offset(3f, 8f), Offset(12.5f, 8f), strokeWidth = w, cap = StrokeCap.Round)
                drawArc(p.sun, -90f, 180f, false, Offset(10f, 5.5f), Size(5f, 5f), style = stroke)
                drawLine(p.sun, Offset(3f, 12f), Offset(16.5f, 12f), strokeWidth = w, cap = StrokeCap.Round)
                drawArc(p.sun, 90f, 180f, false, Offset(14f, 9.5f), Size(5f, 5f), style = stroke)
                drawLine(p.sun, Offset(3f, 16f), Offset(10.5f, 16f), strokeWidth = w, cap = StrokeCap.Round)
            }
        }
    }

    private fun cloudPath(): Path = Path().apply {
        moveTo(6.5f, 19f)
        cubicTo(4f, 19f, 2.5f, 17f, 2.5f, 14.8f)
        cubicTo(2.5f, 12.8f, 4f, 11.2f, 6f, 10.9f)
        cubicTo(6.6f, 8f, 9f, 6f, 12f, 6f)
        cubicTo(15.2f, 6f, 17.8f, 8.3f, 18.3f, 11.2f)
        cubicTo(20.2f, 11.6f, 21.5f, 13.2f, 21.5f, 15.2f)
        cubicTo(21.5f, 17.3f, 19.8f, 19f, 17.7f, 19f)
        close()
    }
}