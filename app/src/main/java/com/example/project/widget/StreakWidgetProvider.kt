package com.example.project.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.project.MainActivity
import com.example.project.R
import com.example.project.data.ProfileStore
import com.example.project.data.StudyFlowRepository
import com.example.project.gamification.GamificationEngine

class StreakWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == StudyFlowRepository.ACTION_WIDGET_REFRESH ||
            intent.action == Intent.ACTION_DATE_CHANGED
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, StreakWidgetProvider::class.java)
            )
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }
    }

    companion object {
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val profile = GamificationEngine.normalizeForToday(
                ProfileStore(context).load(),
                ProfileStore.todayDateKey()
            )
            val level = GamificationEngine.levelInfo(profile.totalXp)
            val goalPct = if (profile.dailyXpGoal > 0) {
                ((profile.todayXp * 100) / profile.dailyXpGoal).coerceIn(0, 100)
            } else 0
            val goalReached = profile.todayXp >= profile.dailyXpGoal

            val streakLabel = if (profile.currentStreak == 1) {
                "1 Day Streak"
            } else {
                "${profile.currentStreak} Day Streak"
            }

            val subtitle = when {
                goalReached -> "Daily goal complete! Keep soaring ✨"
                profile.currentStreak > 0 -> "Don't break your ${profile.currentStreak}-day flame!"
                else -> "Complete a task to spark your streak!"
            }

            val badgeText = if (goalReached) {
                "Done ✓"
            } else {
                "${profile.todayXp}/${profile.dailyXpGoal} XP"
            }

            val footerText =
                "Lv.${level.level} ${level.rankTitle} • ${profile.totalXp} XP • ❄️ ${profile.streakFreezes}"

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val views = RemoteViews(context.packageName, R.layout.widget_streak).apply {
                setTextViewText(R.id.widgetFlame, if (profile.currentStreak > 0) "🔥" else "✨")
                setTextViewText(R.id.widgetStreakCount, streakLabel)
                setTextViewText(R.id.widgetSubtitle, subtitle)
                setTextViewText(R.id.widgetGoalBadge, badgeText)
                setProgressBar(R.id.widgetProgressBar, 100, goalPct, false)
                setTextViewText(R.id.widgetFooter, footerText)
                setOnClickPendingIntent(R.id.widgetRoot, pendingIntent)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
