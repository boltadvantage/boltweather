package com.boltadvantage.boltweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boltadvantage.boltweather.data.Api
import com.boltadvantage.boltweather.data.Place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

// NEXRAD composite frames from the Iowa Environmental Mesonet: now, and every 5 minutes back to 50 minutes ago
private val FRAMES = (10 downTo 1).map { "nexrad-n0q-900913-m%02dm".format(it * 5) } + "nexrad-n0q-900913"
private const val MIN_ZOOM = 3f
private const val MAX_ZOOM = 10.99f

private fun mercX(lon: Double) = (lon + 180.0) / 360.0
private fun mercY(lat: Double): Double {
    val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
    return (1 - ln(tan(r) + 1 / kotlin.math.cos(r)) / PI) / 2
}
@Suppress("unused")
private fun latOf(y: Double) = Math.toDegrees(atan(sinh(PI * (1 - 2 * y))))

/** Downloads map tiles and keeps the most recently used ones in memory. Main thread only. */
private class Tiles(private val scope: CoroutineScope, private val max: Int) {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > max
    }
    private val pending = HashSet<String>()
    private val failed = HashMap<String, Long>()
    private val limit = Semaphore(6)
    var version by mutableIntStateOf(0)

    fun get(key: String, url: String): ImageBitmap? {
        cache[key]?.let { return it }
        val now = System.currentTimeMillis()
        if (key in pending || (failed[key] ?: 0) > now - 20_000) return null
        pending += key
        scope.launch {
            val bmp = limit.withPermit { Api.tile(url) }
            pending -= key
            if (bmp != null) { cache[key] = bmp; version++ } else failed[key] = System.currentTimeMillis()
        }
        return null
    }
}

