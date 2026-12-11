package com.example.project.gamification

import com.example.project.model.BadgeDefinition
import com.example.project.model.LevelInfo
import com.example.project.model.StudentProfile
import com.example.project.model.WeekDaySlot
import com.example.project.model.WeekDayStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class GamificationOutcome(
    val updatedProfile: StudentProfile,
    val freezeConsumed: Boolean,
    val dailyGoalJustReached: Boolean,
    val streakChanged: Boolean
)

object GamificationEngine {

    const val STREAK_FREEZE_COST_GEMS = 50
    const val MAX_STREAK_FREEZES = 5

    val ALL_BADGES: List<BadgeDefinition> = listOf(
        BadgeDefinition(
            id = "first_spark",
            title = "First Spark",
            description = "Complete your first study task or activity",
            emoji = "✨"
        ),
        BadgeDefinition(
            id = "streak_3",
            title = "3-Day Flame",
            description = "Maintain a 3-day learning streak",
            emoji = "🔥"
        ),
        BadgeDefinition(
            id = "streak_7",
            title = "Week Warrior",
            description = "Reach a 7-day unbroken study streak",
            emoji = "⚡"
        ),
        BadgeDefinition(
            id = "xp_100",
            title = "Century Scholar",
            description = "Earn 100 total XP",
            emoji = "🏅"
        ),
        BadgeDefinition(
            id = "xp_500",
            title = "XP Titan",
            description = "Earn 500 total XP",
            emoji = "🏆"
        ),
        BadgeDefinition(
            id = "assignment_pro",
            title = "Deadline Crusher",
            description = "Submit at least 1 tracked assignment",
            emoji = "📘"
        ),
        BadgeDefinition(
            id = "cp_connected",
            title = "CP Contender",
            description = "Sync or save a LeetCode or CodeChef profile",
            emoji = "💻"
        ),
        BadgeDefinition(
            id = "deep_focus",
            title = "Deep Focus",
            description = "Log 3 or more study/coding sessions",
            emoji = "🎯"
        )
    )

    fun levelInfo(totalXp: Int): LevelInfo {
        val safeXp = totalXp.coerceAtLeast(0)
        // Progressive curve: Level 1 requires 100 XP, Level 2 requires 150 XP, etc.
        var level = 1
        var remaining = safeXp
        var threshold = 100
        while (remaining >= threshold) {
            remaining -= threshold
            level++
            threshold += 50
        }
        val title = when {
            level >= 10 -> "Grandmaster Learner"
            level >= 7 -> "Architect"
            level >= 5 -> "Specialist"
            level >= 3 -> "Builder"
            level == 2 -> "Explorer"
            else -> "Apprentice"
        }
        val pct = ((remaining * 100) / threshold).coerceIn(0, 100)
        return LevelInfo(
            level = level,
            rankTitle = title,
            xpIntoLevel = remaining,
            xpForNextLevel = threshold,
            progressPercent = pct
        )
    }

    fun normalizeForToday(profile: StudentProfile, todayDateKey: String): StudentProfile {
        return if (profile.todayDate == todayDateKey) {
            profile
        } else {
            profile.copy(
                todayXp = 0,
                todayDate = todayDateKey
            )
        }
    }

    fun applyActivity(
        profile: StudentProfile,
        xpEarned: Int,
        gemsEarned: Int,
        todayDateKey: String
    ): GamificationOutcome {
        val base = normalizeForToday(profile, todayDateKey)
        val safeXp = xpEarned.coerceAtLeast(0)
        val safeGems = gemsEarned.coerceAtLeast(0)
        val wasGoalReachedBefore = base.todayXp >= base.dailyXpGoal

        val newTodayXp = base.todayXp + safeXp
        val newTotalXp = base.totalXp + safeXp
        var newGems = base.gems + safeGems

        var newStreak = base.currentStreak
        var newFreezes = base.streakFreezes
        var freezeConsumed = false
        var streakChanged = false

        if (base.lastActiveDate != todayDateKey) {
            val dayGap = daysBetween(base.lastActiveDate, todayDateKey)
            when {
                base.lastActiveDate.isEmpty() || newStreak == 0 -> {
                    newStreak = 1
                    streakChanged = true
                }
                dayGap == 1 -> {
                    newStreak = base.currentStreak + 1
                    streakChanged = true
                }
                dayGap == 2 && base.streakFreezes > 0 -> {
                    newFreezes = base.streakFreezes - 1
                    newStreak = base.currentStreak + 1
                    freezeConsumed = true
                    streakChanged = true
                }
                dayGap < 0 -> {
                    // Clock moved backwards; keep existing streak safely
                    newStreak = base.currentStreak.coerceAtLeast(1)
                }
                else -> {
                    newStreak = 1
                    streakChanged = true
                }
            }
        }

        // Milestone bonus: award 1 free Streak Freeze every 7-day milestone (up to max)
        if (streakChanged && newStreak > 0 && newStreak % 7 == 0 && newFreezes < MAX_STREAK_FREEZES) {
            newFreezes++
        }

        val dailyGoalJustReached = !wasGoalReachedBefore && newTodayXp >= base.dailyXpGoal
        if (dailyGoalJustReached) {
            newGems += 10
        }

        val newLongest = maxOf(base.longestStreak, newStreak)

        val updated = base.copy(
            totalXp = newTotalXp,
            gems = newGems,
            currentStreak = newStreak,
            longestStreak = newLongest,
            streakFreezes = newFreezes,
            lastActiveDate = todayDateKey,
            todayXp = newTodayXp,
            todayDate = todayDateKey
        )
        return GamificationOutcome(
            updatedProfile = updated,
            freezeConsumed = freezeConsumed,
            dailyGoalJustReached = dailyGoalJustReached,
            streakChanged = streakChanged
        )
    }

