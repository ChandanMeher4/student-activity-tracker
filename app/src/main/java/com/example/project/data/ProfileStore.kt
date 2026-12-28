package com.example.project.data

import android.content.Context
import android.content.SharedPreferences
import com.example.project.model.StudentProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProfileStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("studyflow_profile", Context.MODE_PRIVATE)

    fun load(): StudentProfile {
        val today = todayDateKey()
        val storedToday = prefs.getString("today_date", today) ?: today
        val todayXp = if (storedToday == today) prefs.getInt("today_xp", 0) else 0
        return StudentProfile(
            name = prefs.getString("name", "Student") ?: "Student",
            targetGoal = prefs.getString("target_goal", "Full-Stack Developer") ?: "Full-Stack Developer",
            dailyXpGoal = prefs.getInt("daily_xp_goal", 50),
            totalXp = prefs.getInt("total_xp", 0),
            gems = prefs.getInt("gems", 50),
            currentStreak = prefs.getInt("current_streak", 0),
            longestStreak = prefs.getInt("longest_streak", 0),
            streakFreezes = prefs.getInt("streak_freezes", 1),
            lastActiveDate = prefs.getString("last_active_date", "") ?: "",
            todayXp = todayXp,
            todayDate = today,
            leetcodeHandle = prefs.getString("leetcode_handle", "") ?: "",
            leetcodeRating = prefs.getInt("leetcode_rating", 0),
            leetcodeSolved = prefs.getInt("leetcode_solved", 0),
            leetcodeEasy = prefs.getInt("leetcode_easy", 0),
            leetcodeMedium = prefs.getInt("leetcode_medium", 0),
            leetcodeHard = prefs.getInt("leetcode_hard", 0),
            leetcodeTopTags = prefs.getString("leetcode_top_tags", "") ?: "",
            leetcodeLastSynced = prefs.getLong("leetcode_last_synced", 0L),
            codechefHandle = prefs.getString("codechef_handle", "") ?: "",
            codechefRating = prefs.getInt("codechef_rating", 0),
            codechefStars = prefs.getString("codechef_stars", "") ?: "",
            codechefHighestRating = prefs.getInt("codechef_highest_rating", 0),
            codechefSolved = prefs.getInt("codechef_solved", 0),
            codechefLastSynced = prefs.getLong("codechef_last_synced", 0L),
            customGeminiKey = prefs.getString("custom_gemini_key", "") ?: "",
            remindersEnabled = prefs.getBoolean("reminders_enabled", true),
            reminderHour = prefs.getInt("reminder_hour", 20),
            lastNotifiedStreakDate = prefs.getString("last_notified_streak_date", "") ?: "",
            lastNotifiedDeadlineDate = prefs.getString("last_notified_deadline_date", "") ?: ""
        )
    }

    fun save(profile: StudentProfile) {
        prefs.edit()
            .putString("name", profile.name)
            .putString("target_goal", profile.targetGoal)
            .putInt("daily_xp_goal", profile.dailyXpGoal)
            .putInt("total_xp", profile.totalXp)
            .putInt("gems", profile.gems)
            .putInt("current_streak", profile.currentStreak)
            .putInt("longest_streak", profile.longestStreak)
            .putInt("streak_freezes", profile.streakFreezes)
            .putString("last_active_date", profile.lastActiveDate)
            .putInt("today_xp", profile.todayXp)
            .putString("today_date", profile.todayDate)
            .putString("leetcode_handle", profile.leetcodeHandle)
            .putInt("leetcode_rating", profile.leetcodeRating)
            .putInt("leetcode_solved", profile.leetcodeSolved)
            .putInt("leetcode_easy", profile.leetcodeEasy)
            .putInt("leetcode_medium", profile.leetcodeMedium)
            .putInt("leetcode_hard", profile.leetcodeHard)
            .putString("leetcode_top_tags", profile.leetcodeTopTags)
            .putLong("leetcode_last_synced", profile.leetcodeLastSynced)
            .putString("codechef_handle", profile.codechefHandle)
            .putInt("codechef_rating", profile.codechefRating)
            .putString("codechef_stars", profile.codechefStars)
            .putInt("codechef_highest_rating", profile.codechefHighestRating)
            .putInt("codechef_solved", profile.codechefSolved)
            .putLong("codechef_last_synced", profile.codechefLastSynced)
            .putString("custom_gemini_key", profile.customGeminiKey)
            .putBoolean("reminders_enabled", profile.remindersEnabled)
            .putInt("reminder_hour", profile.reminderHour)
            .putString("last_notified_streak_date", profile.lastNotifiedStreakDate)
            .putString("last_notified_deadline_date", profile.lastNotifiedDeadlineDate)
            .apply()
    }

    companion object {
        fun todayDateKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
