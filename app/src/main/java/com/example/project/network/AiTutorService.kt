package com.example.project.network

import com.example.project.BuildConfig
import com.example.project.model.AssignmentItem
import com.example.project.model.AssignmentStatus
import com.example.project.model.DashboardSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class AiReply(
    val text: String,
    val sourceLabel: String
)

object AiTutorService {

    const val AI_PROXY_URL = "https://studyflow-ai.mchandan1204.workers.dev/"

    suspend fun askTutor(
        snapshot: DashboardSnapshot,
        userPrompt: String
    ): AiReply = withContext(Dispatchers.IO) {
        val endpoint = resolveTargetEndpoint(snapshot)
        val contextSummary = buildStudentContextSummary(snapshot)

        if (endpoint != null) {
            val geminiResult = callGeminiApi(
                endpointUrl = endpoint,
                systemInstruction = """
                    You are StudyFlow AI Mentor, a concise and thoughtful academic and engineering coach.
                    Ground every response in the student's actual profile metrics (CodeChef/LeetCode ratings, solved counts, target career goal, streak, and pending assignments).
                    Give concrete, numbered steps. Do not use emojis. Keep formatting clean and scannable on a phone screen.
                """.trimIndent(),
                prompt = "STUDENT CONTEXT:\n$contextSummary\n\nSTUDENT QUESTION:\n$userPrompt"
            )
            if (geminiResult.isSuccess) {
                return@withContext AiReply(
                    text = geminiResult.getOrThrow(),
                    sourceLabel = "Gemini AI"
                )
            }
        }

        val offlineText = SmartOfflineAdvisor.answerQuery(snapshot, userPrompt)
        val label = if (endpoint != null) {
            "Offline Guide (Fallback)"
        } else {
            "Offline Guide"
        }
        AiReply(text = offlineText, sourceLabel = label)
    }

    suspend fun analyzeAssignment(
        snapshot: DashboardSnapshot,
        assignment: AssignmentItem
    ): AiReply = withContext(Dispatchers.IO) {
        val endpoint = resolveTargetEndpoint(snapshot)
        val contextSummary = buildStudentContextSummary(snapshot)
        val prompt = """
            Analyze this student assignment and provide a practical execution plan:
            - Title: ${assignment.title}
            - Subject: ${assignment.subject}
            - Due Date: ${assignment.dueDate}
            - Current Status: ${assignment.status.label}
            - Description: ${assignment.description.ifBlank { "No extra description provided." }}

            Provide:
            1) What to build/deliver (key requirements)
            2) How to do it step-by-step (concrete implementation order)
            3) How it helps their goal (${snapshot.profile.targetGoal})
            4) A 25-minute "Start Right Now" action.
        """.trimIndent()

        if (endpoint != null) {
            val geminiResult = callGeminiApi(
                endpointUrl = endpoint,
                systemInstruction = "You are StudyFlow Assignment Analyzer. Give concise, actionable, numbered steps tailored to the student's profile and target goal. Do not use emojis.",
                prompt = "STUDENT CONTEXT:\n$contextSummary\n\n$prompt"
            )
            if (geminiResult.isSuccess) {
                return@withContext AiReply(
                    text = geminiResult.getOrThrow(),
                    sourceLabel = "Gemini AI"
                )
            }
        }

        AiReply(
            text = SmartOfflineAdvisor.analyzeAssignment(snapshot, assignment),
            sourceLabel = if (endpoint != null) "Offline Guide (Fallback)" else "Offline Guide"
        )
    }