    fun buyStreakFreeze(profile: StudentProfile): Pair<StudentProfile, String> {
        if (profile.streakFreezes >= MAX_STREAK_FREEZES) {
            return profile to "You already hold the maximum of $MAX_STREAK_FREEZES Streak Freezes."
        }
        if (profile.gems < STREAK_FREEZE_COST_GEMS) {
            return profile to "Need $STREAK_FREEZE_COST_GEMS gems (you have ${profile.gems}). Complete tasks & goals to earn gems!"
        }
        val updated = profile.copy(
            gems = profile.gems - STREAK_FREEZE_COST_GEMS,
            streakFreezes = profile.streakFreezes + 1
        )
        return updated to "Streak Freeze equipped! Your streak is protected for a missed day."
    }

    fun eligibleBadgeIds(
        profile: StudentProfile,
        completedTasksCount: Int,
        submittedAssignmentsCount: Int,
        totalActivitiesCount: Int
    ): Set<String> {
        val unlocked = mutableSetOf<String>()
        if (completedTasksCount >= 1 || totalActivitiesCount >= 1) unlocked += "first_spark"
        if (profile.longestStreak >= 3 || profile.currentStreak >= 3) unlocked += "streak_3"
        if (profile.longestStreak >= 7 || profile.currentStreak >= 7) unlocked += "streak_7"
        if (profile.totalXp >= 100) unlocked += "xp_100"
        if (profile.totalXp >= 500) unlocked += "xp_500"
        if (submittedAssignmentsCount >= 1) unlocked += "assignment_pro"
        if (profile.leetcodeHandle.isNotBlank() || profile.codechefHandle.isNotBlank() ||
            profile.leetcodeSolved > 0 || profile.codechefSolved > 0
        ) {
            unlocked += "cp_connected"
        }
        if (totalActivitiesCount >= 3) unlocked += "deep_focus"
        return unlocked
    }

    fun daysBetween(fromDateKey: String, toDateKey: String): Int {
        if (fromDateKey.isBlank() || toDateKey.isBlank()) return Int.MAX_VALUE
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val d1 = fmt.parse(fromDateKey) ?: return Int.MAX_VALUE
            val d2 = fmt.parse(toDateKey) ?: return Int.MAX_VALUE
            val c1 = Calendar.getInstance().apply {
                time = d1
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val c2 = Calendar.getInstance().apply {
                time = d2
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffMillis = c2.timeInMillis - c1.timeInMillis
            (diffMillis / (24L * 60L * 60L * 1000L)).toInt()
        } catch (_: Exception) {
            Int.MAX_VALUE
        }
    }

    fun weekDaySlots(activeDateKeys: Set<String>, todayDateKey: String): List<WeekDaySlot> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val todayCal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            val parsed = runCatching { fmt.parse(todayDateKey) }.getOrNull()
            if (parsed != null) time = parsed
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val mondayCal = (todayCal.clone() as Calendar).apply {
            val dayOfWeek = get(Calendar.DAY_OF_WEEK)
            val offsetFromMonday = when (dayOfWeek) {
                Calendar.MONDAY -> 0
                Calendar.TUESDAY -> 1
                Calendar.WEDNESDAY -> 2
                Calendar.THURSDAY -> 3
                Calendar.FRIDAY -> 4
                Calendar.SATURDAY -> 5
                Calendar.SUNDAY -> 6
                else -> 0
            }
            add(Calendar.DAY_OF_YEAR, -offsetFromMonday)
        }

        val labels = listOf("M", "T", "W", "T", "F", "S", "S")
        val slots = mutableListOf<WeekDaySlot>()
        for (i in 0 until 7) {
            val dayCal = (mondayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
            val key = fmt.format(dayCal.time)
            val cmp = key.compareTo(todayDateKey)
            val status = when {
                key in activeDateKeys -> WeekDayStatus.DONE
                cmp == 0 -> WeekDayStatus.TODAY_PENDING
                cmp < 0 -> WeekDayStatus.MISSED
                else -> WeekDayStatus.UPCOMING
            }
            slots += WeekDaySlot(shortLabel = labels[i], dateKey = key, status = status)
        }
        return slots
    }
}
