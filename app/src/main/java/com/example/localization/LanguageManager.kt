package com.example.localization

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

data class AppLanguageOption(
    val tag: String, // "" means System Default
    val nativeName: String,
    val badgeCode: String,
    val isSystemDefault: Boolean = false,
)

object LanguageManager {

    val supportedLanguages: List<AppLanguageOption> = listOf(
        AppLanguageOption(tag = "", nativeName = "System Default", badgeCode = "SYS", isSystemDefault = true),
        AppLanguageOption(tag = "en", nativeName = "English", badgeCode = "EN"),
        AppLanguageOption(tag = "vi", nativeName = "Tiếng Việt", badgeCode = "VI"),
        AppLanguageOption(tag = "id", nativeName = "Bahasa Indonesia", badgeCode = "ID"),
        AppLanguageOption(tag = "es", nativeName = "Español", badgeCode = "ES"),
        AppLanguageOption(tag = "pt", nativeName = "Português", badgeCode = "PT"),
        AppLanguageOption(tag = "fr", nativeName = "Français", badgeCode = "FR"),
        AppLanguageOption(tag = "de", nativeName = "Deutsch", badgeCode = "DE"),
        AppLanguageOption(tag = "ja", nativeName = "日本語", badgeCode = "JA"),
        AppLanguageOption(tag = "ko", nativeName = "한국어", badgeCode = "KO"),
        AppLanguageOption(tag = "zh-CN", nativeName = "简体中文", badgeCode = "ZH-S"),
        AppLanguageOption(tag = "zh-TW", nativeName = "繁體中文", badgeCode = "ZH-T"),
        AppLanguageOption(tag = "th", nativeName = "ภาษาไทย", badgeCode = "TH"),
    )

    fun applyLanguageTag(tag: String) {
        val locales = if (tag.isBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun findSupportedMatchForSystem(): AppLanguageOption? {
        val sys = Locale.getDefault()
        val lang = sys.language
        val country = sys.country
        return when {
            lang == "zh" && (country.equals("TW", true) || country.equals("HK", true)) ->
                supportedLanguages.firstOrNull { it.tag == "zh-TW" }
            lang == "zh" ->
                supportedLanguages.firstOrNull { it.tag == "zh-CN" }
            lang == "in" || lang == "id" ->
                supportedLanguages.firstOrNull { it.tag == "id" }
            else ->
                supportedLanguages.firstOrNull { !it.isSystemDefault && it.tag.equals(lang, ignoreCase = true) }
        }
    }

    fun displayNameForTag(tag: String): String {
        return supportedLanguages.firstOrNull { it.tag == tag }?.nativeName ?: "System Default"
    }
}
