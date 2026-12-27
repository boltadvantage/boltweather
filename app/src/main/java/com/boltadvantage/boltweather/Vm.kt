package com.boltadvantage.boltweather

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.boltadvantage.boltweather.alerts.AlertWorker
import com.boltadvantage.boltweather.data.Api
import com.boltadvantage.boltweather.data.Forecast
import com.boltadvantage.boltweather.data.Gps
import com.boltadvantage.boltweather.data.Place
import com.boltadvantage.boltweather.data.Store
import com.boltadvantage.boltweather.data.WxAlert
import com.boltadvantage.boltweather.widget.WeatherWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

class MainVm(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    var places by mutableStateOf(store.places); private set
    var gpsPlace by mutableStateOf(store.gpsPlace); private set
    var selectedId by mutableStateOf(store.selectedId); private set
    var metric by mutableStateOf(store.metric); private set
    var notify by mutableStateOf(store.notify); private set
    var alertTypes by mutableStateOf(store.alertTypes); private set

    var forecast by mutableStateOf<Forecast?>(null); private set
    var alerts by mutableStateOf<List<WxAlert>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    val usingGps get() = selectedId == Place.GPS_ID
    val current: Place? get() = if (usingGps) gpsPlace else places.firstOrNull { it.id == selectedId }

    private var job: Job? = null

    fun select(id: String) {
        if (id != selectedId) {
            selectedId = id; store.selectedId = id
            forecast = null; alerts = emptyList()
        }
        refresh()
    }

    fun add(p: Place) {
        if (places.none { it.id == p.id }) { places = places + p; store.places = places }
        select(p.id)
    }

    fun remove(p: Place) {
        places = places - p; store.places = places
        if (selectedId == p.id) {
            selectedId = places.firstOrNull()?.id ?: Place.GPS_ID.takeIf { gpsPlace != null }
            store.selectedId = selectedId
            forecast = null; alerts = emptyList()
            if (selectedId != null) refresh()
        }
    }

    fun changeUnits(m: Boolean) {
        if (m == metric) return
        metric = m; store.metric = m
        forecast = null
        refresh()
    }

    fun changeNotify(on: Boolean) {
        notify = on; store.notify = on
        val ctx = getApplication<Application>()
        if (on) {
            AlertWorker.schedule(ctx)
            viewModelScope.launch { AlertWorker.check(ctx) }
        } else AlertWorker.cancel(ctx)
    }

    fun toggleAlertType(type: String, on: Boolean) {
        alertTypes = if (on) alertTypes + type else alertTypes - type
        store.alertTypes = alertTypes
    }

    fun refreshIfStale() {
        val f = forecast
        if (selectedId != null && !loading && (f == null || System.currentTimeMillis() - f.fetched > 10 * 60_000)) refresh()
    }

    fun refresh() {
        val ctx = getApplication<Application>()
        job?.cancel()
        job = viewModelScope.launch {
            loading = true; error = null
            try {
                // Show the last saved forecast at once; finding a position can take a while
                current?.let { if (forecast == null) forecast = Api.cachedForecast(it, metric) }
                if (usingGps) {
                    val loc = Gps.locate(ctx)
                    val old = gpsPlace
                    if (loc != null) {
                        val moved = old == null || FloatArray(1).also {
                            android.location.Location.distanceBetween(old.lat, old.lon, loc.latitude, loc.longitude, it)
                        }[0] > 500
                        if (moved) {
                            val name = Api.placeName(loc.latitude, loc.longitude)
                            gpsPlace = Place(Place.GPS_ID, name?.first ?: "My location", name?.second ?: "", loc.latitude, loc.longitude)
                            store.gpsPlace = gpsPlace
                        }
                    } else if (old == null) {
                        error = if (Gps.hasPermission(ctx)) "Couldn't get a position. Check that location is turned on."
                        else "Location permission is off for BoltWeather."
                        return@launch
                    }
                }
                val p = current ?: return@launch
                if (forecast == null) forecast = Api.cachedForecast(p, metric)
                coroutineScope {
                    val f = async { Api.forecast(p, metric) }
                    val a = async { runCatching { Api.alerts(p.lat, p.lon) } }
                    forecast = f.await()
                    WeatherWidget.render(ctx)
                    a.await().onSuccess {
                        alerts = it
                        AlertWorker.notifyNew(ctx, store, p, it)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't update the weather. Check your connection."
            } finally {
                loading = false
            }
        }
    }
}
