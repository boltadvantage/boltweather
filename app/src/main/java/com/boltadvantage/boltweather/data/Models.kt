package com.boltadvantage.boltweather.data

import org.json.JSONObject

/** A saved location. The GPS location uses the fixed id [GPS_ID]. */
data class Place(val id: String, val name: String, val region: String, val lat: Double, val lon: Double) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("region", region).put("lat", lat).put("lon", lon)

    companion object {
        const val GPS_ID = "gps"
        fun fromJson(o: JSONObject) = Place(o.getString("id"), o.getString("name"), o.optString("region"), o.getDouble("lat"), o.getDouble("lon"))
    }
}

data class Current(
    val temp: Double, val feels: Double, val humidity: Int, val dewPoint: Double, val pressureHpa: Double,
    val wind: Double, val windDir: Int, val gust: Double, val code: Int, val isDay: Boolean,
    val visibility: Double, val uv: Double, val cloud: Int,
)

data class Hour(
    val time: Long, val temp: Double, val feels: Double, val pop: Int, val precip: Double, val code: Int,
    val wind: Double, val windDir: Int, val humidity: Int, val isDay: Boolean,
)

data class Day(
    val time: Long, val code: Int, val hi: Double, val lo: Double, val pop: Int, val precip: Double, val snow: Double,
    val sunrise: Long, val sunset: Long, val windMax: Double, val gustMax: Double, val uv: Double, val windDir: Int,
)

/** Times are epoch seconds; [zone] is the location's own time zone. */
data class Forecast(
    val fetched: Long, val zone: String, val metric: Boolean,
    val current: Current, val hours: List<Hour>, val days: List<Day>,
)

data class WxAlert(
    val id: String, val event: String, val headline: String, val description: String, val instruction: String,
    val severity: String, val area: String, val sender: String, val onset: Long?, val ends: Long?,
)

/** NWS alert types offered in settings, grouped for display. */
object AlertTypes {
    const val OTHER = "*other"
    val groups: List<Pair<String, List<String>>> = listOf(
        "Tornado" to listOf("Tornado Warning", "Tornado Watch"),
        "Thunderstorm" to listOf("Severe Thunderstorm Warning", "Severe Thunderstorm Watch", "Special Weather Statement"),
        "Flood" to listOf("Flash Flood Warning", "Flood Warning", "Flood Watch", "Flood Advisory"),
        "Winter" to listOf(
            "Blizzard Warning", "Ice Storm Warning", "Winter Storm Warning", "Winter Storm Watch", "Winter Weather Advisory",
            "Extreme Cold Warning", "Cold Weather Advisory", "Freeze Warning", "Frost Advisory",
        ),
        "Wind" to listOf("High Wind Warning", "High Wind Watch", "Wind Advisory"),
        "Heat" to listOf("Extreme Heat Warning", "Extreme Heat Watch", "Heat Advisory"),
        "Tropical" to listOf("Hurricane Warning", "Hurricane Watch", "Tropical Storm Warning", "Tropical Storm Watch"),
        "Other" to listOf("Red Flag Warning", "Dense Fog Advisory", "Dust Storm Warning"),
    )
    private val known = groups.flatMap { it.second }.toSet()
    val default = setOf("Tornado Warning")

    fun matches(event: String, chosen: Set<String>) = event in chosen || (OTHER in chosen && event !in known)
}
