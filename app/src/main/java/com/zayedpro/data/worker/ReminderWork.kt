package com.zayedpro.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.zayedpro.R
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    const val UNIQUE_WORK_NAME = "zayed_pro_due_reminders_periodic"

    fun scheduleDailyCheck(context: Context) {
        val request = PeriodicWorkRequestBuilder<DueReminderWorker>(12, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}

class DueReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("zayed_pro_reminder_state", Context.MODE_PRIVATE)
        val todayKey = "notified_${System.currentTimeMillis() / (24 * 60 * 60 * 1000)}"
        if (prefs.getBoolean(todayKey, false)) {
            return Result.success()
        }
        showNotification(
            title = "متابعة المواعيد والديون — زايد برو",
            body = "راجع الديون المستحقة والمتأخرة وسجلات التحصيل اليوم."
        )
        prefs.edit().putBoolean(todayKey, true).apply()
        return Result.success()
    }

    private fun showNotification(title: String, body: String) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "zayed_pro_due_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                applicationContext.getString(R.string.channel_reminders_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = applicationContext.getString(R.string.channel_reminders_desc)
            }
            manager.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        manager.notify(1001, notification)
    }
}