    suspend fun extractAssignmentFieldsFromPdf(
        snapshot: DashboardSnapshot,
        pdfText: String,
        fileName: String
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        val endpoint = resolveTargetEndpoint(snapshot)
            ?: return@withContext Result.failure(IllegalStateException("No Gemini endpoint configured"))

        val snippet = pdfText.trim().take(6500)
        val prompt = """
            Extract structured assignment fields from this college assignment PDF text (file: $fileName).
            Return ONLY valid JSON with these exact keys (no markdown fences, no commentary):
            {
              "title": "concise assignment title",
              "subject": "course or subject name",
              "dueDate": "deadline as yyyy-MM-dd if exact date found, otherwise readable date/day or 'Check PDF'",
              "description": "concise 2-4 sentence summary of the deliverables and requirements",
              "actionPlan": "4 numbered steps on what to deliver, how to build it step-by-step, and a 25-minute starter task (no emojis)"
            }

            PDF TEXT:
            $snippet
        """.trimIndent()

        val result = callGeminiApi(
            endpointUrl = endpoint,
            systemInstruction = "You extract structured college assignment metadata into strict JSON. Return only JSON.",
            prompt = prompt
        )
        if (result.isFailure) {
            return@withContext Result.failure(result.exceptionOrNull() ?: IllegalStateException("Gemini failed"))
        }

        try {
            val raw = result.getOrThrow()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            val jsonSlice = if (start >= 0 && end > start) raw.substring(start, end + 1) else raw
            Result.success(JSONObject(jsonSlice))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isGeminiConfigured(snapshot: DashboardSnapshot): Boolean =
        resolveTargetEndpoint(snapshot) != null

    fun resolveApiKey(snapshot: DashboardSnapshot): String {
        val custom = snapshot.profile.customGeminiKey.trim()
        if (custom.isNotEmpty()) return custom
        return BuildConfig.GEMINI_API_KEY.trim()
    }

    fun resolveTargetEndpoint(snapshot: DashboardSnapshot): String? {
        val key = resolveApiKey(snapshot)
        if (key.isNotEmpty()) {
            return "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$key"
        }
        return AI_PROXY_URL.takeIf { it.isNotBlank() }
    }

    fun buildStudentContextSummary(snapshot: DashboardSnapshot): String {
        val p = snapshot.profile
        val pendingAssignments = snapshot.assignments.filter { it.status != AssignmentStatus.SUBMITTED }
        val openTasks = snapshot.tasks.filter { !it.isCompleted }

        return buildString {
            appendLine("Name: ${p.name}")
            appendLine("Target Goal: ${p.targetGoal}")
            appendLine("Level ${snapshot.levelInfo.level} (${snapshot.levelInfo.rankTitle}), Total XP: ${p.totalXp}, Streak: ${p.currentStreak} days (Best: ${p.longestStreak}), Today XP: ${p.todayXp}/${p.dailyXpGoal}")
            if (p.leetcodeHandle.isNotBlank() || p.leetcodeSolved > 0 || p.leetcodeRating > 0) {
                appendLine("LeetCode (@${p.leetcodeHandle.ifBlank { "manual" }}): Rating=${p.leetcodeRating}, Solved=${p.leetcodeSolved} (Easy=${p.leetcodeEasy}, Medium=${p.leetcodeMedium}, Hard=${p.leetcodeHard}), TopTags=[${p.leetcodeTopTags}]")
            } else {
                appendLine("LeetCode: Not linked yet")
            }
            if (p.codechefHandle.isNotBlank() || p.codechefSolved > 0 || p.codechefRating > 0) {
                appendLine("CodeChef (@${p.codechefHandle.ifBlank { "manual" }}): Rating=${p.codechefRating} (${p.codechefStars}), Highest=${p.codechefHighestRating}, Solved=${p.codechefSolved}")
            } else {
                appendLine("CodeChef: Not linked yet")
            }
            if (pendingAssignments.isNotEmpty()) {
                appendLine("Pending Assignments:")
                pendingAssignments.take(5).forEach { a ->
                    appendLine("  - [${a.subject}] ${a.title} (Due: ${a.dueDate}, Status: ${a.status.label}): ${a.description}")
                }
            } else {
                appendLine("Pending Assignments: None")
            }
            if (openTasks.isNotEmpty()) {
                appendLine("Open Tasks: ${openTasks.take(6).joinToString("; ") { "${it.title} (${it.category})" }}")
            }
        }
    }

    private fun callGeminiApi(
        endpointUrl: String,
        systemInstruction: String,
        prompt: String
    ): Result<String> {
        return try {
            val endpoint = URL(endpointUrl)
            val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }

            val body = JSONObject().apply {
                put(
                    "system_instruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
                        )
                    )
                )
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()

            if (code !in 200..299) {
                return Result.failure(IllegalStateException("Gemini HTTP $code"))
            }

            val parsed = JSONObject(responseText)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text", "")
                ?.trim()
                .orEmpty()

            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("Empty Gemini response"))
            } else {
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

object SmartOfflineAdvisor {

    fun answerQuery(snapshot: DashboardSnapshot, rawQuery: String): String {
        val q = rawQuery.lowercase()
        val p = snapshot.profile

        return when {
            q.contains("rating") || q.contains("codechef") || q.contains("leetcode") || q.contains("cp") || q.contains("competitive") -> {
                buildRatingAdvice(snapshot)
            }
            q.contains("fullstack") || q.contains("full stack") || q.contains("full-stack") || q.contains("web") || q.contains("roadmap") || q.contains("career") || q.contains("become") -> {
                buildCareerRoadmapAdvice(snapshot)
            }
            q.contains("assignment") || q.contains("homework") || q.contains("project") || q.contains("analyze") -> {
                val pending = snapshot.assignments.filter { it.status != AssignmentStatus.SUBMITTED }
                if (pending.isEmpty()) {
                    "You have no pending assignments right now! Add one in the Planner tab and tap 'Analyze with AI' for a step-by-step execution plan."
                } else {
                    buildString {
                        appendLine("Assignment Action Overview (${pending.size} pending):")
                        appendLine()
                        pending.take(3).forEachIndexed { idx, a ->
                            appendLine("${idx + 1}. ${a.title} [${a.subject}] — Due: ${a.dueDate}")
                            appendLine("   • First step: ${firstStepHint(a)}")
                        }
                        appendLine()
                        append("Tip: Open Planner and tap 'Analyze Plan' on any assignment to save a full 4-part guide directly on that card.")
                    }
                }
            }
            q.contains("today") || q.contains("study") || q.contains("plan") || q.contains("what should") -> {
                buildTodayPlan(snapshot)
            }
            else -> {
                buildGeneralAdvice(snapshot, rawQuery)
            }
        }
    }

    fun analyzeAssignment(snapshot: DashboardSnapshot, a: AssignmentItem): String {
        val goal = snapshot.profile.targetGoal
        val text = "${a.title} ${a.subject} ${a.description}".lowercase()

        val focusArea = when {
            text.contains("tree") || text.contains("graph") || text.contains("dsa") || text.contains("algorithm") || text.contains("sort") ->
                "core Data Structures & Algorithms (helps directly with LeetCode/CodeChef problem solving)"
            text.contains("api") || text.contains("web") || text.contains("react") || text.contains("node") || text.contains("full") || text.contains("crud") ->
                "Backend/Full-Stack engineering (routing, validation, clean architecture)"
            text.contains("dbms") || text.contains("sql") || text.contains("database") || text.contains("normal") ->
                "Database design & querying (essential for backend interviews and scalable apps)"
            text.contains("os") || text.contains("thread") || text.contains("process") || text.contains("memory") ->
                "Operating Systems fundamentals (concurrency & systems interviews)"
            else -> "structured problem decomposition and clean delivery"
        }

        return buildString {
            appendLine("1) What to Deliver (${a.subject} • Due ${a.dueDate}):")
            appendLine("• Complete '${a.title}' cleanly with working code/output, edge-case checks, and a brief summary of your approach.")
            if (a.description.isNotBlank()) {
                appendLine("• Requirements noted: ${a.description}")
            }
            appendLine()
            appendLine("2) How to Do It (Step-by-Step):")
            appendLine("• Step 1 (15m): Break the prompt into 3–4 sub-tasks and write down expected inputs/outputs.")
            appendLine("• Step 2 (40m): Build the core working version first (don't optimize early).")
            appendLine("• Step 3 (20m): Test edge cases (empty inputs, duplicates, invalid states) and document complexity/design.")
            appendLine("• Step 4 (10m): Review formatting/README, mark Submitted in Planner to earn +${a.xpReward} XP.")
            appendLine()
            appendLine("3) Goal Alignment ($goal):")
            appendLine("• This builds $focusArea, moving you closer to your '$goal' track.")
            appendLine()
            append("4) Start Right Now (25m sprint): ${firstStepHint(a)}")
        }
    }

    private fun buildRatingAdvice(snapshot: DashboardSnapshot): String {
        val p = snapshot.profile
        val cc = p.codechefRating
        val lc = p.leetcodeRating
        val lcSolved = p.leetcodeSolved
        val effectiveRating = maxOf(cc, lc)

        return buildString {
            appendLine("CP Rating Growth Plan for ${p.name}:")
            if (cc > 0 || lc > 0 || lcSolved > 0) {
                appendLine("• Your snapshot: CodeChef ${if (cc > 0) "$cc (${p.codechefStars.ifBlank { CompetitiveProfileService.starsForRating(cc) }})" else "unlinked"}, LeetCode ${if (lc > 0) "rating $lc" else "unranked"} with $lcSolved solved (E:${p.leetcodeEasy} / M:${p.leetcodeMedium} / H:${p.leetcodeHard}).")
            } else {
                appendLine("• Tip: Link your CodeChef/LeetCode handle in Profile for exact bracket tracking.")
            }
            appendLine()
            when {
                effectiveRating in 1..1399 || (effectiveRating == 0 && lcSolved < 80) -> {
                    appendLine("Current Bracket: Foundation (<1400 / <80 solved)")
                    appendLine("1. Master Div4/Div3 A & B speed: solve 3 problems daily in the 800–1200 difficulty band.")
                    appendLine("2. Focus topics: Prefix sums, Two Pointers, HashMaps, Sorting + Greedy, Binary Search.")
                    appendLine("3. After every contest, upsolve the very next problem you couldn't finish within 24 hours.")
                }
                effectiveRating in 1400..1699 || (effectiveRating == 0 && lcSolved < 250) -> {
                    appendLine("Current Bracket: Intermediate (1400–1699)")
                    appendLine("1. Shift ratio toward Medium problems: target 60% LeetCode Medium / CodeChef 1400–1700.")
                    appendLine("2. Drill core patterns: Sliding Window, Monotonic Stack, BFS/DFS, Trees, and basic 1D/2D DP.")
                    appendLine("3. Time-box yourself: think 25 minutes before checking hints, then re-implement from scratch.")
                }
                else -> {
                    appendLine("Current Bracket: Advanced (1700+)")
                    appendLine("1. Target CodeChef 1700–2000 & LeetCode Medium/Hard (aim for 2 Hard/week).")
                    appendLine("2. Sharpen Graphs (Dijkstra, DSU, Topological Sort), Bitmask/Tree DP, and Segment Trees.")
                    appendLine("3. Do 2 virtual timed contests/week focusing on zero WA penalties on the first 2 problems.")
                }
            }
            if (p.leetcodeTopTags.isNotBlank()) {
                appendLine()
                append("• Your top LeetCode tags: ${p.leetcodeTopTags}. Balance them by adding 1 weaker tag (e.g., DP or Graphs) this week.")
            }
        }
    }

    private fun buildCareerRoadmapAdvice(snapshot: DashboardSnapshot): String {
        val p = snapshot.profile
        val goal = if (p.targetGoal.isNotBlank()) p.targetGoal else "Full-Stack Developer"
        return buildString {
            appendLine("Personalized Roadmap → $goal:")
            appendLine("1. Frontend Core (Weeks 1–3): Semantic HTML, Modern CSS/Tailwind, JavaScript ES6+ (async/fetch), TypeScript, and React (hooks, routing, state).")
            appendLine("2. Backend & APIs (Weeks 4–6): Node.js + Express (or Spring Boot/Django), REST design, JWT auth, input validation, and PostgreSQL/MongoDB.")
            appendLine("3. Full-Stack Integration (Weeks 7–9): Build 2 deployed projects with auth, database relations, and clean error handling (e.g., an assignment/activity tracker or SaaS dashboard).")
            appendLine("4. Interview & DSA Parallel Track: Keep solving 1–2 DSA problems/day (LeetCode Easy/Medium${if (p.leetcodeSolved > 0) " — building on your ${p.leetcodeSolved} solved!" else ""}).")
            appendLine()
            val pending = snapshot.assignments.count { it.status != AssignmentStatus.SUBMITTED }
            append("Next Action: Use your $pending pending assignment(s) as portfolio-grade practice and log a 45-min coding block on Home to keep your ${p.currentStreak}-day streak growing!")
        }
    }

    private fun buildTodayPlan(snapshot: DashboardSnapshot): String {
        val p = snapshot.profile
        val remainingXp = (p.dailyXpGoal - p.todayXp).coerceAtLeast(0)
        val openTasks = snapshot.tasks.filter { !it.isCompleted }
        val pendingAssignments = snapshot.assignments.filter { it.status != AssignmentStatus.SUBMITTED }

        return buildString {
            appendLine("Today's Focus Plan for ${p.name}:")
            appendLine("• Streak: ${p.currentStreak} days • Daily Goal: ${p.todayXp}/${p.dailyXpGoal} XP (${if (remainingXp == 0) "Completed" else "$remainingXp XP remaining"})")
            appendLine()
            if (openTasks.isNotEmpty()) {
                appendLine("1. Knock out top task: '${openTasks.first().title}' (+${openTasks.first().xpReward} XP).")
            } else {
                appendLine("1. Add 1 focused task for '${p.targetGoal}' on the Home tab.")
            }
            if (pendingAssignments.isNotEmpty()) {
                val top = pendingAssignments.first()
                appendLine("2. Spend 25 mins on assignment '${top.title}' (Due ${top.dueDate}).")
            } else {
                appendLine("2. Do a 30-min deep study block and log it for streak XP.")
            }
            append("3. Solve 2 problems matching your level (${if (p.leetcodeSolved > 0) "${p.leetcodeSolved} solved on LC" else "Easy/Medium warmups"}) before midnight.")
        }
    }

    private fun buildGeneralAdvice(snapshot: DashboardSnapshot, query: String): String {
        val p = snapshot.profile
        return buildString {
            appendLine("Here is how to approach \"$query\" based on your StudyFlow profile (${p.targetGoal}):")
            appendLine("1. Connect it to your current stage: Level ${snapshot.levelInfo.level} (${snapshot.levelInfo.rankTitle}), ${p.currentStreak}-day streak.")
            appendLine("2. Break it into a 25-minute actionable task and add it to 'My Tasks' on Home.")
            appendLine("3. If it involves coding/CP, aim for consistent daily practice (${if (p.codechefRating > 0) "CodeChef ${p.codechefRating}" else "track your rating in Profile"}) rather than cramming.")
            append("Tip: Add a free Gemini API key in Profile → Edit Goal / Key for open-ended AI answers powered by Gemini.")
        }
    }

    private fun firstStepHint(a: AssignmentItem): String {
        val text = "${a.title} ${a.description}".lowercase()
        return when {
            text.contains("tree") || text.contains("bst") ->
                "Create the Node class (val, left, right) and implement insert + inorder traversal first."
            text.contains("api") || text.contains("rest") ->
                "Set up the project folder, define 1 data model and 1 working GET/POST endpoint first."
            text.contains("dbms") || text.contains("sql") ->
                "List your entities and primary/foreign keys on paper before writing CREATE TABLE queries."
            else ->
                "Write a 3-bullet outline of the deliverables and complete the smallest working piece in 25 minutes."
        }
    }
}
