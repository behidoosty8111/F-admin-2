package com.example.core.localization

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

  companion object {
    fun fromCode(code: String?): AppLanguage =
      entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
  }
}
