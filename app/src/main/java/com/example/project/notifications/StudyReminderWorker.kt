package com.example.project.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.project.data.ProfileStore
import com.example.project.data.StudyFlowDbHelper
import java.util.Calendar
import java.util.concurrent.TimeUnit

class StudyReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val store = ProfileStore(applicationContext)
        val profile = store.load()
        if (!profile.remindersEnabled) return Result.success()

        val todayKey = ProfileStore.todayDateKey()
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        var updatedProfile = profile

        // 1. Deadline reminders (daily morning/daytime check starting at 8 AM)
        if (currentHour >= 8 && updatedProfile.lastNotifiedDeadlineDate != todayKey) {
            val assignments = StudyFlowDbHelper(applicationContext).getAllAssignments()
            val deadlineAlert = ReminderEvaluator.evaluateDeadlines(assignments, todayKey)
            if (deadlineAlert != null) {
                NotificationHelper.showDeadlineNotification(applicationContext, deadlineAlert)
                updatedProfile = updatedProfile.copy(lastNotifiedDeadlineDate = todayKey)
            }
        }

        // 2. Duolingo-style streak & daily XP goal guard at/after configured reminder hour
        if (updatedProfile.lastNotifiedStreakDate != todayKey) {
            val streakAlert = ReminderEvaluator.evaluateStreakReminder(
                profile = updatedProfile,
                todayDateKey = todayKey,
                currentHour = currentHour
            )
            if (streakAlert != null) {
                NotificationHelper.showStreakNotification(applicationContext, streakAlert)
                updatedProfile = updatedProfile.copy(lastNotifiedStreakDate = todayKey)
            }
        }

        if (updatedProfile != profile) {
            store.save(updatedProfile)
        }

        // Schedule next day's targeted evening streak window
        ReminderScheduler.scheduleTargetedEveningCheck(applicationContext, updatedProfile.reminderHour)
        return Result.success()
    }
}

object ReminderScheduler {

    private const val PERIODIC_WORK_NAME = "studyflow_periodic_reminders"
    private const val TARGETED_WORK_NAME = "studyflow_targeted_evening_reminder"

    fun schedule(context: Context) {
        val profile = ProfileStore(context).load()
        val wm = WorkManager.getInstance(context)

        if (!profile.remindersEnabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(TARGETED_WORK_NAME)
            return
        }

        val periodicRequest = PeriodicWorkRequestBuilder<StudyReminderWorker>(
            2, TimeUnit.HOURS
        ).build()

        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicRequest
        )

        scheduleTargetedEveningCheck(context, profile.reminderHour)
    }

    fun scheduleTargetedEveningCheck(context: Context, reminderHour: Int) {
        val profile = ProfileStore(context).load()
        if (!profile.remindersEnabled) return

        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, reminderHour.coerceIn(7, 22))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val delayMillis = (next.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)

        val oneTimeRequest = OneTimeWorkRequestBuilder<StudyReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            TARGETED_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            oneTimeRequest
        )
    }

    fun sendImmediatePreview(context: Context) {
        val profile = ProfileStore(context).load()
        val todayKey = ProfileStore.todayDateKey()
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val assignments = StudyFlowDbHelper(context).getAllAssignments()

        val streakAlert = ReminderEvaluator.evaluateStreakReminder(
            profile = profile,
            todayDateKey = todayKey,
            currentHour = currentHour,
            ignoreTimeWindow = true
        )
        if (streakAlert != null) {
            NotificationHelper.showStreakNotification(context, streakAlert)
        }

        val deadlineAlert = ReminderEvaluator.evaluateDeadlines(
            assignments = assignments,
            todayDateKey = todayKey,
            includeFarPreview = true
        )
        if (deadlineAlert != null) {
            NotificationHelper.showDeadlineNotification(context, deadlineAlert)
        }
    }
}
