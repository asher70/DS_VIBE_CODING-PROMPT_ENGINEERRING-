package com.thewordjourney.app.data.reminders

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
import androidx.work.*
import com.thewordjourney.app.MainActivity
import com.thewordjourney.app.R
import com.thewordjourney.app.TheWordJourneyApp
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

const val REMINDER_CHANNEL_ID = "word_journey_reminders"
const val DAILY_REMINDER_WORK_NAME = "word_journey_daily_reminder"
const val BACKUP_REMINDER_WORK_NAME = "word_journey_backup_reminder"

object ReminderScheduler {

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                REMINDER_CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.reminder_channel_desc)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun scheduleDailyReminder(
        context: Context,
        enabled: Boolean,
        hour: Int,
        minute: Int,
        daysMask: Int,
        soundEnabled: Boolean
    ) {
        val wm = WorkManager.getInstance(context)
        if (!enabled || daysMask == 0) {
            wm.cancelUniqueWork(DAILY_REMINDER_WORK_NAME)
            return
        }
        val delayMinutes = computeDelayUntilNextOccurrenceMinutes(hour, minute, daysMask)
        val input = workDataOf(
            "hour" to hour,
            "minute" to minute,
            "daysMask" to daysMask,
            "soundEnabled" to soundEnabled
        )
        val req = OneTimeWorkRequestBuilder<DailyReadingReminderWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(input)
            .addTag(DAILY_REMINDER_WORK_NAME)
            .build()
        wm.enqueueUniqueWork(DAILY_REMINDER_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    fun scheduleBackupReminder(context: Context, intervalDays: Int) {
        val wm = WorkManager.getInstance(context)
        if (intervalDays <= 0) {
            wm.cancelUniqueWork(BACKUP_REMINDER_WORK_NAME)
            return
        }
        val req = PeriodicWorkRequestBuilder<BackupReminderWorker>(intervalDays.toLong(), TimeUnit.DAYS)
            .setInitialDelay(intervalDays.toLong(), TimeUnit.DAYS)
            .addTag(BACKUP_REMINDER_WORK_NAME)
            .build()
        wm.enqueueUniquePeriodicWork(BACKUP_REMINDER_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun computeDelayUntilNextOccurrenceMinutes(
        hour: Int,
        minute: Int,
        daysMask: Int,
        now: LocalDateTime = LocalDateTime.now()
    ): Long {
        for (offset in 0..7) {
            val candidateDate = now.toLocalDate().plusDays(offset.toLong())
            val bitIndex = when (candidateDate.dayOfWeek) {
                DayOfWeek.MONDAY -> 0
                DayOfWeek.TUESDAY -> 1
                DayOfWeek.WEDNESDAY -> 2
                DayOfWeek.THURSDAY -> 3
                DayOfWeek.FRIDAY -> 4
                DayOfWeek.SATURDAY -> 5
                DayOfWeek.SUNDAY -> 6
            }
            if ((daysMask and (1 shl bitIndex)) == 0) continue
            val candidate = LocalDateTime.of(candidateDate, LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
            if (candidate.isAfter(now)) {
                return Duration.between(now, candidate).toMinutes().coerceAtLeast(1L)
            }
        }
        return 24L * 60L
    }

    fun showNotification(context: Context, id: Int, title: String, message: String, soundEnabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        ensureNotificationChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .setAutoCancel(true)
        if (!soundEnabled) {
            builder.setSilent(true)
        }
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }
}

class DailyReadingReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as TheWordJourneyApp).repository
        val todayRec = repo.db.sessionDao().getConsistencyForDate(LocalDate.now().toString())
        val nextReading = repo.getActiveAssignmentsWithProgress()
            .firstOrNull { it.state != com.thewordjourney.app.data.repository.AssignmentCompletionState.COMPLETED }

        val sound = inputData.getBoolean("soundEnabled", true)
        if (todayRec?.hasReading != true) {
            val text = if (nextReading != null) {
                "Reading ${nextReading.assignment.readingNumber}: ${nextReading.assignment.displayReferences} is ready."
            } else {
                "Take a quiet moment today for your Bible reading."
            }
            ReminderScheduler.showNotification(applicationContext, 1001, "The Word Journey", text, sound)
        }

        // Re-schedule next day strictly offline
        val hour = inputData.getInt("hour", 6)
        val minute = inputData.getInt("minute", 30)
        val mask = inputData.getInt("daysMask", 127)
        ReminderScheduler.scheduleDailyReminder(applicationContext, true, hour, minute, mask, sound)
        return Result.success()
    }
}

class BackupReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as TheWordJourneyApp).repository
        val settings = repo.db.systemDao().getSettings()
        val lastBackup = settings?.lastBackupAtEpochMs
        val days = settings?.backupReminderDays ?: 7
        val due = lastBackup == null || (System.currentTimeMillis() - lastBackup) >= days * 86_400_000L
        if (due && repo.db.progressDao().getTotalCompletedCount() > 0) {
            ReminderScheduler.showNotification(
                applicationContext,
                1002,
                "Backup Reminder — The Word Journey",
                "Export a local ZIP backup to protect your reading history for a future phone.",
                soundEnabled = false
            )
        }
        return Result.success()
    }
}
