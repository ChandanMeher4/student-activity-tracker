package com.example.project.notifications

import com.example.project.gamification.GamificationEngine
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.StudentProfile
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class AlertPayload(
    val title: String,
    val message: String,
    val isUrgent: Boolean = false
)

object ReminderEvaluator {

    fun evaluateStreakReminder(
        profile: StudentProfile,
        todayDateKey: String,
        currentHour: Int,
        ignoreTimeWindow: Boolean = false
    ): AlertPayload? {
        val normalized = GamificationEngine.normalizeForToday(profile, todayDateKey)
        if (!normalized.remindersEnabled && !ignoreTimeWindow) return null

        val remainingXp = (normalized.dailyXpGoal - normalized.todayXp).coerceAtLeast(0)
        if (remainingXp == 0 && !ignoreTimeWindow) return null
        if (!ignoreTimeWindow && currentHour < normalized.reminderHour) return null

        if (remainingXp == 0) {
            return AlertPayload(
                title = "${normalized.currentStreak}-day streak secured",
                message = "Today's ${normalized.dailyXpGoal} XP target is complete. Keep building momentum.",
                isUrgent = false
            )
        }

        val freezeNote = if (normalized.streakFreezes > 0) {
            " (${normalized.streakFreezes} Streak Freeze ready)"
        } else {
            ""
        }

        return when {
            normalized.currentStreak > 0 && normalized.todayXp == 0 && currentHour >= 21 -> AlertPayload(
                title = "Protect your ${normalized.currentStreak}-day streak",
                message = "Complete 1 quick task or log a 15-minute session before midnight.$freezeNote",
                isUrgent = true
            )
            normalized.currentStreak > 0 && normalized.todayXp == 0 -> AlertPayload(
                title = "Keep your ${normalized.currentStreak}-day streak alive",
                message = "You still need ${normalized.dailyXpGoal} XP today. One task locks it in.$freezeNote",
                isUrgent = true
            )
            normalized.todayXp > 0 -> AlertPayload(
                title = "Only $remainingXp XP left for today's goal",
                message = "Finish strong to earn your +10 daily bonus points.",
                isUrgent = false
            )
            else -> AlertPayload(
                title = "Start your StudyFlow streak today",
                message = "Log 15 minutes of study or complete a task to kick off Day 1.",
                isUrgent = false
            )
        }
    }

    fun evaluateDeadlines(
        assignments: List<AssignmentItem>,
        todayDateKey: String,
        includeFarPreview: Boolean = false
    ): AlertPayload? {
        val pending = assignments.filter { it.status != AssignmentStatus.SUBMITTED }
        if (pending.isEmpty()) return null

        val dueMatches = pending.mapNotNull { item ->
            val parsedKey = parseDueDateToKey(item.dueDate, todayDateKey) ?: return@mapNotNull null
            val daysLeft = GamificationEngine.daysBetween(todayDateKey, parsedKey)
            if (daysLeft in -3..3) item to daysLeft else null
        }.sortedBy { it.second }

        if (dueMatches.isNotEmpty()) {
            val (topItem, daysLeft) = dueMatches.first()
            val extraCount = dueMatches.size - 1
            val extraText = if (extraCount > 0) " (+$extraCount more upcoming)" else ""

            val duePhrase = when {
                daysLeft < 0 -> "overdue by ${-daysLeft} day(s)"
                daysLeft == 0 -> "due today"
                daysLeft == 1 -> "due tomorrow"
                else -> "due in $daysLeft days"
            }

            return AlertPayload(
                title = "Deadline Alert: ${topItem.title}",
                message = "${topItem.subject} is $duePhrase$extraText. Tap to open Planner and review your action plan.",
                isUrgent = daysLeft <= 1
            )
        }

        if (includeFarPreview) {
            val top = pending.first()
            return AlertPayload(
                title = "${pending.size} pending assignment(s)",
                message = "Next up: ${top.title} (${top.subject}, Due: ${top.dueDate}).",
                isUrgent = false
            )
        }
        return null
    }

    fun parseDueDateToKey(rawDueDate: String, todayDateKey: String): String? {
        val raw = rawDueDate.trim()
        if (raw.isEmpty()) return null
        val lower = raw.lowercase(Locale.US)

        val fmtOut = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayCal = parseCalendar(todayDateKey) ?: Calendar.getInstance()

        if (lower.contains("today")) {
            return fmtOut.format(todayCal.time)
        }
        if (lower.contains("tomorrow")) {
            val tom = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            return fmtOut.format(tom.time)
        }

        val weekdayNames = mapOf(
            "sunday" to Calendar.SUNDAY,
            "monday" to Calendar.MONDAY,
            "tuesday" to Calendar.TUESDAY,
            "wednesday" to Calendar.WEDNESDAY,
            "thursday" to Calendar.THURSDAY,
            "friday" to Calendar.FRIDAY,
            "saturday" to Calendar.SATURDAY
        )
        weekdayNames.entries.firstOrNull { lower.contains(it.key) }?.let { (_, targetDow) ->
            val cal = todayCal.clone() as Calendar
            for (offset in 0..6) {
                if (cal.get(Calendar.DAY_OF_WEEK) == targetDow) {
                    return fmtOut.format(cal.time)
                }
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val normalized = raw
            .replace(Regex("""(\d+)(st|nd|rd|th)\b""", RegexOption.IGNORE_CASE), "$1")
            .replace(",", " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val formatsWithYear = listOf(
            "yyyy-MM-dd",
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "d/M/yyyy",
            "d-M-yyyy",
            "d MMM yyyy",
            "d MMMM yyyy",
            "MMM d yyyy",
            "MMMM d yyyy"
        )
        for (pattern in formatsWithYear) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(normalized)
            }.getOrNull()
            if (parsed != null) return fmtOut.format(parsed)
        }

        val currentYear = todayCal.get(Calendar.YEAR)
        val formatsWithoutYear = listOf("d MMM", "d MMMM", "MMM d", "MMMM d")
        for (pattern in formatsWithoutYear) {
            val parsed = runCatching {
                SimpleDateFormat("$pattern yyyy", Locale.US).apply { isLenient = false }
                    .parse("$normalized $currentYear")
            }.getOrNull()
            if (parsed != null) return fmtOut.format(parsed)
        }

        return null
    }

    private fun parseCalendar(dateKey: String): Calendar? {
        return try {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(dateKey)
                ?: return null
            Calendar.getInstance().apply {
                time = date
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (_: Exception) {
            null
        }
    }
}
