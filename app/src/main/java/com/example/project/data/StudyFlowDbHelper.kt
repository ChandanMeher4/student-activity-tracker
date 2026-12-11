package com.example.project.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.project.model.ActivityLog
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.ChatMessage
import com.example.project.model.ScheduleItem
import com.example.project.model.TaskItem

class StudyFlowDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TASKS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                category TEXT NOT NULL,
                xp_reward INTEGER NOT NULL,
                is_completed INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_ASSIGNMENTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                subject TEXT NOT NULL,
                due_date TEXT NOT NULL,
                description TEXT NOT NULL,
                status TEXT NOT NULL,
                ai_plan TEXT NOT NULL DEFAULT '',
                xp_reward INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_SCHEDULE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                time_slot TEXT NOT NULL,
                title TEXT NOT NULL,
                tag TEXT NOT NULL,
                is_completed INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_ACTIVITIES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                category TEXT NOT NULL,
                duration_minutes INTEGER NOT NULL,
                xp_earned INTEGER NOT NULL,
                date_key TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_CHAT (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                is_user INTEGER NOT NULL,
                content TEXT NOT NULL,
                source_label TEXT NOT NULL DEFAULT '',
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_BADGES (
                badge_id TEXT PRIMARY KEY,
                unlocked_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        seedStarterData(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_TASKS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_ASSIGNMENTS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_SCHEDULE")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_ACTIVITIES")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_CHAT")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_BADGES")
        onCreate(db)
    }

    private fun seedStarterData(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        val starterTasks = listOf(
            Triple("Complete DSA assignment", "DSA", 20),
            Triple("Revise DBMS Unit 2", "DBMS", 15),
            Triple("Practice Kotlin basics", "Mobile Dev", 15),
            Triple("Prepare for OS quiz", "OS", 15)
        )
        starterTasks.forEachIndexed { idx, (title, cat, xp) ->
            val cv = ContentValues().apply {
                put("title", title)
                put("category", cat)
                put("xp_reward", xp)
                put("is_completed", 0)
                put("created_at", now + idx)
            }
            db.insert(TABLE_TASKS, null, cv)
        }

        val starterSchedule = listOf(
            Triple("09:00 AM", "Data Structures & Algorithms", "DSA"),
            Triple("11:00 AM", "Database Management Systems", "DBMS"),
            Triple("02:00 PM", "Operating Systems Lab", "OS")
        )
        starterSchedule.forEach { (time, title, tag) ->
            val cv = ContentValues().apply {
                put("time_slot", time)
                put("title", title)
                put("tag", tag)
                put("is_completed", 0)
            }
            db.insert(TABLE_SCHEDULE, null, cv)
        }

        val starterAssignments = listOf(
            AssignmentItem(
                title = "Implement Binary Search Tree & Traversals",
                subject = "Data Structures",
                dueDate = "Friday",
                description = "Build insert, delete, search, inorder/level-order traversal in Kotlin or C++ with complexity analysis.",
                status = AssignmentStatus.IN_PROGRESS,
                xpReward = 40,
                createdAt = now
            ),
            AssignmentItem(
                title = "REST API Mini-Project with Auth",
                subject = "Web / Full-Stack",
                dueDate = "Next Monday",
                description = "Create a CRUD API with user signup/login, input validation, and clean README documentation.",
                status = AssignmentStatus.PENDING,
                xpReward = 45,
                createdAt = now + 1
            )
        )
        starterAssignments.forEach { item ->
            val cv = ContentValues().apply {
                put("title", item.title)
                put("subject", item.subject)
                put("due_date", item.dueDate)
                put("description", item.description)
                put("status", item.status.name)
                put("ai_plan", "")
                put("xp_reward", item.xpReward)
                put("created_at", item.createdAt)
            }
            db.insert(TABLE_ASSIGNMENTS, null, cv)
        }

        val welcomeMsg = ContentValues().apply {
            put("is_user", 0)
            put("content", "Hi! I'm your StudyFlow AI Tutor. Sync your LeetCode or CodeChef handle in Profile, or ask me anything—like how to raise your CP rating, plan a Full-Stack roadmap, or break down an assignment!")
            put("source_label", "StudyFlow Guide")
            put("timestamp", now)
        }
        db.insert(TABLE_CHAT, null, welcomeMsg)
    }

    // ---- Tasks ----
    fun getAllTasks(): List<TaskItem> {
        val list = mutableListOf<TaskItem>()
        readableDatabase.rawQuery(
            "SELECT id, title, category, xp_reward, is_completed, created_at FROM $TABLE_TASKS ORDER BY is_completed ASC, created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += TaskItem(
                    id = c.getLong(0),
                    title = c.getString(1),
                    category = c.getString(2),
                    xpReward = c.getInt(3),
                    isCompleted = c.getInt(4) == 1,
                    createdAt = c.getLong(5)
                )
            }
        }
        return list
    }

    fun insertTask(item: TaskItem): Long {
        val cv = ContentValues().apply {
            put("title", item.title)
            put("category", item.category)
            put("xp_reward", item.xpReward)
            put("is_completed", if (item.isCompleted) 1 else 0)
            put("created_at", item.createdAt)
        }
        return writableDatabase.insert(TABLE_TASKS, null, cv)
    }

    fun updateTaskCompleted(id: Long, completed: Boolean) {
        val cv = ContentValues().apply { put("is_completed", if (completed) 1 else 0) }
        writableDatabase.update(TABLE_TASKS, cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteTask(id: Long) {
        writableDatabase.delete(TABLE_TASKS, "id = ?", arrayOf(id.toString()))
    }

    // ---- Assignments ----
    fun getAllAssignments(): List<AssignmentItem> {
        val list = mutableListOf<AssignmentItem>()
        readableDatabase.rawQuery(
            "SELECT id, title, subject, due_date, description, status, ai_plan, xp_reward, created_at FROM $TABLE_ASSIGNMENTS ORDER BY created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += AssignmentItem(
                    id = c.getLong(0),
                    title = c.getString(1),
                    subject = c.getString(2),
                    dueDate = c.getString(3),
                    description = c.getString(4),
                    status = AssignmentStatus.fromRaw(c.getString(5)),
                    aiPlan = c.getString(6) ?: "",
                    xpReward = c.getInt(7),
                    createdAt = c.getLong(8)
                )
            }
        }
        return list
    }

    fun insertAssignment(item: AssignmentItem): Long {
        val cv = ContentValues().apply {
            put("title", item.title)
            put("subject", item.subject)
            put("due_date", item.dueDate)
            put("description", item.description)
            put("status", item.status.name)
            put("ai_plan", item.aiPlan)
            put("xp_reward", item.xpReward)
            put("created_at", item.createdAt)
        }
        return writableDatabase.insert(TABLE_ASSIGNMENTS, null, cv)
    }

    fun updateAssignmentStatus(id: Long, status: AssignmentStatus) {
        val cv = ContentValues().apply { put("status", status.name) }
        writableDatabase.update(TABLE_ASSIGNMENTS, cv, "id = ?", arrayOf(id.toString()))
    }

    fun updateAssignmentAiPlan(id: Long, aiPlan: String) {
        val cv = ContentValues().apply { put("ai_plan", aiPlan) }
        writableDatabase.update(TABLE_ASSIGNMENTS, cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteAssignment(id: Long) {
        writableDatabase.delete(TABLE_ASSIGNMENTS, "id = ?", arrayOf(id.toString()))
    }

    // ---- Schedule ----
    fun getAllScheduleItems(): List<ScheduleItem> {
        val list = mutableListOf<ScheduleItem>()
        readableDatabase.rawQuery(
            "SELECT id, time_slot, title, tag, is_completed FROM $TABLE_SCHEDULE ORDER BY id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += ScheduleItem(
                    id = c.getLong(0),
                    timeSlot = c.getString(1),
                    title = c.getString(2),
                    tag = c.getString(3),
                    isCompleted = c.getInt(4) == 1
                )
            }
        }
        return list
    }

    fun insertScheduleItem(item: ScheduleItem): Long {
        val cv = ContentValues().apply {
            put("time_slot", item.timeSlot)
            put("title", item.title)
            put("tag", item.tag)
            put("is_completed", if (item.isCompleted) 1 else 0)
        }
        return writableDatabase.insert(TABLE_SCHEDULE, null, cv)
    }

    fun toggleScheduleItem(id: Long, completed: Boolean) {
        val cv = ContentValues().apply { put("is_completed", if (completed) 1 else 0) }
        writableDatabase.update(TABLE_SCHEDULE, cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteScheduleItem(id: Long) {
        writableDatabase.delete(TABLE_SCHEDULE, "id = ?", arrayOf(id.toString()))
    }

    // ---- Activity Logs ----
    fun getAllActivityLogs(): List<ActivityLog> {
        val list = mutableListOf<ActivityLog>()
        readableDatabase.rawQuery(
            "SELECT id, title, category, duration_minutes, xp_earned, date_key, created_at FROM $TABLE_ACTIVITIES ORDER BY created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += ActivityLog(
                    id = c.getLong(0),
                    title = c.getString(1),
                    category = c.getString(2),
                    durationMinutes = c.getInt(3),
                    xpEarned = c.getInt(4),
                    dateKey = c.getString(5),
                    createdAt = c.getLong(6)
                )
            }
        }
        return list
    }

    fun insertActivityLog(log: ActivityLog): Long {
        val cv = ContentValues().apply {
            put("title", log.title)
            put("category", log.category)
            put("duration_minutes", log.durationMinutes)
            put("xp_earned", log.xpEarned)
            put("date_key", log.dateKey)
            put("created_at", log.createdAt)
        }
        return writableDatabase.insert(TABLE_ACTIVITIES, null, cv)
    }

    fun getDistinctActivityDateKeys(): Set<String> {
        val dates = mutableSetOf<String>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT date_key FROM $TABLE_ACTIVITIES",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0)
                if (!key.isNullOrBlank()) dates += key
            }
        }
        return dates
    }

    // ---- Chat ----
    fun getAllChatMessages(): List<ChatMessage> {
        val list = mutableListOf<ChatMessage>()
        readableDatabase.rawQuery(
            "SELECT id, is_user, content, source_label, timestamp FROM $TABLE_CHAT ORDER BY timestamp ASC, id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += ChatMessage(
                    id = c.getLong(0),
                    isUser = c.getInt(1) == 1,
                    content = c.getString(2),
                    sourceLabel = c.getString(3) ?: "",
                    timestamp = c.getLong(4)
                )
            }
        }
        return list
    }

    fun insertChatMessage(msg: ChatMessage): Long {
        val cv = ContentValues().apply {
            put("is_user", if (msg.isUser) 1 else 0)
            put("content", msg.content)
            put("source_label", msg.sourceLabel)
            put("timestamp", msg.timestamp)
        }
        return writableDatabase.insert(TABLE_CHAT, null, cv)
    }

    fun clearChatMessages() {
        writableDatabase.delete(TABLE_CHAT, null, null)
    }

    // ---- Badges ----
    fun getUnlockedBadges(): Map<String, Long> {
        val map = mutableMapOf<String, Long>()
        readableDatabase.rawQuery(
            "SELECT badge_id, unlocked_at FROM $TABLE_BADGES",
            null
        ).use { c ->
            while (c.moveToNext()) {
                map[c.getString(0)] = c.getLong(1)
            }
        }
        return map
    }

    fun markBadgeUnlocked(badgeId: String, timestamp: Long): Boolean {
        val existing = getUnlockedBadges()
        if (existing.containsKey(badgeId)) return false
        val cv = ContentValues().apply {
            put("badge_id", badgeId)
            put("unlocked_at", timestamp)
        }
        writableDatabase.insert(TABLE_BADGES, null, cv)
        return true
    }

    companion object {
        private const val DB_NAME = "studyflow.db"
        private const val DB_VERSION = 1

        private const val TABLE_TASKS = "tasks"
        private const val TABLE_ASSIGNMENTS = "assignments"
        private const val TABLE_SCHEDULE = "schedule_items"
        private const val TABLE_ACTIVITIES = "activity_logs"
        private const val TABLE_CHAT = "chat_messages"
        private const val TABLE_BADGES = "unlocked_badges"
    }
}
