package com.boltadvantage.boltweather.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.boltadvantage.boltweather.data.Forecast
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

val Navy = Color(0xFF172030)
val NavyDeep = Color(0xFF101826)
val Accent = Color(0xFF7CC4FF)
val Card = Color.White.copy(alpha = 0.10f)
val Dim = Color.White.copy(alpha = 0.68f)
val RainBlue = Color(0xFF8CCBFF)

fun deg(t: Double) = "${t.roundToInt()}°"

fun compass(d: Int) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((d % 360) + 360) % 360 * 8 + 180) / 360 % 8]

fun Forecast.zoneId(): ZoneId = runCatching { ZoneId.of(zone) }.getOrDefault(ZoneId.systemDefault())
fun Forecast.speed(v: Double) = "${v.roundToInt()} ${if (metric) "km/h" else "mph"}"
fun Forecast.amount(v: Double) = if (metric) String.format(Locale.US, "%.1f mm", v) else String.format(Locale.US, "%.2f in", v)
fun Forecast.pressure(hpa: Double) = if (metric) "${hpa.roundToInt()} hPa" else String.format(Locale.US, "%.2f inHg", hpa * 0.02953)
fun Forecast.distance(v: Double) = "${if (v >= 10) v.roundToInt().toString() else String.format(Locale.US, "%.1f", v)} ${if (metric) "km" else "mi"}"

private val HOUR = DateTimeFormatter.ofPattern("h a", Locale.US)
private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val DOW = DateTimeFormatter.ofPattern("EEE", Locale.US)
private val DOW_FULL = DateTimeFormatter.ofPattern("EEEE", Locale.US)
private val DATE = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val STAMP = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US)

private fun at(epoch: Long, zone: ZoneId) = Instant.ofEpochSecond(epoch).atZone(zone)
fun hourLabel(epoch: Long, zone: ZoneId): String = at(epoch, zone).format(HOUR)
fun timeLabel(epoch: Long, zone: ZoneId): String = at(epoch, zone).format(TIME)
fun dowLabel(epoch: Long, zone: ZoneId): String = at(epoch, zone).format(DOW)
fun dowFullLabel(epoch: Long, zone: ZoneId): String = at(epoch, zone).format(DOW_FULL)
fun dateLabel(epoch: Long, zone: ZoneId): String = at(epoch, zone).format(DATE)
fun stampLabel(epoch: Long, zone: ZoneId): String = at(epoch, zone).format(STAMP)

fun uvLabel(uv: Double) = "${uv.roundToInt()} " + when {
    uv < 3 -> "Low"
    uv < 6 -> "Moderate"
    uv < 8 -> "High"
    uv < 11 -> "Very high"
    else -> "Extreme"
}

/** Sky-coloured backdrop for the whole app. */
fun backdrop(f: Forecast?): Brush {
    val c = f?.current
    val colors = when {
        c == null -> listOf(Navy, NavyDeep)
        !c.isDay -> listOf(Color(0xFF1B2740), Color(0xFF0C121E))
        c.code <= 1 -> listOf(Color(0xFF2E86D6), Color(0xFF1A4F8F))
        c.code == 2 -> listOf(Color(0xFF3D7DB8), Color(0xFF244B77))
        else -> listOf(Color(0xFF50617A), Color(0xFF28323F))
    }
    return Brush.verticalGradient(colors)
}

fun alertColor(event: String) = when {
    event.endsWith("Warning") -> Color(0xFFC62828)
    event.endsWith("Watch") -> Color(0xFFE65100)
    else -> Color(0xFF8D6E00)
}