@Composable
fun RadarScreen(place: Place) {
    val scope = rememberCoroutineScope()
    val base = remember { Tiles(scope, 90) }
    val radar = remember { Tiles(scope, 300) }
    val tilePx = 256f * LocalDensity.current.density * 0.7f

    var cx by remember(place.id) { mutableStateOf(mercX(place.lon)) }
    var cy by remember(place.id) { mutableStateOf(mercY(place.lat)) }
    var zoom by remember(place.id) { mutableFloatStateOf(7.4f) }
    var frame by remember { mutableIntStateOf(FRAMES.lastIndex) }
    var playing by remember { mutableStateOf(false) }
    // Radar images change every 5 minutes; this makes the tiles reload when they do
    var bucket by remember { mutableLongStateOf(System.currentTimeMillis() / 300_000) }

    LaunchedEffect(Unit) {
        while (true) { delay(30_000); bucket = System.currentTimeMillis() / 300_000 }
    }
    LaunchedEffect(playing) {
        while (playing) {
            delay(if (frame == FRAMES.lastIndex) 1500 else 450)
            frame = (frame + 1) % FRAMES.size
        }
    }

    Box(Modifier.fillMaxSize().clipToBounds().background(Color(0xFFAAD3DF))) {
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val world = tilePx * 2f.pow(zoom)
                        val newZoom = (zoom + log2(gestureZoom)).coerceIn(MIN_ZOOM, MAX_ZOOM)
                        val newWorld = tilePx * 2f.pow(newZoom)
                        // Keep the point under the fingers in place while zooming, then apply the drag
                        val ox = centroid.x - size.width / 2f
                        val oy = centroid.y - size.height / 2f
                        cx = ((cx + ox / world - ox / newWorld - pan.x / newWorld) % 1.0 + 1.0) % 1.0
                        cy = (cy + oy / world - oy / newWorld - pan.y / newWorld).coerceIn(0.02, 0.98)
                        zoom = newZoom
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom = (zoom + 1f).coerceAtMost(MAX_ZOOM) }) },
        ) {
            base.version; radar.version // redraw when tiles arrive
            val z = floor(zoom).toInt()
            val n = 1 shl z
            val world = tilePx * 2f.pow(zoom)
            val ts = world / n
            val left = cx * world - size.width / 2
            val top = cy * world - size.height / 2
            val x0 = floor(left / ts).toInt(); val x1 = floor((left + size.width) / ts).toInt()
            val y0 = floor(top / ts).toInt().coerceAtLeast(0); val y1 = floor((top + size.height) / ts).toInt().coerceAtMost(n - 1)
            val dst = IntSize(ts.roundToInt() + 1, ts.roundToInt() + 1)
            for (ty in y0..y1) for (tx in x0..x1) {
                val wx = ((tx % n) + n) % n
                val at = IntOffset((tx * ts - left).roundToInt(), (ty * ts - top).roundToInt())
                base.get("$z/$wx/$ty", "https://tile.openstreetmap.org/$z/$wx/$ty.png")
                    ?.let { drawImage(it, dstOffset = at, dstSize = dst, filterQuality = FilterQuality.Medium) }
                fun radarTile(i: Int) = radar.get(
                    "${FRAMES[i]}/$bucket/$z/$wx/$ty",
                    "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/${FRAMES[i]}/$z/$wx/$ty.png?t=$bucket",
                )
                // While the loop plays, fetch every frame of the visible area so the next pass is smooth
                if (playing) FRAMES.indices.forEach { if (it != frame) radarTile(it) }
                radarTile(frame)?.let { drawImage(it, dstOffset = at, dstSize = dst, alpha = 0.72f, filterQuality = FilterQuality.Low) }
            }
            // Marker for the chosen place
            val px = ((mercX(place.lon) - cx) * world).toFloat() + size.width / 2
            val py = ((mercY(place.lat) - cy) * world).toFloat() + size.height / 2
            drawCircle(Color.White, 9.dp.toPx(), Offset(px, py))
            drawCircle(Color(0xFF1565C0), 6.dp.toPx(), Offset(px, py))
            drawCircle(Color(0x551565C0), 16.dp.toPx(), Offset(px, py), style = Stroke(2.dp.toPx()))
        }

        Text(
            "© OpenStreetMap contributors · Radar: NWS via IEM",
            color = Color(0xFF263238), fontSize = 9.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.75f)).padding(horizontal = 5.dp, vertical = 1.dp),
        )

        IconButton(
            onClick = { cx = mercX(place.lon); cy = mercY(place.lat); zoom = 7.4f },
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 10.dp).clip(CircleShape).background(Navy),
        ) { Icon(Icons.Filled.MyLocation, "Recenter", tint = Color.White) }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(Navy.copy(alpha = 0.94f)).padding(start = 4.dp, end = 14.dp, top = 2.dp, bottom = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { playing = !playing }) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White)
                }
                Slider(
                    value = frame.toFloat(), onValueChange = { playing = false; frame = it.roundToInt() },
                    valueRange = 0f..FRAMES.lastIndex.toFloat(), steps = FRAMES.size - 2,
                    colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent),
                    modifier = Modifier.weight(1f),
                )
                Text(frameLabel(frame, bucket), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.width(74.dp).padding(start = 10.dp))
            }
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Light", color = Dim, fontSize = 11.sp)
                listOf(0xFF04E9E7, 0xFF02FD02, 0xFF01C501, 0xFFFDF802, 0xFFFD9500, 0xFFFD0000, 0xFFBC0000, 0xFFF800FD).forEach {
                    Box(Modifier.padding(start = 3.dp).size(width = 16.dp, height = 8.dp).background(Color(it)))
                }
                Text("Heavy", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(start = 5.dp))
            }
        }
    }
}

private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

/** Clock time of a frame, to the 5-minute step the radar composites are made on. */
private fun frameLabel(frame: Int, bucket: Long): String {
    val minutesAgo = (FRAMES.lastIndex - frame) * 5L
    return Instant.ofEpochSecond(bucket * 300 - minutesAgo * 60).atZone(ZoneId.systemDefault()).format(CLOCK)
}
