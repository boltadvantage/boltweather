package com.boltadvantage.boltweather.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Everything the app remembers, kept in one SharedPreferences file on the device. */
class Store(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("boltweather", Context.MODE_PRIVATE)

    var places: List<Place>
        get() = runCatching {
            val a = JSONArray(p.getString("places", "[]"))
            List(a.length()) { Place.fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        set(v) = p.edit().putString("places", JSONArray(v.map { it.toJson() }).toString()).apply()

    /** Last position the GPS gave us while the app was open. */
    var gpsPlace: Place?
        get() = p.getString("gps", null)?.let { runCatching { Place.fromJson(JSONObject(it)) }.getOrNull() }
        set(v) = p.edit().putString("gps", v?.toJson()?.toString()).apply()

    var selectedId: String?
        get() = p.getString("selected", null)
        set(v) = p.edit().putString("selected", v).apply()

    var metric: Boolean
        get() = p.getBoolean("metric", false)
        set(v) = p.edit().putBoolean("metric", v).apply()

    var notify: Boolean
        get() = p.getBoolean("notify", false)
        set(v) = p.edit().putBoolean("notify", v).apply()

    var alertTypes: Set<String>
        get() = p.getStringSet("alertTypes", null)?.toSet() ?: AlertTypes.default
        set(v) = p.edit().putStringSet("alertTypes", v).apply()

    /** Ids of alerts already shown as a notification, newest last. */
    var notified: List<String>
        get() = p.getString("notified", "")!!.split('\n').filter { it.isNotEmpty() }
        set(v) = p.edit().putString("notified", v.takeLast(300).joinToString("\n")).apply()

    /** The place the app is showing, which is also the one the widget shows. */
    fun currentPlace(): Place? = if (selectedId == Place.GPS_ID) gpsPlace else places.firstOrNull { it.id == selectedId }

    /** Every place alerts are checked for: the saved ones plus the last GPS position. */
    fun watchedPlaces(): List<Place> = listOfNotNull(gpsPlace) + places
}
