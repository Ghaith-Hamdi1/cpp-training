package com.cppquiz.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cppquiz.MainActivity
import com.cppquiz.R
import com.cppquiz.data.Settings
import com.cppquiz.domain.Streaks
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * The daily reminder: one WorkManager job at the chosen time, which notifies only if the daily goal is not met yet
 * and then schedules itself for the next day. WorkManager keeps it across reboots.
 */
class Reminders(private val context: Context) {
    fun canNotify(): Boolean = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Schedules the next reminder, or cancels it when reminders are off. */
    fun schedule(s: Settings, now: Long = System.currentTimeMillis()) {
        val wm = WorkManager.getInstance(context)
        if (!s.reminderOn) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayUntil(s.reminderHour, s.reminderMinute, now), TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, req)
    }

    fun notify(done: Int, goal: Int) {
        if (!canNotify()) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val left = (goal - done).coerceAtLeast(1)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(context.resources.getQuantityString(R.plurals.reminder_text, left, left))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(1, n)
    }

    companion object {
        const val WORK = "daily-reminder"
        const val CHANNEL = "reminder"

        /** Milliseconds from [now] to the next [hour]:[minute], at least a minute ahead. */
        fun delayUntil(hour: Int, minute: Int, now: Long): Long {
            val c = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (c.timeInMillis <= now + 60_000) c.add(Calendar.DAY_OF_YEAR, 1)
            return c.timeInMillis - now
        }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        c.awaitReady()
        val s = c.settings.current()
        if (s.reminderOn) {
            val done = Streaks.answeredOn(c.log.state.value.answers, c.days.today(), c.days)
            if (done < s.dailyGoal) c.reminders.notify(done, s.dailyGoal)
            // the next one, tomorrow at the same time
            c.reminders.schedule(s, System.currentTimeMillis() + 120_000)
        }
        return Result.success()
    }
}
