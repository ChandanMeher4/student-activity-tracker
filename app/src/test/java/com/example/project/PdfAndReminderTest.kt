package com.example.project

import com.example.project.data.PdfAssignmentParser
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.StudentProfile
import com.example.project.notifications.ReminderEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfAndReminderTest {

    @Test
    fun parsesCollegeAssignmentPdfTextHeuristically() {
        val samplePdfText = """
            Department of Computer Science and Engineering
            Course: CS301 - Data Structures and Algorithms
            Assignment 4: AVL Trees and Graph Traversal
            Due Date: 18 Dec 2026

            1. Implement AVL Tree insertion with LL, RR, LR, RL rotations.
            2. Implement BFS and DFS traversal on an adjacency list.
            3. Include time and space complexity analysis in your report.
        """.trimIndent()

        val parsed = PdfAssignmentParser.parseHeuristically(samplePdfText, "CS301_Assignment4.pdf", 2)
        assertEquals("Assignment 4: AVL Trees and Graph Traversal", parsed.title)
        assertEquals("CS301 - Data Structures and Algorithms", parsed.subject)
        assertEquals("18 Dec 2026", parsed.dueDate)
        assertTrue(parsed.description.contains("Implement AVL Tree insertion"))
        assertTrue(parsed.sourceLabel.contains("2 pg"))
    }

    @Test
    fun infersSubjectAndTitleWhenLabelsAreMissing() {
        val samplePdfText = """
            Build a normalized relational database schema in SQL with triggers and joins.
            Submission Deadline: 2026-12-22
            Design tables for Students, Courses, and Enrollments.
        """.trimIndent()

        val parsed = PdfAssignmentParser.parseHeuristically(samplePdfText, "dbms_lab_5.pdf", 1)
        assertEquals("DBMS", parsed.subject)
        assertEquals("2026-12-22", parsed.dueDate)
        assertTrue(parsed.title.isNotBlank())
        assertTrue(parsed.description.contains("Design tables"))
    }

    @Test
    fun parsesFlexibleDueDatesCorrectly() {
        val today = "2026-12-13" // Sunday
        assertEquals("2026-12-13", ReminderEvaluator.parseDueDateToKey("Today", today))
        assertEquals("2026-12-14", ReminderEvaluator.parseDueDateToKey("Tomorrow", today))
        assertEquals("2026-12-14", ReminderEvaluator.parseDueDateToKey("Monday", today))
        assertEquals("2026-12-18", ReminderEvaluator.parseDueDateToKey("18 Dec 2026", today))
        assertEquals("2026-12-18", ReminderEvaluator.parseDueDateToKey("18/12/2026", today))
        assertEquals("2026-12-18", ReminderEvaluator.parseDueDateToKey("Dec 18th", today))
    }

    @Test
    fun evaluatesUpcomingDeadlinesAndIgnoresSubmitted() {
        val today = "2026-12-13"
        val submittedToday = AssignmentItem(
            id = 1,
            title = "Already Done",
            subject = "OS",
            dueDate = "2026-12-13",
            description = "",
            status = AssignmentStatus.SUBMITTED
        )
        val dueTomorrow = AssignmentItem(
            id = 2,
            title = "REST API Project",
            subject = "Web Dev",
            dueDate = "14 Dec 2026",
            description = "",
            status = AssignmentStatus.IN_PROGRESS
        )

        val alert = ReminderEvaluator.evaluateDeadlines(
            listOf(submittedToday, dueTomorrow),
            today
        )
        assertNotNull(alert)
        assertTrue(alert!!.title.contains("REST API Project"))
        assertTrue(alert.message.contains("due tomorrow"))
        assertTrue(alert.isUrgent)
    }

    @Test
    fun streakReminderRespectsDailyGoalAndReminderHour() {
        val today = "2026-12-13"
        val completedProfile = StudentProfile(
            currentStreak = 6,
            dailyXpGoal = 50,
            todayXp = 50,
            todayDate = today,
            reminderHour = 20
        )
        assertNull(ReminderEvaluator.evaluateStreakReminder(completedProfile, today, currentHour = 21))

        val pendingProfile = StudentProfile(
            currentStreak = 6,
            streakFreezes = 1,
            dailyXpGoal = 50,
            todayXp = 0,
            todayDate = today,
            reminderHour = 20
        )
        assertNull(ReminderEvaluator.evaluateStreakReminder(pendingProfile, today, currentHour = 17))

        val eveningAlert = ReminderEvaluator.evaluateStreakReminder(pendingProfile, today, currentHour = 21)
        assertNotNull(eveningAlert)
        assertTrue(eveningAlert!!.isUrgent)
        assertTrue(eveningAlert.title.contains("6-day streak"))
        assertTrue(eveningAlert.message.contains("1 Streak Freeze ready"))

        val partialProfile = pendingProfile.copy(todayXp = 35)
        val partialAlert = ReminderEvaluator.evaluateStreakReminder(partialProfile, today, currentHour = 20)
        assertNotNull(partialAlert)
        assertFalse(partialAlert!!.isUrgent)
        assertTrue(partialAlert.title.contains("15 XP left"))
    }
}
