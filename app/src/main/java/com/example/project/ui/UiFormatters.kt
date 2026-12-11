package com.example.project.ui

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.widget.EditText
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.example.project.R

object UiFormatters {

    fun formatAiText(raw: String): CharSequence {
        val cleanedLines = raw.trim().lines().map { line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("### ") -> "**${trimmed.removePrefix("### ").trim()}**"
                trimmed.startsWith("## ") -> "**${trimmed.removePrefix("## ").trim()}**"
                trimmed.startsWith("# ") -> "**${trimmed.removePrefix("# ").trim()}**"
                trimmed.startsWith("* ") -> "• ${trimmed.removePrefix("* ")}"
                trimmed.startsWith("- ") -> "• ${trimmed.removePrefix("- ")}"
                else -> line
            }
        }
        val text = cleanedLines.joinToString("\n").replace("`", "")
        val builder = SpannableStringBuilder()
        var index = 0
        while (index < text.length) {
            val startBold = text.indexOf("**", index)
            if (startBold == -1) {
                builder.append(text.substring(index))
                break
            }
            val endBold = text.indexOf("**", startBold + 2)
            if (endBold == -1) {
                builder.append(text.substring(index))
                break
            }
            builder.append(text.substring(index, startBold))
            val spanStart = builder.length
            builder.append(text.substring(startBold + 2, endBold))
            builder.setSpan(
                StyleSpan(Typeface.BOLD),
                spanStart,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            index = endBold + 2
        }
        return builder
    }

    fun initialsFor(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "S"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0].first()}${parts[1].first()}".uppercase()
        }
    }

    fun createDialogContainer(context: Context): LinearLayout {
        val dp = context.resources.displayMetrics.density
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (10 * dp).toInt(), (20 * dp).toInt(), (4 * dp).toInt())
        }
    }

    fun createStyledField(
        context: Context,
        hint: String,
        value: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
        singleLine: Boolean = true
    ): EditText {
        val dp = context.resources.displayMetrics.density
        return EditText(context).apply {
            this.hint = hint
            if (value.isNotEmpty()) setText(value)
            this.inputType = inputType
            this.isSingleLine = singleLine
            if (!singleLine) minLines = 2
            setBackgroundResource(R.drawable.bg_input)
            setTextColor(ContextCompat.getColor(context, R.color.sf_text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.sf_text_muted))
            textSize = 14f
            setPadding((14 * dp).toInt(), (11 * dp).toInt(), (14 * dp).toInt(), (11 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (10 * dp).toInt()
            }
        }
    }
}
