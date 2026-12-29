package com.example.sailingapp

import android.Manifest
import android.app.*
import android.appwidget.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.content.edit
import androidx.work.*
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val CHANNEL = "green_windows"
private const val MONITOR = "window_monitor"

private fun Context.alerts() = getSharedPreferences(MONITOR, Context.MODE_PRIVATE)
fun alertsEnabled(context: Context) = context.alerts().getBoolean("enabled", false)

fun enableAlerts(context: Context, enabled: Boolean) {
    context.alerts().edit { putBoolean("enabled", enabled); remove("previous") }
    val work = WorkManager.getInstance(context)
    if (enabled) {
        work.enqueueUniquePeriodicWork(MONITOR, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<OutlookWorker>(15, TimeUnit.MINUTES).build())
    } else {
        work.cancelUniqueWork(MONITOR)
        context.getSystemService(NotificationManager::class.java).cancel(42)
    }
}

private fun widgetIds(context: Context) = AppWidgetManager.getInstance(context)
    .getAppWidgetIds(ComponentName(context, ForecastWidget::class.java))

fun updateOutlook(context: Context) {
    if (alertsEnabled(context) || widgetIds(context).isNotEmpty()) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "refresh_outlook", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<OutlookWorker>().build()
        )
    }
}

class ForecastWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = updateOutlook(context)
}

// Nessun GPS o traffico in background. Widget e avvisi usano la stessa previsione locale.
class OutlookWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val now = Instant.now()
        val snapshot = ForecastStorage(ctx).load()
        val prefs = AppPreferences(ctx)
        val profile = prefs.getActiveProfile()
        val boat = prefs.getBoat()
        val filter = WindowFilter(includeNight = prefs.includeNight())
        val rows = snapshot?.remaining(now).orEmpty().map { it.ratedFor(profile, boat) }
        val current = rows.firstOrNull()?.takeUnless { it.start.toInstant().isAfter(now) }
        val window = longestGreenWindow(rows, filter)
        val launch = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val ids = widgetIds(ctx)
        if (ids.isNotEmpty()) {
            val text = if (snapshot == null || rows.isEmpty()) ctx.getString(R.string.refresh_widget) else buildString {
                appendLine("BentuMetru · ${snapshot.spot.name}")
                val rating = current?.evaluation
                appendLine(listOfNotNull(rating?.flag?.description, rating?.cause).joinToString(" · ").ifEmpty { "—" })
                if (window != null) appendLine("${window.start.dateLabel()}  ${window.start.hourLabel()}–${window.end.hourLabel()}")
                append(ctx.getString(R.string.age, Duration.between(snapshot.saved, now).toMinutes().coerceAtLeast(0)))
            }
            val views = RemoteViews(ctx.packageName, R.layout.forecast_widget)
            views.setTextViewText(R.id.outlook, text)
            views.setOnClickPendingIntent(R.id.outlook, launch)
            AppWidgetManager.getInstance(ctx).updateAppWidget(ids, views)
        }
        if (!alertsEnabled(ctx)) return Result.success()
        val store = ctx.alerts()
        if (snapshot == null || current?.flagColor == null || (!filter.includeNight && current.daylight == null)) {
            store.edit { remove("previous") }
            return Result.success()
        }
        val identity = "v2/${snapshot.spot.latitude},${snapshot.spot.longitude}/${profile.code}/${boat.waterline}/${filter.includeNight}".hashCode()
        val open = filter.accepts(current)
        val changed = store.getInt("spot", 0) == identity && store.contains("previous") &&
            store.getBoolean("previous", false) != open
        store.edit { putInt("spot", identity); putBoolean("previous", open) }
        if (!changed) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return Result.success()
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.windows), NotificationManager.IMPORTANCE_DEFAULT))
        val age = ctx.getString(R.string.age, Duration.between(snapshot.saved, now).toMinutes())
        val details = listOfNotNull(snapshot.spot.name, current.time, current.evaluation?.cause, age)
        val notification = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_window)
            .setContentTitle(ctx.getString(if (open) R.string.open_window else R.string.closed_window))
            .setContentText(details.joinToString(" · "))
            .setContentIntent(launch).setAutoCancel(true).build()
        manager.notify(42, notification)
        return Result.success()
    }
}

private fun java.time.ZonedDateTime.dateLabel() = "$dayOfMonth/$monthValue"
