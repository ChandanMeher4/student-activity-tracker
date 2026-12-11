package com.example.project

import com.example.project.gamification.GamificationEngine
import com.example.project.model.StudentProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamificationEngineTest {

    @Test
    fun firstActivityStartsStreakAtOneAndAwardsXp() {
        val initial = StudentProfile(totalXp = 0, gems = 50, currentStreak = 0, streakFreezes = 1)
        val outcome = GamificationEngine.applyActivity(
            profile = initial,
            xpEarned = 25,
            gemsEarned = 5,
            todayDateKey = "2026-12-11"
        )
        assertEquals(1, outcome.updatedProfile.currentStreak)
        assertEquals(1, outcome.updatedProfile.longestStreak)
        assertEquals(25, outcome.updatedProfile.totalXp)
        assertEquals(25, outcome.updatedProfile.todayXp)
        assertEquals(55, outcome.updatedProfile.gems)
        assertTrue(outcome.streakChanged)
        assertFalse(outcome.freezeConsumed)
    }

    @Test
    fun consecutiveDayIncrementsStreakAndDailyGoalGrantsBonusGems() {
        val day1 = StudentProfile(
            totalXp = 30,
            gems = 50,
            currentStreak = 1,
            longestStreak = 1,
            lastActiveDate = "2026-12-10",
            todayXp = 30,
            todayDate = "2026-12-10",
            dailyXpGoal = 50
        )
        val outcome = GamificationEngine.applyActivity(
            profile = day1,
            xpEarned = 50,
            gemsEarned = 5,
            todayDateKey = "2026-12-11"
        )
        assertEquals(2, outcome.updatedProfile.currentStreak)
        assertEquals(2, outcome.updatedProfile.longestStreak)
        assertEquals(50, outcome.updatedProfile.todayXp)
        assertTrue(outcome.dailyGoalJustReached)
        // 50 + 5 activity + 10 daily goal bonus
        assertEquals(65, outcome.updatedProfile.gems)
    }

    @Test
    fun missedOneDayUsesStreakFreezeAndPreservesStreak() {
        val profile = StudentProfile(
            totalXp = 120,
            gems = 20,
            currentStreak = 4,
            longestStreak = 4,
            streakFreezes = 1,
            lastActiveDate = "2026-12-09",
            todayXp = 20,
            todayDate = "2026-12-09"
        )
        val outcome = GamificationEngine.applyActivity(
            profile = profile,
            xpEarned = 20,
            gemsEarned = 5,
            todayDateKey = "2026-12-11"
        )
        assertTrue(outcome.freezeConsumed)
        assertEquals(5, outcome.updatedProfile.currentStreak)
        assertEquals(0, outcome.updatedProfile.streakFreezes)
    }

    @Test
    fun missedMultipleDaysResetsStreakToOne() {
        val profile = StudentProfile(
            currentStreak = 5,
            longestStreak = 5,
            streakFreezes = 2,
            lastActiveDate = "2026-12-05"
        )
        val outcome = GamificationEngine.applyActivity(
            profile = profile,
            xpEarned = 15,
            gemsEarned = 5,
            todayDateKey = "2026-12-11"
        )
        assertFalse(outcome.freezeConsumed)
        assertEquals(1, outcome.updatedProfile.currentStreak)
        assertEquals(5, outcome.updatedProfile.longestStreak)
        assertEquals(2, outcome.updatedProfile.streakFreezes)
    }

    @Test
    fun levelInfoScalesSmoothly() {
        val lvl1 = GamificationEngine.levelInfo(50)
        assertEquals(1, lvl1.level)
        assertEquals(50, lvl1.progressPercent)

        val lvl2 = GamificationEngine.levelInfo(100)
        assertEquals(2, lvl2.level)
        assertEquals("Explorer", lvl2.rankTitle)
        assertEquals(0, lvl2.xpIntoLevel)
        assertEquals(150, lvl2.xpForNextLevel)
    }

    @Test
    fun buyStreakFreezeChecksGemsAndCap() {
        val poor = StudentProfile(gems = 30, streakFreezes = 1)
        val (unchanged, msg1) = GamificationEngine.buyStreakFreeze(poor)
        assertEquals(1, unchanged.streakFreezes)
        assertTrue(msg1.contains("Need"))

        val rich = StudentProfile(gems = 120, streakFreezes = 1)
        val (bought, _) = GamificationEngine.buyStreakFreeze(rich)
        assertEquals(2, bought.streakFreezes)
        assertEquals(70, bought.gems)
    }
}
