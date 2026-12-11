package com.example.project.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.example.project.MainActivity
import com.example.project.R
import com.example.project.data.ProfileStore
import com.example.project.data.StudyFlowDbHelper
import com.example.project.data.StudyFlowRepository
import com.example.project.gamification.GamificationEngine
import com.example.project.model.WeekDayStatus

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

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidget(context, appWidgetManager, appWidgetId)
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
        private val DAY_DOT_IDS = intArrayOf(
            R.id.dayDot0, R.id.dayDot1, R.id.dayDot2, R.id.dayDot3,
            R.id.dayDot4, R.id.dayDot5, R.id.dayDot6
        )
        private val DAY_LABEL_IDS = intArrayOf(
            R.id.dayLbl0, R.id.dayLbl1, R.id.dayLbl2, R.id.dayLbl3,
            R.id.dayLbl4, R.id.dayLbl5, R.id.dayLbl6
        )

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val todayKey = ProfileStore.todayDateKey()
            val profile = GamificationEngine.normalizeForToday(
                ProfileStore(context).load(),
                todayKey
            )
            val activeDates = StudyFlowDbHelper(context).getDistinctActivityDateKeys()
            val weekSlots = GamificationEngine.weekDaySlots(activeDates, todayKey)

            val level = GamificationEngine.levelInfo(profile.totalXp)
            val goalPct = if (profile.dailyXpGoal > 0) {
                ((profile.todayXp * 100) / profile.dailyXpGoal).coerceIn(0, 100)
            } else 0

            val activeToday = profile.todayXp > 0 || todayKey in activeDates
            val goalReached = profile.todayXp >= profile.dailyXpGoal

            val streakUnit = if (profile.currentStreak == 1) "DAY STREAK" else "DAYS STREAK"
            val subtitle = when {
                goalReached -> "Daily goal complete • Lv.${level.level} ${level.rankTitle}"
                activeToday -> "Active today • ${(profile.dailyXpGoal - profile.todayXp).coerceAtLeast(0)} XP to goal"
                profile.currentStreak > 0 -> "Extend your ${profile.currentStreak}-day streak today"
                else -> "Complete one task to start your streak"
            }

            val badgeText = when {
                goalReached -> "DONE"
                activeToday -> "${profile.todayXp}/${profile.dailyXpGoal} XP"
                else -> "0/${profile.dailyXpGoal} XP"
            }

            val openHomeIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_START_TAB, MainActivity.Tab.HOME.name)
            }
            val openHomePending = PendingIntent.getActivity(
                context,
                1001,
                openHomeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openTutorIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_START_TAB, MainActivity.Tab.TUTOR.name)
            }
            val openTutorPending = PendingIntent.getActivity(
                context,
                1002,
                openTutorIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val freezeLabel = if (profile.streakFreezes == 1) "Freeze" else "Freezes"
            val views = RemoteViews(context.packageName, R.layout.widget_streak).apply {
                setInt(
                    R.id.widgetRoot,
                    "setBackgroundResource",
                    if (activeToday) R.drawable.bg_widget_active else R.drawable.bg_widget_pending
                )
                setImageViewResource(
                    R.id.widgetMascot,
                    if (activeToday) R.drawable.ic_widget_flame_lit else R.drawable.ic_widget_flame_idle
                )
                setTextViewText(R.id.widgetStreakNumber, profile.currentStreak.toString())
                setTextViewText(R.id.widgetStreakUnit, streakUnit)
                setTextViewText(R.id.widgetSubtitle, subtitle)
                setTextViewText(R.id.widgetGoalBadge, badgeText)
                setTextViewText(
                    R.id.widgetFreezeText,
                    "${profile.streakFreezes} $freezeLabel • ${profile.totalXp} XP"
                )
                setProgressBar(R.id.widgetProgressBar, 100, goalPct, false)
                setTextViewText(
                    R.id.widgetCtaBtn,
                    if (activeToday) "Mentor" else "Start"
                )

                weekSlots.forEachIndexed { idx, slot ->
                    if (idx < DAY_DOT_IDS.size) {
                        val dotId = DAY_DOT_IDS[idx]
                        val lblId = DAY_LABEL_IDS[idx]
                        setTextViewText(lblId, slot.shortLabel)
                        when (slot.status) {
                            WeekDayStatus.DONE -> {
                                setInt(dotId, "setBackgroundResource", R.drawable.bg_widget_day_done)
                                setTextViewText(dotId, "✓")
                            }
                            WeekDayStatus.TODAY_PENDING -> {
                                setInt(dotId, "setBackgroundResource", R.drawable.bg_widget_day_today)
                                setTextViewText(dotId, "•")
                            }
                            WeekDayStatus.MISSED, WeekDayStatus.UPCOMING -> {
                                setInt(dotId, "setBackgroundResource", R.drawable.bg_widget_day_muted)
                                setTextViewText(dotId, "")
                            }
                        }
                    }
                }

                setOnClickPendingIntent(R.id.widgetRoot, openHomePending)
                setOnClickPendingIntent(
                    R.id.widgetCtaBtn,
                    if (activeToday) openTutorPending else openHomePending
                )
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
