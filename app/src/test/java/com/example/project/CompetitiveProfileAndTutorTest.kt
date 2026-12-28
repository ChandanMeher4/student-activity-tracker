package com.example.project

import com.example.project.gamification.GamificationEngine
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.DashboardSnapshot
import com.example.project.model.StudentProfile
import com.example.project.network.AiTutorService
import com.example.project.network.CompetitiveProfileService
import com.example.project.network.SmartOfflineAdvisor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitiveProfileAndTutorTest {

    @Test
    fun parsesLeetCodeGraphqlPayload() {
        val sampleJson = """
            {
              "data": {
                "matchedUser": {
                  "username": "amrit_dev",
                  "submitStats": {
                    "acSubmissionNum": [
                      {"difficulty": "All", "count": 145},
                      {"difficulty": "Easy", "count": 70},
                      {"difficulty": "Medium", "count": 62},
                      {"difficulty": "Hard", "count": 13}
                    ]
                  },
                  "tagProblemCounts": {
                    "fundamental": [{"tagName": "Array", "problemsSolved": 80}],
                    "intermediate": [{"tagName": "Dynamic Programming", "problemsSolved": 24}],
                    "advanced": [{"tagName": "Trie", "problemsSolved": 5}]
                  }
                },
                "userContestRanking": {
                  "rating": 1648.7
                }
              }
            }
        """.trimIndent()

        val result = CompetitiveProfileService.parseLeetCodeResponse(sampleJson, "amrit_dev")
        assertTrue(result.isSuccess)
        val stats = result.getOrThrow()
        assertEquals("amrit_dev", stats.handle)
        assertEquals(1649, stats.rating)
        assertEquals(145, stats.solvedTotal)
        assertEquals(70, stats.solvedEasy)
        assertEquals(62, stats.solvedMedium)
        assertEquals(13, stats.solvedHard)
        assertTrue(stats.topTags.contains("Array (80)"))
    }

    @Test
    fun parsesCodeChefProfileHtml() {
        val html = """
            <html>
              <body>
                <div class="rating-header">
                  <div class="rating-number">1625</div>
                  <span class="rating">3&#9733;</span>
                  <small>(Highest Rating 1690)</small>
                </div>
                <section class="rating-data-section problems-solved">
                  <h3>Total Problems Solved: 118</h3>
                </section>
              </body>
            </html>
        """.trimIndent()

        val result = CompetitiveProfileService.parseCodeChefHtml(html, "chef_student")
        assertTrue(result.isSuccess)
        val stats = result.getOrThrow()
        assertEquals(1625, stats.rating)
        assertEquals("3★", stats.stars)
        assertEquals(1690, stats.highestRating)
        assertEquals(118, stats.solvedTotal)
    }

    @Test
    fun offlineAdvisorPersonalizesRatingAndAssignmentGuidance() {
        val profile = StudentProfile(
            name = "Amrit",
            targetGoal = "Full-Stack Developer",
            currentStreak = 4,
            codechefRating = 1520,
            codechefStars = "2★",
            leetcodeRating = 1580,
            leetcodeSolved = 110,
            leetcodeEasy = 60,
            leetcodeMedium = 42,
            leetcodeHard = 8,
            leetcodeTopTags = "Array (55), Hash Table (30)"
        )
        val assignment = AssignmentItem(
            id = 1,
            title = "REST API Mini-Project",
            subject = "Full-Stack",
            dueDate = "Monday",
            description = "Build CRUD endpoints with JWT auth",
            status = AssignmentStatus.PENDING
        )
        val snapshot = DashboardSnapshot(
            profile = profile,
            levelInfo = GamificationEngine.levelInfo(profile.totalXp),
            tasks = emptyList(),
            assignments = listOf(assignment),
            scheduleItems = emptyList(),
            activityLogs = emptyList(),
            badges = emptyList(),
            chatMessages = emptyList()
        )

        val ratingReply = SmartOfflineAdvisor.answerQuery(snapshot, "How do I increase my CodeChef rating?")
        assertTrue(ratingReply.contains("1520"))
        assertTrue(ratingReply.contains("110 solved"))
        assertTrue(ratingReply.contains("Intermediate"))

        val fullStackReply = SmartOfflineAdvisor.answerQuery(snapshot, "I want to be a fullstack dev")
        assertTrue(fullStackReply.contains("Full-Stack Developer"))
        assertTrue(fullStackReply.contains("Frontend Core"))

        val assignmentPlan = SmartOfflineAdvisor.analyzeAssignment(snapshot, assignment)
        assertTrue(assignmentPlan.contains("REST API Mini-Project"))
        assertTrue(assignmentPlan.contains("Full-Stack Developer"))

        val contextText = AiTutorService.buildStudentContextSummary(snapshot)
        assertTrue(contextText.contains("CodeChef"))
        assertTrue(contextText.contains("LeetCode"))
    }

    @Test
    fun resolvesWorkerProxyOrCustomKeyEndpoint() {
        val baseSnapshot = DashboardSnapshot(
            profile = StudentProfile(customGeminiKey = ""),
            levelInfo = GamificationEngine.levelInfo(0),
            tasks = emptyList(),
            assignments = emptyList(),
            scheduleItems = emptyList(),
            activityLogs = emptyList(),
            badges = emptyList(),
            chatMessages = emptyList()
        )
        assertEquals(AiTutorService.AI_PROXY_URL, AiTutorService.resolveTargetEndpoint(baseSnapshot))
        assertTrue(AiTutorService.isGeminiConfigured(baseSnapshot))

        val customSnapshot = baseSnapshot.copy(
            profile = baseSnapshot.profile.copy(customGeminiKey = "test-user-key")
        )
        assertTrue(
            AiTutorService.resolveTargetEndpoint(customSnapshot)!!
                .contains("generativelanguage.googleapis.com")
        )
    }
}
