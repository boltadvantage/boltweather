package com.boltadvantage.boltweather.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.boltadvantage.boltweather.MainActivity
import com.boltadvantage.boltweather.R
import com.boltadvantage.boltweather.data.AlertTypes
import com.boltadvantage.boltweather.data.Api
import com.boltadvantage.boltweather.data.Place
import com.boltadvantage.boltweather.data.Store
import com.boltadvantage.boltweather.data.WxAlert
import java.util.concurrent.TimeUnit

/** Checks the NWS for new alerts of the chosen types, about every 15 minutes (the shortest Android allows). */
class AlertWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Api.init(applicationContext)
        return if (check(applicationContext)) Result.success() else Result.retry()
    }

    companion object {
        private const val CHANNEL = "alerts"
        private const val WORK = "alert-check"
        const val EXTRA_PLACE = "place"

        fun createChannel(ctx: Context) {
            val ch = NotificationChannel(CHANNEL, "Weather alerts", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Warnings, watches and advisories of the types chosen in settings"
            ch.enableVibration(true)
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun cancel(ctx: Context) {
            WorkManager.getInstance(ctx).cancelUniqueWork(WORK)
        }

        fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** Looks up alerts for every watched place and notifies about new ones. False if any lookup failed. */
        suspend fun check(ctx: Context): Boolean {
            val store = Store(ctx)
            if (!store.notify) return true
            var ok = true
            for (place in store.watchedPlaces()) {
                val alerts = runCatching { Api.alerts(place.lat, place.lon) }.getOrElse { ok = false; emptyList() }
                notifyNew(ctx, store, place, alerts)
            }
            return ok
        }

        /** Notifies about alerts of the chosen types that have not been shown before. */
        fun notifyNew(ctx: Context, store: Store, place: Place, alerts: List<WxAlert>) {
            if (!store.notify) return
            val types = store.alertTypes
            val seen = store.notified
            val fresh = alerts.filter { AlertTypes.matches(it.event, types) && "${place.id}|${it.id}" !in seen }
            if (fresh.isEmpty()) return
            fresh.forEach { show(ctx, place, it.event, it.headline.ifEmpty { it.area }, it.description) }
            store.notified = seen + fresh.map { "${place.id}|${it.id}" }
        }

        fun show(ctx: Context, place: Place?, title: String, text: String, detail: String) {
            if (!canNotify(ctx)) return
            val open = Intent(ctx, MainActivity::class.java).putExtra(EXTRA_PLACE, place?.id ?: "")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val id = (title + text + place?.id).hashCode()
            val pi = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_alert)
                .setContentTitle(if (place != null) "$title · ${place.name}" else title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(if (detail.isEmpty()) text else "$text\n\n$detail"))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setColor(0xFFD32F2F.toInt())
                .setContentIntent(pi).setAutoCancel(true)
                .build()
            ctx.getSystemService(NotificationManager::class.java).notify(id, n)
        }
    }
}
