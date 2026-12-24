package com.example.data

import android.graphics.Color as AndroidColor
import org.json.JSONArray
import org.json.JSONObject

data class LanguageOption(
    val code: String,
    val name: String,
    val nativeName: String,
    val shortCode: String,
)

object SupportedLanguages {
    val autoDetect = LanguageOption("auto", "Auto-detect", "Detect language", "AUTO")

    val allTargets: List<LanguageOption> = listOf(
        LanguageOption("en", "English", "English", "EN"),
        LanguageOption("es", "Spanish", "Español", "ES"),
        LanguageOption("ja", "Japanese", "日本語", "JA"),
        LanguageOption("ko", "Korean", "한국어", "KO"),
        LanguageOption("zh-CN", "Chinese (Simplified)", "简体中文", "ZH"),
        LanguageOption("zh-TW", "Chinese (Traditional)", "繁體中文", "TW"),
        LanguageOption("fr", "French", "Français", "FR"),
        LanguageOption("de", "German", "Deutsch", "DE"),
        LanguageOption("it", "Italian", "Italiano", "IT"),
        LanguageOption("pt", "Portuguese", "Português", "PT"),
        LanguageOption("ru", "Russian", "Русский", "RU"),
        LanguageOption("ar", "Arabic", "العربية", "AR"),
        LanguageOption("hi", "Hindi", "हिन्दी", "HI"),
        LanguageOption("th", "Thai", "ไทย", "TH"),
        LanguageOption("vi", "Vietnamese", "Tiếng Việt", "VI"),
        LanguageOption("id", "Indonesian", "Bahasa Indonesia", "ID"),
        LanguageOption("tr", "Turkish", "Türkçe", "TR"),
        LanguageOption("nl", "Dutch", "Nederlands", "NL"),
        LanguageOption("pl", "Polish", "Polski", "PL"),
        LanguageOption("uk", "Ukrainian", "Українська", "UK"),
    )

    val allSources: List<LanguageOption> = listOf(autoDetect) + allTargets

    fun findByCode(code: String, allowAuto: Boolean = false): LanguageOption {
        if (allowAuto && code == autoDetect.code) return autoDetect
        return allTargets.firstOrNull { it.code == code } ?: allTargets.first()
    }
}

enum class OverlayStyle(
    val id: String,
    val label: String,
    val description: String,
) {
    FROSTED(
        id = "frosted",
        label = "Frosted Glass",
        description = "Dark translucent pill for sharp legibility over any background",
    ),
    SEAMLESS_REPLACE(
        id = "replace",
        label = "Seamless Replace",
        description = "Matches sampled screen colors to blend translated text in place",
    ),
    MINIMAL_OUTLINE(
        id = "minimal",
        label = "Minimal Outline",
        description = "Light tint with hairline cobalt frame to preserve underlying art",
    );

    companion object {
        fun fromId(id: String): OverlayStyle =
            entries.firstOrNull { it.id == id } ?: FROSTED
    }
}

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromId(id: String): ThemeMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class TranslationBlock(
    val id: Int,
    val originalText: String,
    val translatedText: String,
    val pronunciation: String = "",
    val ymin: Int, // 0..1000 normalized
    val xmin: Int,
    val ymax: Int,
    val xmax: Int,
    val bgHex: String = "#141820",
    val textHex: String = "#FFFFFF",
) {
    fun bgColorInt(fallback: Int = AndroidColor.parseColor("#141820")): Int =
        safeParseColor(bgHex, fallback)

    fun textColorInt(fallback: Int = AndroidColor.WHITE): Int =
        safeParseColor(textHex, fallback)
}

data class ScreenTranslationResult(
    val detectedLanguage: String,
    val detectedLanguageCode: String,
    val blocks: List<TranslationBlock>,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val timestampMs: Long = System.currentTimeMillis(),
) {
    val combinedOriginal: String
        get() = blocks.joinToString("\n") { it.originalText }

    val combinedTranslated: String
        get() = blocks.joinToString("\n") { it.translatedText }
}

data class OverlaySettings(
    val sourceLangCode: String = "auto",
    val targetLangCode: String = "en",
    val overlayStyle: OverlayStyle = OverlayStyle.FROSTED,
    val overlayOpacity: Float = 0.90f,
    val fontScale: Float = 1.0f,
    val autoRealtimeEnabled: Boolean = true,
    val realtimeIntervalSeconds: Float = 3.5f,
    val showPronunciation: Boolean = true,
    val showHudStatusChip: Boolean = true,
    val autoSaveToHistory: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

enum class OverlayStatus {
    STOPPED,
    IDLE,
    CAPTURING,
    TRANSLATING,
    ACTIVE,
    PAUSED,
    ERROR,
}

data class OverlayRuntimeState(
    val status: OverlayStatus = OverlayStatus.STOPPED,
    val isRunning: Boolean = false,
    val isAutoRealtime: Boolean = false,
    val detectedLanguage: String = "",
    val blockCount: Int = 0,
    val lastTranslatedAtMs: Long = 0L,
    val errorMessage: String? = null,
    val lastResult: ScreenTranslationResult? = null,
    val isOverlayVisible: Boolean = true,
)

fun safeParseColor(hex: String, fallback: Int): Int {
    return try {
        val cleaned = hex.trim()
        if (cleaned.startsWith("#") && (cleaned.length == 7 || cleaned.length == 9)) {
            AndroidColor.parseColor(cleaned)
        } else {
            fallback
        }
    } catch (_: IllegalArgumentException) {
        fallback
    }
}

fun encodeBlocksToJson(blocks: List<TranslationBlock>): String {
    val array = JSONArray()
    blocks.forEach { block ->
        val obj = JSONObject().apply {
            put("id", block.id)
            put("originalText", block.originalText)
            put("translatedText", block.translatedText)
            put("pronunciation", block.pronunciation)
            put("ymin", block.ymin)
            put("xmin", block.xmin)
            put("ymax", block.ymax)
            put("xmax", block.xmax)
            put("bgHex", block.bgHex)
            put("textHex", block.textHex)
        }
        array.put(obj)
    }
    return array.toString()
}

fun decodeBlocksFromJson(raw: String): List<TranslationBlock> {
    if (raw.isBlank()) return emptyList()
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { idx ->
            val obj = array.getJSONObject(idx)
            TranslationBlock(
                id = obj.optInt("id", idx),
                originalText = obj.optString("originalText"),
                translatedText = obj.optString("translatedText"),
                pronunciation = obj.optString("pronunciation"),
                ymin = obj.optInt("ymin", 0).coerceIn(0, 1000),
                xmin = obj.optInt("xmin", 0).coerceIn(0, 1000),
                ymax = obj.optInt("ymax", 100).coerceIn(0, 1000),
                xmax = obj.optInt("xmax", 100).coerceIn(0, 1000),
                bgHex = obj.optString("bgHex", "#141820"),
                textHex = obj.optString("textHex", "#FFFFFF"),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}
