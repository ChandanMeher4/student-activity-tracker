package com.example.project.notifications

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
import com.example.project.MainActivity
import com.example.project.R

object NotificationHelper {

    const val CHANNEL_STREAKS = "studyflow_streaks"
    const val CHANNEL_DEADLINES = "studyflow_deadlines"
    const val CHANNEL_MILESTONES = "studyflow_milestones"

    private const val NOTIF_ID_STREAK = 2001
    private const val NOTIF_ID_DEADLINE = 2002
    private const val NOTIF_ID_MILESTONE = 2003

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val streakChannel = NotificationChannel(
            CHANNEL_STREAKS,
            "Streak & Daily Goal Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Evening reminders to protect your daily streak and reach your XP goal."
        }

        val deadlineChannel = NotificationChannel(
            CHANNEL_DEADLINES,
            "Assignment Deadlines",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts for upcoming and due-today college assignments."
        }

        val milestoneChannel = NotificationChannel(
            CHANNEL_MILESTONES,
            "Achievements & Milestones",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Badge unlocks, level-ups, and Streak Freeze milestones."
        }

        manager.createNotificationChannels(listOf(streakChannel, deadlineChannel, milestoneChannel))
    }

    fun showStreakNotification(context: Context, payload: AlertPayload) {
        postNotification(
            context = context,
            channelId = CHANNEL_STREAKS,
            notificationId = NOTIF_ID_STREAK,
            smallIcon = R.drawable.ic_flame,
            title = payload.title,
            message = payload.message,
            targetTab = MainActivity.Tab.HOME
        )
    }

    fun showDeadlineNotification(context: Context, payload: AlertPayload) {
        postNotification(
            context = context,
            channelId = CHANNEL_DEADLINES,
            notificationId = NOTIF_ID_DEADLINE,
            smallIcon = R.drawable.ic_nav_planner,
            title = payload.title,
            message = payload.message,
            targetTab = MainActivity.Tab.PLANNER
        )
    }

    fun showMilestoneNotification(context: Context, title: String, message: String) {
        postNotification(
            context = context,
            channelId = CHANNEL_MILESTONES,
            notificationId = NOTIF_ID_MILESTONE,
            smallIcon = R.drawable.ic_award,
            title = title,
            message = message,
            targetTab = MainActivity.Tab.PROFILE
        )
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        smallIcon: Int,
        title: String,
        message: String,
        targetTab: MainActivity.Tab
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_START_TAB, targetTab.name)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIcon)
            .setColor(ContextCompat.getColor(context, R.color.sf_primary))
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }
}
