package com.boltadvantage.boltweather.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.OffsetDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * All network access. Three free, key-less services:
 *  - Open-Meteo: forecast and place search
 *  - US National Weather Service / NOAA: alerts, place names and radar
 *  - OpenStreetMap: map tiles (see Radar.kt)
 */
object Api {
    private const val UA = "BoltWeather (Android)"
    private lateinit var http: OkHttpClient
    private lateinit var cacheDir: File

    fun init(ctx: Context) {
        if (::http.isInitialized) return
        cacheDir = ctx.cacheDir
        http = OkHttpClient.Builder()
            .cache(Cache(File(ctx.cacheDir, "http"), 60L * 1024 * 1024))
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { it.proceed(it.request().newBuilder().header("User-Agent", UA).build()) }
            .build()
    }

    private fun get(url: String, accept: String? = null): String {
        val req = Request.Builder().url(url).apply { if (accept != null) header("Accept", accept) }.build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw HttpError(r.code)
            return r.body.string()
        }
    }

    class HttpError(val code: Int) : IOException("HTTP $code")

    // Positions are rounded to about 100 m before they leave the phone
    private fun c(v: Double) = String.format(Locale.US, "%.3f", v)

    // ---- Forecast ----

    private fun forecastFile(p: Place, metric: Boolean) = File(cacheDir, "forecast_${p.id}_${if (metric) "m" else "i"}.json")

    suspend fun forecast(p: Place, metric: Boolean): Forecast = withContext(Dispatchers.IO) {
        val url = "https://api.open-meteo.com/v1/forecast".toHttpUrl().newBuilder()
            .addQueryParameter("latitude", c(p.lat)).addQueryParameter("longitude", c(p.lon))
            .addQueryParameter("current", "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,dew_point_2m,visibility,uv_index")
            .addQueryParameter("hourly", "temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,wind_speed_10m,wind_direction_10m,relative_humidity_2m,is_day")
            .addQueryParameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,snowfall_sum,sunrise,sunset,wind_speed_10m_max,wind_gusts_10m_max,uv_index_max,wind_direction_10m_dominant")
            .addQueryParameter("temperature_unit", if (metric) "celsius" else "fahrenheit")
            .addQueryParameter("wind_speed_unit", if (metric) "kmh" else "mph")
            .addQueryParameter("precipitation_unit", if (metric) "mm" else "inch")
            .addQueryParameter("timezone", "auto").addQueryParameter("timeformat", "unixtime")
            .addQueryParameter("forecast_days", "10")
            // In the US prefer NOAA's National Blend of Models, which the official NWS forecast is built on;
            // the general model fills in whatever the blend lacks, and everything outside its area
            .addQueryParameter("models", "best_match,$NBM")
            .build().toString()
        val o = JSONObject(get(url)).put("_fetched", System.currentTimeMillis()).put("_metric", metric)
        val f = parseForecast(o)
        runCatching { forecastFile(p, metric).writeText(o.toString()) }
        f
    }

    /** The last forecast downloaded for this place, so the screen is never empty while loading. */
    suspend fun cachedForecast(p: Place, metric: Boolean): Forecast? = withContext(Dispatchers.IO) {
        runCatching { parseForecast(JSONObject(forecastFile(p, metric).readText())) }.getOrNull()
    }

    private const val NBM = "ncep_nbm_conus"

    /** One forecast variable: the US blend where it has a value, otherwise the general model. */
    private fun JSONObject.pick(name: String): JSONArray {
        val general = optJSONArray("${name}_best_match") ?: optJSONArray(name) ?: JSONArray()
        val blend = optJSONArray("${name}_$NBM") ?: return general
        val out = JSONArray()
        for (i in 0 until blend.length()) out.put(if (blend.isNull(i)) general.opt(i) else blend.opt(i))
        return out
    }

    /**
     * The sky for a day as a whole, from its daylight hours. (The service's own daily code is the worst
     * single hour, so a sunny day with a cloudy hour at night would show as cloudy.)
     */
    private fun dayCode(hours: List<Hour>, fallback: Int): Int {
        val day = hours.filter { it.isDay }
        if (day.isEmpty()) return fallback
        val wet = day.map { it.code }.filter { it >= 51 }
        if (wet.any { it >= 95 }) return wet.max()
        if (wet.size >= 2) return wet.groupingBy { it }.eachCount().maxBy { it.value }.key
        return day.map { it.code }.filter { it < 51 }.sorted().let { if (it.isEmpty()) fallback else it[it.size / 2] }
    }

    private fun JSONArray.d(i: Int) = optDouble(i, 0.0).let { if (it.isNaN()) 0.0 else it }
    private fun JSONArray.n(i: Int) = d(i).toInt()

    private fun parseForecast(o: JSONObject): Forecast {
        val metric = o.optBoolean("_metric")
        val cur = o.getJSONObject("current")
        // Open-Meteo reports visibility in feet or metres; show miles or kilometres
        val vis = cur.optDouble("visibility", 0.0).let { if (metric) it / 1000 else it / 5280 }
        val current = Current(
            temp = cur.optDouble("temperature_2m", 0.0), feels = cur.optDouble("apparent_temperature", 0.0),
            humidity = cur.optInt("relative_humidity_2m"), dewPoint = cur.optDouble("dew_point_2m", 0.0),
            pressureHpa = cur.optDouble("pressure_msl", 0.0), wind = cur.optDouble("wind_speed_10m", 0.0),
            windDir = cur.optInt("wind_direction_10m"), gust = cur.optDouble("wind_gusts_10m", 0.0),
            code = cur.optInt("weather_code"), isDay = cur.optInt("is_day", 1) == 1,
            visibility = vis, uv = cur.optDouble("uv_index", 0.0), cloud = cur.optInt("cloud_cover"),
        )
        val h = o.getJSONObject("hourly")
        val ht = h.getJSONArray("time")
        val hTemp = h.pick("temperature_2m"); val hFeels = h.pick("apparent_temperature")
        val hPop = h.pick("precipitation_probability"); val hPrecip = h.pick("precipitation")
        val hCode = h.pick("weather_code"); val hWind = h.pick("wind_speed_10m"); val hDir = h.pick("wind_direction_10m")
        val hHum = h.pick("relative_humidity_2m"); val hDay = h.pick("is_day")
        val allHours = List(ht.length()) { i ->
            Hour(
                time = ht.getLong(i), temp = hTemp.d(i), feels = hFeels.d(i), pop = hPop.n(i), precip = hPrecip.d(i),
                code = hCode.n(i), wind = hWind.d(i), windDir = hDir.n(i), humidity = hHum.n(i), isDay = hDay.n(i) == 1,
            )
        }
        val now = System.currentTimeMillis() / 1000
        val hours = allHours.filter { it.time > now - 3600 }.take(48)
        val d = o.getJSONObject("daily")
        val dt = d.getJSONArray("time")
        val dCode = d.pick("weather_code"); val dHi = d.pick("temperature_2m_max"); val dLo = d.pick("temperature_2m_min")
        val dPop = d.pick("precipitation_probability_max"); val dPrecip = d.pick("precipitation_sum"); val dSnow = d.pick("snowfall_sum")
        val dRise = d.pick("sunrise"); val dSet = d.pick("sunset"); val dWind = d.pick("wind_speed_10m_max")
        val dGust = d.pick("wind_gusts_10m_max"); val dUv = d.pick("uv_index_max"); val dDir = d.pick("wind_direction_10m_dominant")
        val days = List(dt.length()) { i ->
            val start = dt.getLong(i)
            Day(
                time = start, code = dayCode(allHours.filter { it.time >= start && it.time < start + 86400 }, dCode.n(i)),
                hi = dHi.d(i), lo = dLo.d(i), pop = dPop.n(i), precip = dPrecip.d(i), snow = dSnow.d(i),
                sunrise = dRise.optLong(i), sunset = dSet.optLong(i), windMax = dWind.d(i), gustMax = dGust.d(i),
                uv = dUv.d(i), windDir = dDir.n(i),
            )
        }
        return Forecast(o.optLong("_fetched"), o.optString("timezone", "UTC"), metric, current, hours, days)
    }

    // ---- Places ----

    /** Finds places by city name or postal code. */
    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", query.trim()).addQueryParameter("count", "10")
            .addQueryParameter("language", "en").addQueryParameter("format", "json").build().toString()
        val a = JSONObject(get(url)).optJSONArray("results") ?: return@withContext emptyList()
        List(a.length()) { i ->
            val r = a.getJSONObject(i)
            val region = listOf(r.optString("admin1"), r.optString("country_code")).filter { it.isNotEmpty() }.joinToString(", ")
            Place(r.optLong("id").toString(), r.getString("name"), region, r.getDouble("latitude"), r.getDouble("longitude"))
        }
    }

    /** Nearest town for a position, as (town, state). US only; null elsewhere or on failure. */
    suspend fun placeName(lat: Double, lon: Double): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val rel = JSONObject(get("https://api.weather.gov/points/${c(lat)},${c(lon)}", "application/geo+json"))
                .getJSONObject("properties").getJSONObject("relativeLocation").getJSONObject("properties")
            rel.getString("city") to rel.getString("state")
        }.getOrNull()
    }

    // ---- Alerts ----

    /** Active NWS alerts for a point. Outside NWS coverage this is an empty list. */
    suspend fun alerts(lat: Double, lon: Double): List<WxAlert> = withContext(Dispatchers.IO) {
        val body = try {
            get("https://api.weather.gov/alerts/active?status=actual&point=${c(lat)},${c(lon)}", "application/geo+json")
        } catch (e: HttpError) {
            if (e.code == 400 || e.code == 404) return@withContext emptyList() else throw e
        }
        val a = JSONObject(body).optJSONArray("features") ?: return@withContext emptyList()
        List(a.length()) { i ->
            val p = a.getJSONObject(i).getJSONObject("properties")
            fun s(k: String) = if (p.isNull(k)) "" else p.optString(k)
            fun para(k: String) = s(k).replace(Regex("(?<!\\n)\\n(?!\\n)"), " ").trim()
            fun t(k: String) = s(k).takeIf { it.isNotEmpty() }?.let { runCatching { OffsetDateTime.parse(it).toEpochSecond() }.getOrNull() }
            WxAlert(
                id = s("id"), event = s("event"), headline = s("headline"), description = para("description"),
                instruction = para("instruction"), severity = s("severity"), area = s("areaDesc"), sender = s("senderName"),
                onset = t("onset") ?: t("effective"), ends = t("ends") ?: t("expires"),
            )
        }.sortedBy { severityRank(it) }
    }

    private fun severityRank(a: WxAlert) = when {
        a.event.endsWith("Warning") -> 0
        a.event.endsWith("Watch") -> 1
        else -> 2
    }

    // ---- Radar ----

    const val RADAR_WMS = "https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows"

    /**
     * Times of the radar images NOAA currently offers (its quality-controlled MRMS mosaic, a new one about
     * every 2 minutes), thinned to roughly one every 5 minutes over the last hour, oldest first.
     */
    suspend fun radarTimes(): List<String> = withContext(Dispatchers.IO) {
        val xml = get("$RADAR_WMS?service=WMS&version=1.1.1&request=GetCapabilities")
        val all = Regex("<Extent name=\"time\"[^>]*>([^<]*)</Extent>").find(xml)?.groupValues?.get(1)
            ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val picked = ArrayList<String>()
        var last = Long.MAX_VALUE
        for (t in all.asReversed()) {
            val sec = runCatching { java.time.Instant.parse(t).epochSecond }.getOrNull() ?: continue
            if (picked.isEmpty() || last - sec >= 280) { picked += t; last = sec }
            if (picked.size == 12) break
        }
        picked.reversed()
    }

    // ---- Map tiles ----

    suspend fun tile(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val bytes = r.body.bytes()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }.getOrNull()
    }
}
