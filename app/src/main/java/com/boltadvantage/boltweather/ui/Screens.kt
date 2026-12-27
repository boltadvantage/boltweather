package com.boltadvantage.boltweather.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boltadvantage.boltweather.data.Day
import com.boltadvantage.boltweather.data.Forecast
import com.boltadvantage.boltweather.data.Hour
import com.boltadvantage.boltweather.data.WxAlert

private val CardShape = RoundedCornerShape(16.dp)
private val Pad = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(CardShape).background(Card)) { content() }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text.uppercase(), color = Dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
fun Pop(pop: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val tint = if (pop >= 20) RainBlue else Color.White.copy(alpha = 0.35f)
        Icon(Icons.Filled.WaterDrop, null, tint = tint, modifier = Modifier.size(13.dp))
        Text("$pop%", color = tint, fontSize = 13.sp, modifier = Modifier.padding(start = 2.dp))
    }
}

// ---------------------------------------------------------------- Now

@Composable
fun NowScreen(f: Forecast, alerts: List<WxAlert>, onAlerts: () -> Unit, onHourly: () -> Unit) {
    val zone = f.zoneId()
    val c = f.current
    val today = f.days.firstOrNull()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = Pad) {
        items(alerts.take(3), key = { it.id }) { a ->
            Row(
                Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(CardShape).background(alertColor(a.event))
                    .clickable(onClick = onAlerts).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Warning, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    Text(a.event, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    a.ends?.let { Text("Until ${stampLabel(it, zone)}", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp) }
                }
                Icon(Icons.Filled.ChevronRight, null, tint = Color.White)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(deg(c.temp), color = Color.White, fontSize = 92.sp, fontWeight = FontWeight.Light, lineHeight = 96.sp)
                    Text(describe(c.code), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "Feels like ${deg(c.feels)}" + (today?.let { "   ·   High ${deg(it.hi)}  Low ${deg(it.lo)}" } ?: ""),
                        color = Dim, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                }
                WeatherIcon(c.code, c.isDay, 120.dp)
            }
        }
        item {
            SectionTitle("Next 24 hours")
            Panel(Modifier.clickable(onClick = onHourly)) {
                LazyRow(contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp)) {
                    itemsIndexed(f.hours.take(24)) { i, h ->
                        Column(Modifier.width(58.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (i == 0) "Now" else hourLabel(h.time, zone), color = Dim, fontSize = 12.sp)
                            WeatherIcon(h.code, h.isDay, 30.dp, Modifier.padding(vertical = 6.dp))
                            Text(deg(if (i == 0) c.temp else h.temp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Pop(h.pop, Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
        item {
            SectionTitle("Right now")
            val cells = buildList {
                add("Wind" to "${compass(c.windDir)} ${f.speed(c.wind)}")
                add("Gusts" to f.speed(c.gust))
                add("Humidity" to "${c.humidity}%")
                add("Dew point" to deg(c.dewPoint))
                add("Pressure" to f.pressure(c.pressureHpa))
                add("Visibility" to f.distance(c.visibility))
                add("UV index" to uvLabel(c.uv))
                add("Cloud cover" to "${c.cloud}%")
                if (today != null) {
                    add("Sunrise" to timeLabel(today.sunrise, zone))
                    add("Sunset" to timeLabel(today.sunset, zone))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cells.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, value) ->
                            Column(Modifier.weight(1f).clip(CardShape).background(Card).padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Text(label, color = Dim, fontSize = 12.sp)
                                Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            Text("Updated ${timeLabel(f.fetched / 1000, zone)}", color = Dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
        }
    }
}

// ---------------------------------------------------------------- Hourly

@Composable
fun HourlyScreen(f: Forecast) {
    val zone = f.zoneId()
    // Group hours under a heading for each calendar day
    val groups = f.hours.groupBy { dowFullLabel(it.time, zone) + ", " + dateLabel(it.time, zone) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = Pad) {
        groups.forEach { (day, hours) ->
            item(key = day) { SectionTitle(day) }
            item(key = "$day-rows") {
                Panel {
                    Column {
                        hours.forEachIndexed { i, h ->
                            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                            HourRow(f, h, hourLabel(h.time, zone))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HourRow(f: Forecast, h: Hour, label: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.width(58.dp))
        WeatherIcon(h.code, h.isDay, 30.dp)
        Text(deg(h.temp), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End,
            modifier = Modifier.width(52.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(describe(h.code), color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Feels ${deg(h.feels)} · ${compass(h.windDir)} ${f.speed(h.wind)}", color = Dim, fontSize = 12.sp, maxLines = 1)
        }
        Pop(h.pop)
    }
}

// ---------------------------------------------------------------- 10 day

@Composable
fun DailyScreen(f: Forecast) {
    val zone = f.zoneId()
    val min = f.days.minOfOrNull { it.lo } ?: 0.0
    val max = f.days.maxOfOrNull { it.hi } ?: 1.0
    var open by rememberSaveable { mutableStateOf(-1) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = Pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Spacer(Modifier.height(8.dp)) }
        itemsIndexed(f.days, key = { _, d -> d.time }) { i, d ->
            Panel(Modifier.clickable { open = if (open == i) -1 else i }) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(64.dp)) {
                            Text(if (i == 0) "Today" else dowLabel(d.time, zone), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text(dateLabel(d.time, zone), color = Dim, fontSize = 12.sp)
                        }
                        WeatherIcon(d.code, true, 34.dp)
                        Pop(d.pop, Modifier.width(54.dp).padding(start = 8.dp))
                        Text(deg(d.lo), color = Dim, fontSize = 16.sp, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                        RangeBar(d, min, max, Modifier.weight(1f).padding(horizontal = 8.dp))
                        Text(deg(d.hi), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(40.dp))
                    }
                    AnimatedVisibility(open == i) {
                        Column(Modifier.padding(top = 12.dp)) {
                            Text(describe(d.code), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            Detail("Precipitation", f.amount(d.precip) + if (d.snow > 0) "  (snow ${f.amount(if (f.metric) d.snow * 10 else d.snow)})" else "")
                            Detail("Wind", "${compass(d.windDir)} up to ${f.speed(d.windMax)}, gusts ${f.speed(d.gustMax)}")
                            Detail("UV index", uvLabel(d.uv))
                            Detail("Sunrise / sunset", "${timeLabel(d.sunrise, zone)} / ${timeLabel(d.sunset, zone)}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = Dim, fontSize = 13.sp, modifier = Modifier.width(130.dp))
        Text(value, color = Color.White, fontSize = 13.sp)
    }
}

/** Where this day's low-to-high span sits within the range of the whole 10 days. */
@Composable
private fun RangeBar(d: Day, min: Double, max: Double, modifier: Modifier) {
    Canvas(modifier.height(6.dp)) {
        val span = (max - min).coerceAtLeast(1.0)
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color.White.copy(alpha = 0.14f), cornerRadius = r)
        val x0 = ((d.lo - min) / span).toFloat() * size.width
        val x1 = ((d.hi - min) / span).toFloat() * size.width
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(0xFF7CC4FF), Color(0xFFFFC83D)), startX = x0, endX = x1.coerceAtLeast(x0 + 1f)),
            topLeft = Offset(x0, 0f), size = Size((x1 - x0).coerceAtLeast(size.height), size.height), cornerRadius = r,
        )
    }
}
