package com.boltadvantage.boltweather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.boltadvantage.boltweather.MainActivity
import com.boltadvantage.boltweather.R
import com.boltadvantage.boltweather.data.Api
import com.boltadvantage.boltweather.data.Store
import com.boltadvantage.boltweather.ui.deg
import com.boltadvantage.boltweather.ui.timeLabel
import com.boltadvantage.boltweather.ui.weatherBitmap
import com.boltadvantage.boltweather.ui.zoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/** Home screen widget: current conditions for the place selected in the app. Tapping it opens the app. */
class WeatherWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Api.init(ctx)
        WidgetWorker.schedule(ctx)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                if (render(ctx)) WidgetWorker.refreshNow(ctx)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDisabled(ctx: Context) = WidgetWorker.cancel(ctx)

    companion object {
        private const val STALE_MS = 40 * 60_000L

        private fun ids(ctx: Context): IntArray =
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, WeatherWidget::class.java))

        /** Draws every widget from the last saved forecast. Returns true if that forecast is missing or old. */
        suspend fun render(ctx: Context): Boolean {
            val ids = ids(ctx)
            if (ids.isEmpty()) return false
            val store = Store(ctx)
            val place = store.currentPlace()
            val f = place?.let { Api.cachedForecast(it, store.metric) }
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.widget_root, open)
            if (place == null || f == null) {
                v.setTextViewText(R.id.widget_place, place?.name ?: "BoltWeather")
                v.setTextViewText(R.id.widget_feels, if (place == null) "Open the app to pick a location" else "Waiting for the forecast")
                v.setTextViewText(R.id.widget_temp, "")
                v.setTextViewText(R.id.widget_hilo, "")
            } else {
                val now = System.currentTimeMillis()
                val old = now - f.fetched > 90 * 60_000
                // If the saved reading is old, the forecast for this hour is a better guess than what it was then
                val hour = f.hours.firstOrNull().takeIf { old }
                val code = hour?.code ?: f.current.code
                val isDay = hour?.isDay ?: f.current.isDay
                val today = f.days.firstOrNull { now / 1000 >= it.time && now / 1000 < it.time + 86400 } ?: f.days.firstOrNull()
                v.setTextViewText(R.id.widget_place, place.name)
                v.setTextViewText(R.id.widget_time, timeLabel(f.fetched / 1000, f.zoneId()))
                v.setTextViewText(R.id.widget_temp, deg(hour?.temp ?: f.current.temp))
                v.setTextViewText(R.id.widget_feels, "Feels like ${deg(hour?.feels ?: f.current.feels)}")
                v.setTextViewText(R.id.widget_hilo, today?.let { "High ${deg(it.hi)}  ·  Low ${deg(it.lo)}" } ?: "")
                v.setImageViewBitmap(R.id.widget_icon, weatherBitmap(code, isDay, (52 * ctx.resources.displayMetrics.density).toInt()))
                v.setInt(R.id.widget_root, "setBackgroundResource", when {
                    !isDay -> R.drawable.widget_bg_night
                    code <= 2 -> R.drawable.widget_bg_day
                    else -> R.drawable.widget_bg_cloud
                })
            }
            AppWidgetManager.getInstance(ctx).updateAppWidget(ids, v)
            return place != null && (f == null || System.currentTimeMillis() - f.fetched > STALE_MS)
        }
    }
}

/** Downloads a fresh forecast for the widget, about every 30 minutes while a widget is on the home screen. */
class WidgetWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        Api.init(ctx)
        val store = Store(ctx)
        val place = store.currentPlace()
        val ok = place == null || runCatching { Api.forecast(place, store.metric) }.isSuccess
        WeatherWidget.render(ctx)
        return if (ok || runAttemptCount >= 3) Result.success() else Result.retry()
    }

    companion object {
        private const val PERIODIC = "widget-refresh"
        private const val ONCE = "widget-refresh-now"
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<WidgetWorker>(30, TimeUnit.MINUTES).setConstraints(online).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun refreshNow(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<WidgetWorker>().setConstraints(online).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, req)
        }

        fun cancel(ctx: Context) {
            WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
        }
    }
}
