package com.example.core.localization

import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class AppLanguage(
  val code: String,
  val nativeLabel: String,
  val englishLabel: String,
  val isRtl: Boolean,
) {
  ENGLISH(
    code = "en",
    nativeLabel = "English",
    englishLabel = "English",
    isRtl = false,
  ),
  PERSIAN(
    code = "fa",
    nativeLabel = "فارسی",
    englishLabel = "Persian",
    isRtl = true,
  );

  fun javaLocale(): Locale =
    if (this == PERSIAN) Locale.forLanguageTag("fa-IR") else Locale.US

  companion object {
    fun fromCode(code: String?): AppLanguage =
      entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
  }
}

fun formatLocalizedDateTime(millis: Long, language: AppLanguage): String =
  DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, language.javaLocale())
    .format(Date(millis))

