package com.example.project.model

data class TaskItem(
    val id: Long = 0,
    val title: String,
    val category: String = "Study",
    val xpReward: Int = 15,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

enum class AssignmentStatus(val label: String) {
    PENDING("Pending"),
    IN_PROGRESS("In Progress"),
    SUBMITTED("Submitted");

    companion object {
        fun fromRaw(raw: String?): AssignmentStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

data class AssignmentItem(
    val id: Long = 0,
    val title: String,
    val subject: String,
    val dueDate: String,
    val description: String,
    val status: AssignmentStatus = AssignmentStatus.PENDING,
    val aiPlan: String = "",
    val xpReward: Int = 35,
    val createdAt: Long = System.currentTimeMillis()
)

data class ScheduleItem(
    val id: Long = 0,
    val timeSlot: String,
    val title: String,
    val tag: String = "Class",
    val isCompleted: Boolean = false
)

data class ActivityLog(
    val id: Long = 0,
    val title: String,
    val category: String,
    val durationMinutes: Int,
    val xpEarned: Int,
    val dateKey: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: Long = 0,
    val isUser: Boolean,
    val content: String,
    val sourceLabel: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class BadgeDefinition(
    val id: String,
    val title: String,
    val description: String,
    val emoji: String
)

data class BadgeState(
    val definition: BadgeDefinition,
    val isUnlocked: Boolean,
    val unlockedAt: Long = 0L
)

data class StudentProfile(
    val name: String = "Student",
    val targetGoal: String = "Full-Stack Developer",
    val dailyXpGoal: Int = 50,
    val totalXp: Int = 0,
    val gems: Int = 50,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val streakFreezes: Int = 1,
    val lastActiveDate: String = "",
    val todayXp: Int = 0,
    val todayDate: String = "",
    val leetcodeHandle: String = "",
    val leetcodeRating: Int = 0,
    val leetcodeSolved: Int = 0,
    val leetcodeEasy: Int = 0,
    val leetcodeMedium: Int = 0,
    val leetcodeHard: Int = 0,
    val leetcodeTopTags: String = "",
    val leetcodeLastSynced: Long = 0L,
    val codechefHandle: String = "",
    val codechefRating: Int = 0,
    val codechefStars: String = "",
    val codechefHighestRating: Int = 0,
    val codechefSolved: Int = 0,
    val codechefLastSynced: Long = 0L,
    val customGeminiKey: String = "",
    val remindersEnabled: Boolean = true,
    val reminderHour: Int = 20,
    val lastNotifiedStreakDate: String = "",
    val lastNotifiedDeadlineDate: String = ""
)

data class LevelInfo(
    val level: Int,
    val rankTitle: String,
    val xpIntoLevel: Int,
    val xpForNextLevel: Int,
    val progressPercent: Int
)

enum class WeekDayStatus {
    DONE,
    TODAY_PENDING,
    MISSED,
    UPCOMING
}

data class WeekDaySlot(
    val shortLabel: String,
    val dateKey: String,
    val status: WeekDayStatus
)

data class DashboardSnapshot(
    val profile: StudentProfile,
    val levelInfo: LevelInfo,
    val tasks: List<TaskItem>,
    val assignments: List<AssignmentItem>,
    val scheduleItems: List<ScheduleItem>,
    val activityLogs: List<ActivityLog>,
    val badges: List<BadgeState>,
    val chatMessages: List<ChatMessage>,
    val lastRewardBanner: String = ""
)
