package com.tommasoberlose.anotherwidget.core.rules

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure date-format validation and formatting rules (S02 / Ability layer).
 *
 * Free of Android framework dependencies so Compose screens, ViewModels, and JVM tests
 * can synchronously validate custom patterns and preview formatted dates.
 */
object DateFormatRules {
    sealed class ValidationResult {
        data class Valid(val formatted: String) : ValidationResult()
        data class Invalid(val reason: String) : ValidationResult()
    }

    fun validateAndFormat(
        pattern: String,
        epochMillis: Long,
        locale: Locale = Locale.getDefault(),
        capitalizeWords: Boolean = false,
        uppercase: Boolean = false
    ): ValidationResult {
        if (pattern.isBlank()) {
            return ValidationResult.Invalid("Pattern must not be blank")
        }
        return try {
            val formatted = SimpleDateFormat(pattern, locale).format(Date(epochMillis))
            ValidationResult.Valid(applyCasing(formatted, locale, capitalizeWords, uppercase))
        } catch (ex: IllegalArgumentException) {
            ValidationResult.Invalid(ex.message ?: "Invalid date format pattern")
        }
    }

    fun applyCasing(
        text: String,
        locale: Locale = Locale.getDefault(),
        capitalizeWords: Boolean = false,
        uppercase: Boolean = false
    ): String {
        return when {
            uppercase -> text.uppercase(locale)
            capitalizeWords -> capitalizeEachWord(text, locale)
            else -> text
        }
    }

    internal fun capitalizeEachWord(text: String, locale: Locale = Locale.getDefault()): String {
        if (text.isEmpty()) return text
        return text.split(" ").joinToString(" ") { word ->
            if (word.isEmpty()) {
                word
            } else {
                word.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
                }
            }
        }
    }
}
