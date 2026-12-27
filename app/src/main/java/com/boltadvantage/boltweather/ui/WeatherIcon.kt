package com.boltadvantage.boltweather.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

private val Sun = Color(0xFFFFC83D)
private val Moon = Color(0xFFDCE3F5)
private val CloudLight = Color(0xFFE9EEF5)
private val CloudDark = Color(0xFFA9B4C4)
private val Rain = Color(0xFF63B8FF)
private val Snow = Color(0xFFFFFFFF)
private val Bolt = Color(0xFFFFD54A)

/** What to draw for a WMO weather code. */
private enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SLEET, SNOW, STORM }

private fun sky(code: Int) = when (code) {
    0, 1 -> Sky.CLEAR
    2 -> Sky.PARTLY
    3 -> Sky.CLOUDY
    45, 48 -> Sky.FOG
    51, 53, 55 -> Sky.DRIZZLE
    56, 57, 66, 67 -> Sky.SLEET
    61, 63, 65, 80, 81, 82 -> Sky.RAIN
    71, 73, 75, 77, 85, 86 -> Sky.SNOW
    95, 96, 99 -> Sky.STORM
    else -> Sky.CLOUDY
}

fun describe(code: Int): String = when (code) {
    0 -> "Clear"
    1 -> "Mostly clear"
    2 -> "Partly cloudy"
    3 -> "Cloudy"
    45, 48 -> "Fog"
    51 -> "Light drizzle"
    53, 55 -> "Drizzle"
    56, 57 -> "Freezing drizzle"
    61 -> "Light rain"
    63 -> "Rain"
    65 -> "Heavy rain"
    66, 67 -> "Freezing rain"
    71 -> "Light snow"
    73 -> "Snow"
    75 -> "Heavy snow"
    77 -> "Snow grains"
    80 -> "Light showers"
    81 -> "Showers"
    82 -> "Heavy showers"
    85, 86 -> "Snow showers"
    95 -> "Thunderstorms"
    96, 99 -> "Thunderstorms with hail"
    else -> "—"
}

@Composable
fun WeatherIcon(code: Int, isDay: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawWeather(code, isDay) }
}

/** The same icon as a bitmap, for places Compose can't draw (the home screen widget). */
fun weatherBitmap(code: Int, isDay: Boolean, px: Int): Bitmap {
    val image = ImageBitmap(px, px)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(px.toFloat(), px.toFloat())) {
        drawWeather(code, isDay)
    }
    return image.asAndroidBitmap()
}

private fun DrawScope.drawWeather(code: Int, isDay: Boolean) {
    run {
        val s = this.size.minDimension
        when (sky(code)) {
            Sky.CLEAR -> if (isDay) sun(s * 0.5f, s * 0.5f, s * 0.23f) else moon(s * 0.5f, s * 0.5f, s * 0.3f)
            Sky.PARTLY -> {
                if (isDay) sun(s * 0.66f, s * 0.34f, s * 0.17f) else moon(s * 0.68f, s * 0.32f, s * 0.2f)
                cloud(s * 0.08f, s * 0.4f, s * 0.72f, CloudLight)
            }
            Sky.CLOUDY -> {
                cloud(s * 0.34f, s * 0.2f, s * 0.56f, CloudDark)
                cloud(s * 0.08f, s * 0.34f, s * 0.76f, CloudLight)
            }
            Sky.FOG -> {
                cloud(s * 0.14f, s * 0.14f, s * 0.72f, CloudLight)
                for (i in 0..1) {
                    val y = s * (0.72f + i * 0.14f)
                    drawLine(CloudDark, Offset(s * 0.16f, y), Offset(s * 0.84f, y), s * 0.06f, StrokeCap.Round)
                }
            }
            Sky.DRIZZLE -> { cloud(s * 0.12f, s * 0.14f, s * 0.76f, CloudLight); drops(s, 2, Rain) }
            Sky.RAIN -> { cloud(s * 0.12f, s * 0.14f, s * 0.76f, CloudDark); drops(s, 3, Rain) }
            Sky.SLEET -> { cloud(s * 0.12f, s * 0.14f, s * 0.76f, CloudDark); drops(s, 2, Rain); flakes(s, floatArrayOf(0.7f)) }
            Sky.SNOW -> { cloud(s * 0.12f, s * 0.14f, s * 0.76f, CloudLight); flakes(s, floatArrayOf(0.3f, 0.5f, 0.7f)) }
            Sky.STORM -> {
                cloud(s * 0.12f, s * 0.12f, s * 0.76f, CloudDark)
                val p = Path().apply {
                    moveTo(s * 0.54f, s * 0.56f); lineTo(s * 0.38f, s * 0.78f); lineTo(s * 0.49f, s * 0.78f)
                    lineTo(s * 0.43f, s * 0.97f); lineTo(s * 0.64f, s * 0.71f); lineTo(s * 0.52f, s * 0.71f); close()
                }
                drawPath(p, Bolt)
            }
        }
    }
}

private fun DrawScope.sun(cx: Float, cy: Float, r: Float) {
    drawCircle(Sun, r, Offset(cx, cy))
    for (i in 0 until 8) {
        val a = Math.toRadians(i * 45.0)
        val c = cos(a).toFloat(); val sn = sin(a).toFloat()
        drawLine(Sun, Offset(cx + c * r * 1.35f, cy + sn * r * 1.35f), Offset(cx + c * r * 1.8f, cy + sn * r * 1.8f), r * 0.26f, StrokeCap.Round)
    }
}

private fun DrawScope.moon(cx: Float, cy: Float, r: Float) {
    val full = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(cx, cy), r)) }
    val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(cx + r * 0.45f, cy - r * 0.3f), r * 0.85f)) }
    drawPath(Path.combine(PathOperation.Difference, full, bite), Moon)
}

/** A cloud whose bounding box starts at (x, y) and is [w] wide and about 0.62 × w tall. */
private fun DrawScope.cloud(x: Float, y: Float, w: Float, color: Color) {
    val h = w * 0.62f
    drawRoundRect(color, Offset(x, y + h * 0.45f), Size(w, h * 0.55f), CornerRadius(h * 0.275f))
    drawCircle(color, w * 0.2f, Offset(x + w * 0.3f, y + h * 0.5f))
    drawCircle(color, w * 0.27f, Offset(x + w * 0.58f, y + h * 0.44f))
}

private fun DrawScope.drops(s: Float, n: Int, color: Color) {
    val xs = if (n == 2) floatArrayOf(0.4f, 0.6f) else floatArrayOf(0.32f, 0.5f, 0.68f)
    for (fx in xs) drawLine(color, Offset(s * (fx + 0.04f), s * 0.7f), Offset(s * (fx - 0.04f), s * 0.9f), s * 0.065f, StrokeCap.Round)
}

private fun DrawScope.flakes(s: Float, xs: FloatArray) {
    for ((i, fx) in xs.withIndex()) drawCircle(Snow, s * 0.05f, Offset(s * fx, s * (if (i % 2 == 0) 0.76f else 0.88f)))
}
