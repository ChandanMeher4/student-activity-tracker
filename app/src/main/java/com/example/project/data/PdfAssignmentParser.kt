package com.example.project.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.project.model.DashboardSnapshot
import com.example.project.network.AiTutorService
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ParsedPdfAssignment(
    val title: String,
    val subject: String,
    val dueDate: String,
    val description: String,
    val aiPlan: String = "",
    val sourceLabel: String = "Offline PDF Parser",
    val pageCount: Int = 1
)

object PdfAssignmentParser {

    @Volatile
    private var pdfBoxInitialized = false

    suspend fun extractAndParse(
        context: Context,
        uri: Uri,
        snapshot: DashboardSnapshot
    ): Result<ParsedPdfAssignment> = withContext(Dispatchers.IO) {
        try {
            if (!pdfBoxInitialized) {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxInitialized = true
            }

            val fileName = resolveDisplayName(context, uri)
            val (rawText, pages) = context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream).use { doc ->
                    val count = doc.numberOfPages.coerceAtLeast(1)
                    val stripper = PDFTextStripper().apply {
                        sortByPosition = true
                        startPage = 1
                        endPage = minOf(count, 15)
                    }
                    stripper.getText(doc) to count
                }
            } ?: return@withContext Result.failure(
                IllegalStateException("Unable to open the selected PDF file.")
            )

