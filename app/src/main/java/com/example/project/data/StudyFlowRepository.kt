package com.example.project.data

import android.content.Context
import android.content.Intent
import com.example.project.gamification.GamificationEngine
import com.example.project.model.ActivityLog
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.BadgeState
import com.example.project.model.ChatMessage
import com.example.project.model.DashboardSnapshot
import com.example.project.model.ScheduleItem
import com.example.project.model.StudentProfile
import com.example.project.model.TaskItem
import com.example.project.notifications.NotificationHelper
import com.example.project.notifications.ReminderEvaluator
import com.example.project.notifications.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class StudyFlowRepository(private val appContext: Context) {

    private val db = StudyFlowDbHelper(appContext)
    private val profileStore = ProfileStore(appContext)

    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<DashboardSnapshot> = _snapshot.asStateFlow()

    @Synchronized
    fun refresh(banner: String = "") {
        _snapshot.value = buildSnapshot(banner)
        notifyWidgets()
    }

    @Synchronized
    fun addTask(title: String, category: String = "Study", xpReward: Int = 15) {
        db.insertTask(
            TaskItem(
                title = title.trim(),
                category = category.trim().ifEmpty { "Study" },
                xpReward = xpReward.coerceIn(5, 100)
            )
        )
        refresh()
    }

    @Synchronized
    fun toggleTask(task: TaskItem, completed: Boolean): String {
        db.updateTaskCompleted(task.id, completed)
        val banner = if (completed && !task.isCompleted) {
            recordActivityInternal(
                title = "Completed task: ${task.title}",
                category = task.category,
                durationMinutes = 15,
                xpEarned = task.xpReward,
                gemsEarned = 5
            )
        } else {
            ""
        }
        refresh(banner)
        return banner
    }

    @Synchronized
    fun deleteTask(taskId: Long) {
        db.deleteTask(taskId)
        refresh()
    }

    @Synchronized
    fun logStudyActivity(title: String, category: String, durationMinutes: Int): String {
        val safeMins = durationMinutes.coerceIn(5, 600)
        val xp = ((safeMins / 10) * 5 + 10).coerceIn(10, 100)
        val gems = (safeMins / 20).coerceIn(3, 25)
        val banner = recordActivityInternal(
            title = title.trim(),
            category = category.trim().ifEmpty { "Study" },
            durationMinutes = safeMins,
            xpEarned = xp,
            gemsEarned = gems
        )
        refresh(banner)
        return banner
    }

    @Synchronized
    fun addScheduleItem(timeSlot: String, title: String, tag: String) {
        db.insertScheduleItem(
            ScheduleItem(
                timeSlot = timeSlot.trim(),
                title = title.trim(),
                tag = tag.trim().ifEmpty { "Study" }
            )
        )
        refresh()
    }

    @Synchronized
    fun toggleScheduleItem(item: ScheduleItem, completed: Boolean): String {
        db.toggleScheduleItem(item.id, completed)
        val banner = if (completed && !item.isCompleted) {
            recordActivityInternal(
                title = "Attended: ${item.title}",
                category = item.tag,
                durationMinutes = 45,
                xpEarned = 20,
                gemsEarned = 5
            )
        } else {
            ""
        }
        refresh(banner)
        return banner
    }

    @Synchronized
    fun deleteScheduleItem(id: Long) {
        db.deleteScheduleItem(id)
        refresh()
    }

    @Synchronized
    fun addAssignment(
        title: String,
        subject: String,
        dueDate: String,
        description: String,
        aiPlan: String = ""
    ) {
        val newItem = AssignmentItem(
            title = title.trim(),
            subject = subject.trim().ifEmpty { "General" },
            dueDate = dueDate.trim().ifEmpty { "Soon" },
            description = description.trim(),
            aiPlan = aiPlan.trim()
        )
        db.insertAssignment(newItem)

        val profile = profileStore.load()
        if (profile.remindersEnabled) {
            val urgent = ReminderEvaluator.evaluateDeadlines(
                listOf(newItem),
                ProfileStore.todayDateKey()
            )
            if (urgent != null && urgent.isUrgent) {
                NotificationHelper.showDeadlineNotification(appContext, urgent)
            }
        }
        refresh()
    }

    @Synchronized
    fun updateAssignmentStatus(item: AssignmentItem, status: AssignmentStatus): String {
        db.updateAssignmentStatus(item.id, status)
        val banner = if (status == AssignmentStatus.SUBMITTED && item.status != AssignmentStatus.SUBMITTED) {
            recordActivityInternal(
                title = "Submitted assignment: ${item.title}",
                category = item.subject,
                durationMinutes = 60,
                xpEarned = item.xpReward,
                gemsEarned = 15
            )
        } else {
            ""
        }
        refresh(banner)
        return banner
    }

    @Synchronized
    fun saveAssignmentAiPlan(assignmentId: Long, aiPlan: String) {
        db.updateAssignmentAiPlan(assignmentId, aiPlan)
        refresh()
    }

    @Synchronized
    fun deleteAssignment(id: Long) {
        db.deleteAssignment(id)
        refresh()
    }

    @Synchronized
    fun updateProfileDetails(
        name: String,
        targetGoal: String,
        dailyXpGoal: Int,
        customGeminiKey: String
    ) {
        val current = profileStore.load()
        profileStore.save(
            current.copy(
                name = name.trim().ifEmpty { "Student" },
                targetGoal = targetGoal.trim().ifEmpty { "Full-Stack Developer" },
                dailyXpGoal = dailyXpGoal.coerceIn(10, 500),
                customGeminiKey = customGeminiKey.trim()
            )
        )
        refresh("Profile updated!")
    }

    @Synchronized
    fun saveLeetCodeStats(
        handle: String,
        rating: Int,
        solved: Int,
        easy: Int,
        medium: Int,
        hard: Int,
        topTags: String
    ) {
        val current = profileStore.load()
        val updated = current.copy(
            leetcodeHandle = handle.trim(),
            leetcodeRating = rating.coerceAtLeast(0),
            leetcodeSolved = solved.coerceAtLeast(0),
            leetcodeEasy = easy.coerceAtLeast(0),
            leetcodeMedium = medium.coerceAtLeast(0),
            leetcodeHard = hard.coerceAtLeast(0),
            leetcodeTopTags = topTags.trim(),
            leetcodeLastSynced = System.currentTimeMillis()
        )
        profileStore.save(updated)
        evaluateAndStoreBadges(updated)
        refresh("LeetCode profile saved!")
    }

    @Synchronized
    fun saveCodeChefStats(
        handle: String,
        rating: Int,
        stars: String,
        highestRating: Int,
        solved: Int
    ) {
        val current = profileStore.load()
        val updated = current.copy(
            codechefHandle = handle.trim(),
            codechefRating = rating.coerceAtLeast(0),
            codechefStars = stars.trim(),
            codechefHighestRating = highestRating.coerceAtLeast(rating),
            codechefSolved = solved.coerceAtLeast(0),
            codechefLastSynced = System.currentTimeMillis()
        )
        profileStore.save(updated)
        evaluateAndStoreBadges(updated)
        refresh("CodeChef profile saved!")
    }

    @Synchronized
    fun buyStreakFreeze(): String {
        val current = profileStore.load()
        val (updated, message) = GamificationEngine.buyStreakFreeze(current)
        profileStore.save(updated)
        refresh(message)
        return message
    }

    @Synchronized
    fun updateReminderSettings(enabled: Boolean, reminderHour: Int) {
        val current = profileStore.load()
        val updated = current.copy(
            remindersEnabled = enabled,
            reminderHour = reminderHour.coerceIn(7, 22)
        )
        profileStore.save(updated)
        ReminderScheduler.schedule(appContext)
        refresh()
    }

    @Synchronized
    fun addChatMessage(isUser: Boolean, content: String, sourceLabel: String = "") {
        db.insertChatMessage(
            ChatMessage(
                isUser = isUser,
                content = content,
                sourceLabel = sourceLabel
            )
        )
        refresh()
    }

    @Synchronized
    fun clearChat() {
        db.clearChatMessages()
        db.insertChatMessage(
            ChatMessage(
                isUser = false,
                content = "Fresh conversation started! Ask about your LeetCode/CodeChef rating, a career roadmap, or any assignment.",
                sourceLabel = "StudyFlow Guide"
            )
        )
        refresh()
    }

    private fun recordActivityInternal(
        title: String,
        category: String,
        durationMinutes: Int,
        xpEarned: Int,
        gemsEarned: Int
    ): String {
        val today = ProfileStore.todayDateKey()
        db.insertActivityLog(
            ActivityLog(
                title = title,
                category = category,
                durationMinutes = durationMinutes,
                xpEarned = xpEarned,
                dateKey = today
            )
        )
        val currentProfile = profileStore.load()
        val outcome = GamificationEngine.applyActivity(
            profile = currentProfile,
            xpEarned = xpEarned,
            gemsEarned = gemsEarned,
            todayDateKey = today
        )
        profileStore.save(outcome.updatedProfile)
        val unlockedNow = evaluateAndStoreBadges(outcome.updatedProfile)

        return buildString {
            append("+$xpEarned XP, +$gemsEarned pts")
            if (outcome.streakChanged) {
                append(" • ${outcome.updatedProfile.currentStreak}-day streak")
            }
            if (outcome.freezeConsumed) {
                append(" • Streak Freeze applied")
            }
            if (outcome.dailyGoalJustReached) {
                append(" • Daily goal reached (+10 bonus pts)")
            }
            if (unlockedNow.isNotEmpty()) {
                if (outcome.updatedProfile.remindersEnabled) {
                    NotificationHelper.showMilestoneNotification(
                        context = appContext,
                        title = "Milestone Unlocked: ${unlockedNow.first()}",
                        message = "Earned ${unlockedNow.joinToString(", ")}. Keep your streak going."
                    )
                }
                append(" • Badge unlocked: ${unlockedNow.joinToString(", ")}")
            }
        }
    }

    private fun evaluateAndStoreBadges(profile: StudentProfile): List<String> {
        val tasks = db.getAllTasks()
        val assignments = db.getAllAssignments()
        val logs = db.getAllActivityLogs()
        val eligible = GamificationEngine.eligibleBadgeIds(
            profile = profile,
            completedTasksCount = tasks.count { it.isCompleted },
            submittedAssignmentsCount = assignments.count { it.status == AssignmentStatus.SUBMITTED },
            totalActivitiesCount = logs.size
        )
        val now = System.currentTimeMillis()
        val newlyUnlocked = mutableListOf<String>()
        for (def in GamificationEngine.ALL_BADGES) {
            if (def.id in eligible && db.markBadgeUnlocked(def.id, now)) {
                newlyUnlocked += def.title
            }
        }
        return newlyUnlocked
    }

    private fun buildSnapshot(banner: String = ""): DashboardSnapshot {
        val profile = GamificationEngine.normalizeForToday(
            profileStore.load(),
            ProfileStore.todayDateKey()
        )
        val tasks = db.getAllTasks()
        val assignments = db.getAllAssignments()
        val schedule = db.getAllScheduleItems()
        val logs = db.getAllActivityLogs()
        val chat = db.getAllChatMessages()
        val unlockedMap = db.getUnlockedBadges()
        val badges = GamificationEngine.ALL_BADGES.map { def ->
            val ts = unlockedMap[def.id]
            BadgeState(
                definition = def,
                isUnlocked = ts != null,
                unlockedAt = ts ?: 0L
            )
        }
        return DashboardSnapshot(
            profile = profile,
            levelInfo = GamificationEngine.levelInfo(profile.totalXp),
            tasks = tasks,
            assignments = assignments,
            scheduleItems = schedule,
            activityLogs = logs,
            badges = badges,
            chatMessages = chat,
            lastRewardBanner = banner
        )
    }

    private fun notifyWidgets() {
        val intent = Intent(ACTION_WIDGET_REFRESH).apply {
            setPackage(appContext.packageName)
        }
        appContext.sendBroadcast(intent)
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.example.project.ACTION_WIDGET_REFRESH"
    }
}
