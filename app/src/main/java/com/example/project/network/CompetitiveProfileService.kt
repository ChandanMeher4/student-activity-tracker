package com.example.project.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class LeetCodeStats(
    val handle: String,
    val rating: Int,
    val solvedTotal: Int,
    val solvedEasy: Int,
    val solvedMedium: Int,
    val solvedHard: Int,
    val topTags: String
)

data class CodeChefStats(
    val handle: String,
    val rating: Int,
    val stars: String,
    val highestRating: Int,
    val solvedTotal: Int
)

object CompetitiveProfileService {

    suspend fun fetchLeetCode(rawHandle: String): Result<LeetCodeStats> = withContext(Dispatchers.IO) {
        val handle = rawHandle.trim()
        if (handle.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter a LeetCode username."))

        try {
            val url = URL("https://leetcode.com/graphql")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 12000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Referer", "https://leetcode.com")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) StudyFlow/1.0")
            }

            val query = """
                query userProfile(${"$"}username: String!) {
                  matchedUser(username: ${"$"}username) {
                    username
                    submitStats: submitStatsGlobal {
                      acSubmissionNum {
                        difficulty
                        count
                      }
                    }
                    tagProblemCounts {
                      advanced { tagName problemsSolved }
                      intermediate { tagName problemsSolved }
                      fundamental { tagName problemsSolved }
                    }
                  }
                  userContestRanking(username: ${"$"}username) {
                    rating
                  }
                }
            """.trimIndent()

            val payload = JSONObject().apply {
                put("query", query)
                put("variables", JSONObject().put("username", handle))
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()

            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("LeetCode returned HTTP $code"))
            }
            parseLeetCodeResponse(body, handle)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not reach LeetCode (${e.message ?: "network error"}). You can still use Manual Edit."))
        }
    }

    fun parseLeetCodeResponse(jsonString: String, handle: String): Result<LeetCodeStats> {
        return try {
            val root = JSONObject(jsonString)
            val data = root.optJSONObject("data")
                ?: return Result.failure(IllegalStateException("Unexpected LeetCode response."))
            val matchedUser = data.optJSONObject("matchedUser")
                ?: return Result.failure(IllegalStateException("LeetCode user '$handle' was not found."))

            val acArray = matchedUser
                .optJSONObject("submitStats")
                ?.optJSONArray("acSubmissionNum")

            var total = 0
            var easy = 0
            var medium = 0
            var hard = 0
            if (acArray != null) {
                for (i in 0 until acArray.length()) {
                    val item = acArray.optJSONObject(i) ?: continue
                    val diff = item.optString("difficulty")
                    val count = item.optInt("count", 0)
                    when (diff) {
                        "All" -> total = count
                        "Easy" -> easy = count
                        "Medium" -> medium = count
                        "Hard" -> hard = count
                    }
                }
            }
            if (total == 0) total = easy + medium + hard

            val tagCounts = mutableListOf<Pair<String, Int>>()
            val tagObj = matchedUser.optJSONObject("tagProblemCounts")
            if (tagObj != null) {
                listOf("fundamental", "intermediate", "advanced").forEach { bucket ->
                    val arr = tagObj.optJSONArray(bucket)
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val t = arr.optJSONObject(i) ?: continue
                            val name = t.optString("tagName")
                            val solved = t.optInt("problemsSolved", 0)
                            if (name.isNotBlank() && solved > 0) {
                                tagCounts += name to solved
                            }
                        }
                    }
                }
            }
            val topTags = tagCounts
                .sortedByDescending { it.second }
                .distinctBy { it.first }
                .take(5)
                .joinToString(", ") { "${it.first} (${it.second})" }

            val ratingDouble = data.optJSONObject("userContestRanking")?.optDouble("rating", 0.0) ?: 0.0
            val rating = if (ratingDouble.isNaN()) 0 else ratingDouble.roundToInt()

            Result.success(
                LeetCodeStats(
                    handle = matchedUser.optString("username", handle),
                    rating = rating,
                    solvedTotal = total,
                    solvedEasy = easy,
                    solvedMedium = medium,
                    solvedHard = hard,
                    topTags = topTags
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Failed to parse LeetCode data: ${e.message}"))
        }
    }

    suspend fun fetchCodeChef(rawHandle: String): Result<CodeChefStats> = withContext(Dispatchers.IO) {
        val handle = rawHandle.trim()
        if (handle.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter a CodeChef username."))

        try {
            val url = URL("https://www.codechef.com/users/$handle")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val html = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()

            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("CodeChef returned HTTP $code. You can update stats with Manual Edit."))
            }
            parseCodeChefHtml(html, handle)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not reach CodeChef (${e.message ?: "network error"}). Use Manual Edit anytime."))
        }
    }

    fun parseCodeChefHtml(html: String, handle: String): Result<CodeChefStats> {
        if (html.contains("Could not find the user", ignoreCase = true) ||
            html.contains("404 Not Found", ignoreCase = true)
        ) {
            return Result.failure(IllegalStateException("CodeChef user '$handle' was not found."))
        }

        val ratingRegex = Regex("""class=["']rating-number["'][^>]*>\s*(\d+)""")
        val jsonRatingRegex = Regex(""""currentRating"\s*:\s*(\d+)""")
        val rating = (ratingRegex.find(html)?.groupValues?.get(1)
            ?: jsonRatingRegex.find(html)?.groupValues?.get(1))?.toIntOrNull()

        val highestRegex = Regex("""Highest\s+Rating\s*:?\s*(\d+)""", RegexOption.IGNORE_CASE)
        val highestRating = highestRegex.find(html)?.groupValues?.get(1)?.toIntOrNull() ?: (rating ?: 0)

        val starRegex = Regex("""class=["']rating["'][^>]*>\s*(\d)\s*(?:&#9733;|★|\*)""")
        val starRaw = starRegex.find(html)?.groupValues?.get(1)
        val stars = when {
            starRaw != null -> "${starRaw}★"
            rating != null -> starsForRating(rating)
            else -> ""
        }

        val solvedRegex1 = Regex("""Total\s+Problems\s+Solved\s*:?\s*(\d+)""", RegexOption.IGNORE_CASE)
        val solvedRegex2 = Regex("""Fully\s+Solved\s*\((\d+)\)""", RegexOption.IGNORE_CASE)
        val solved = (solvedRegex1.find(html)?.groupValues?.get(1)
            ?: solvedRegex2.find(html)?.groupValues?.get(1))?.toIntOrNull() ?: 0

        if (rating == null && solved == 0) {
            return Result.failure(
                IllegalStateException("CodeChef page format could not be parsed automatically (protection/markup change). Tap Manual Edit to enter your stats.")
            )
        }

        return Result.success(
            CodeChefStats(
                handle = handle,
                rating = rating ?: 0,
                stars = stars,
                highestRating = highestRating,
                solvedTotal = solved
            )
        )
    }

    fun starsForRating(rating: Int): String = when {
        rating >= 2500 -> "7★"
        rating >= 2200 -> "6★"
        rating >= 2000 -> "5★"
        rating >= 1800 -> "4★"
        rating >= 1600 -> "3★"
        rating >= 1400 -> "2★"
        rating > 0 -> "1★"
        else -> "Unrated"
    }
}