            val cleanedText = rawText.replace("\r\n", "\n").trim()
            if (cleanedText.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("No selectable text found in '$fileName'. It may be a scanned image PDF.")
                )
            }

            val heuristic = parseHeuristically(cleanedText, fileName, pages)
            val aiAttempt = AiTutorService.extractAssignmentFieldsFromPdf(snapshot, cleanedText, fileName)
            if (aiAttempt.isSuccess) {
                val json = aiAttempt.getOrThrow()
                val title = json.optString("title").trim().ifEmpty { heuristic.title }
                val subject = json.optString("subject").trim().ifEmpty { heuristic.subject }
                val dueDate = json.optString("dueDate").trim().ifEmpty { heuristic.dueDate }
                val description = json.optString("description").trim().ifEmpty { heuristic.description }
                val actionPlan = json.optString("actionPlan").trim()
                return@withContext Result.success(
                    ParsedPdfAssignment(
                        title = title,
                        subject = subject,
                        dueDate = dueDate,
                        description = description,
                        aiPlan = actionPlan,
                        sourceLabel = "Gemini PDF Extractor ($pages pg)",
                        pageCount = pages
                    )
                )
            }

            Result.success(heuristic)
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Failed to read PDF: ${e.message ?: "unknown error"}")
            )
        }
    }

    fun parseHeuristically(
        rawText: String,
        fileName: String = "Assignment.pdf",
        pageCount: Int = 1
    ): ParsedPdfAssignment {
        val lines = rawText.replace("\r\n", "\n")
            .lines()
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotBlank() }

        val dueDate = extractDueDate(lines, rawText)
        val subject = extractSubject(lines, rawText)
        val title = extractTitle(lines, fileName)
        val description = extractDescription(lines, title)

        return ParsedPdfAssignment(
            title = title,
            subject = subject,
            dueDate = dueDate,
            description = description,
            aiPlan = "",
            sourceLabel = "Offline PDF Parser ($pageCount pg)",
            pageCount = pageCount
        )
    }

    private fun extractDueDate(lines: List<String>, fullText: String): String {
        val labelRegex = Regex(
            """(?i)(?:due\s*date|submission\s*date|last\s*date(?:\s*of\s*submission)?|deadline|submit\s*(?:on|by)|due\s*on|due)\s*[:\-]?\s*(.+)"""
        )
        for (line in lines) {
            val match = labelRegex.find(line)
            if (match != null) {
                val candidate = match.groupValues[1]
                    .trim()
                    .trimStart(':', '-', ' ')
                    .take(36)
                val normalized = findDateToken(candidate) ?: candidate.split(Regex("[.|;]")).firstOrNull()?.trim()
                if (!normalized.isNullOrBlank()) return normalized.take(32)
            }
        }
        val contextualDate = Regex(
            """(?i)(?:due|submit|deadline)[^\n.]{0,25}?(\d{4}-\d{2}-\d{2}|\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{1,2}(?:st|nd|rd|th)?\s+[A-Za-z]{3,9}(?:\s*,?\s*\d{2,4})?|[A-Za-z]{3,9}\s+\d{1,2}(?:st|nd|rd|th)?(?:\s*,?\s*\d{2,4})?)"""
        ).find(fullText)
        if (contextualDate != null) {
            return contextualDate.groupValues[1].trim()
        }
        return findDateToken(fullText) ?: "Check PDF"
    }

    private fun findDateToken(text: String): String? {
        val patterns = listOf(
            Regex("""\b\d{4}-\d{2}-\d{2}\b"""),
            Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b"""),
            Regex("""\b\d{1,2}(?:st|nd|rd|th)?\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*(?:\s*,?\s*\d{2,4})?\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(?:st|nd|rd|th)?(?:\s*,?\s*\d{2,4})?\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(?:Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)\b""", RegexOption.IGNORE_CASE)
        )
        for (pattern in patterns) {
            val m = pattern.find(text)
            if (m != null) return m.value.trim()
        }
        return null
    }

    private fun extractSubject(lines: List<String>, fullText: String): String {
        val labeled = Regex(
            """(?i)^(?:subject|course(?:\s*name|\s*title)?|module|paper)\s*[:\-]\s*(.+)$"""
        )
        for (line in lines.take(20)) {
            val m = labeled.find(line)
            if (m != null) {
                val cleaned = m.groupValues[1].trim().take(40)
                if (cleaned.isNotBlank()) return cleaned
            }
        }
        val lower = fullText.lowercase()
        return when {
            lower.contains("data structure") || lower.contains("dsa") -> "Data Structures"
            lower.contains("database") || lower.contains("dbms") || lower.contains("sql") -> "DBMS"
            lower.contains("operating system") -> "Operating Systems"
            lower.contains("computer network") -> "Computer Networks"
            lower.contains("machine learning") -> "Machine Learning"
            lower.contains("web development") || lower.contains("full stack") || lower.contains("react") || lower.contains("rest api") -> "Web / Full-Stack"
            lower.contains("android") || lower.contains("kotlin") || lower.contains("mobile application") -> "Mobile Dev"
            lower.contains("software engineering") -> "Software Engineering"
            lower.contains("java") || lower.contains("object oriented") -> "OOP / Java"
            else -> "College Course"
        }
    }

    private fun extractTitle(lines: List<String>, fileName: String): String {
        val explicitLabel = Regex("""(?i)^(?:title|assignment\s*title|topic|problem\s*statement)\s*[:\-]\s*(.+)$""")
        for (line in lines.take(15)) {
            val m = explicitLabel.find(line)
            if (m != null && m.groupValues[1].trim().length >= 4) {
                return m.groupValues[1].trim().take(80)
            }
        }

        val boilerplate = listOf(
            "university", "institute of", "college of", "department of",
            "school of", "roll no", "registration", "semester", "academic year",
            "name:", "date:", "due date:", "submission date:", "subject:", "course:"
        )

        val assignmentHeading = lines.take(15).firstOrNull { line ->
            val l = line.lowercase()
            (l.contains("assignment") || l.contains("lab") || l.contains("project") || l.contains("exercise")) &&
                line.length in 5..85 &&
                boilerplate.none { l.startsWith(it) }
        }
        if (assignmentHeading != null) return assignmentHeading

        val firstContentLine = lines.take(12).firstOrNull { line ->
            val l = line.lowercase()
            line.length in 6..85 && boilerplate.none { l.contains(it) }
        }
        if (firstContentLine != null) return firstContentLine

        return fileName.removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifEmpty { "Uploaded Assignment" }
    }

    private fun extractDescription(lines: List<String>, title: String): String {
        val skipPrefixes = listOf(
            "university", "department of", "institute", "college",
            "subject:", "course:", "due date:", "submission", "deadline:",
            "roll no", "name:", "semester"
        )
        val bodyLines = lines
            .filter { line ->
                val l = line.lowercase()
                line != title && skipPrefixes.none { l.startsWith(it) } && line.length > 4
            }

        val prioritized = bodyLines.filter { line ->
            Regex("""^(?:\d+[.)]|Q\d+|•|-|Task|Objective|Aim|Implement|Build|Write|Design|Create)""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line)
        }
        val chosen = if (prioritized.size >= 2) prioritized.take(5) else bodyLines.take(5)
        return chosen.joinToString("\n").take(480).ifBlank {
            "Imported from PDF assignment brief."
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Assignment.pdf"
    }
}
