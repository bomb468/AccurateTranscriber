package com.example.accuratetranscriber

import java.util.Locale

object TextFormatter {

    fun format(
        newText: String,
        history: List<String>
    ): String {
        var textToAdd = newText.trim()
        if (textToAdd.isEmpty()) return ""

        // 1. Manual Command Mapping (Only Period and Comma)
        textToAdd = textToAdd
            .replace(Regex("(?i)\\s*\\bperiod\\b"), ".")
            .replace(Regex("(?i)\\s*\\bcomma\\b"), ",")

        // 2. Smart Capitalization based on history
        val fullTextSoFar = history.joinToString("")
        val shouldCap = fullTextSoFar.isEmpty() || 
                       fullTextSoFar.trimEnd().last() in listOf('.', '?', '!', '\n')
        
        if (shouldCap) {
            val firstLetterIndex = textToAdd.indexOfFirst { it.isLetter() }
            if (firstLetterIndex != -1) {
                textToAdd = textToAdd.substring(0, firstLetterIndex) +
                        textToAdd[firstLetterIndex].uppercase() +
                        textToAdd.substring(firstLetterIndex + 1)
            }
        }

        // 3. Smart terminal punctuation
        if (textToAdd.isNotEmpty() && textToAdd.last() !in listOf('.', '?', '!', ',', ';', ':', '\n')) {
            textToAdd += "."
        }

        // 4. Spacing logic
        val needsSpace = history.isNotEmpty() &&
                         !textToAdd.startsWith("\n") && 
                         !textToAdd.startsWith(".") && 
                         !textToAdd.startsWith(",") && 
                         !textToAdd.startsWith("?") &&
                         !history.last().endsWith("\n") &&
                         !history.last().endsWith(" ")
        
        return if (needsSpace) " $textToAdd" else textToAdd
    }

    fun formatPartial(partial: String): String {
        if (partial.isEmpty()) return ""
        return partial.replaceFirstChar { 
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() 
        }
    }
}
