package com.example.ai

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.example.data.ScreenTranslationResult
import com.example.data.SupportedLanguages
import com.example.data.TranslationBlock
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "GeminiTranslationEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_EDGE = 1280

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class TextTranslationOutput(
    val detectedLanguage: String,
    val translatedText: String,
    val pronunciation: String,
    val alternativePhasing: String,
)

class GeminiTranslationEngine {

    private val screenTranslationSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(
                description = "Human-readable name of the dominant source language detected on screen (e.g., Japanese, Spanish, Korean)."
            ),
            "detectedLanguageCode" to Schema.string(
                description = "Short ISO language code (e.g., ja, es, ko, fr, zh-CN, en)."
            ),
            "blocks" to Schema.array(
                description = "Visible text regions detected in the image with normalized bounding boxes (0 to 1000 scale).",
                items = Schema.obj(
                    properties = mapOf(
                        "originalText" to Schema.string(description = "Exact original visible text in the region."),
                        "translatedText" to Schema.string(description = "Natural, concise translation into the target language."),
                        "pronunciation" to Schema.string(description = "Romanization or phonetic reading if non-Latin script, otherwise empty string."),
                        "ymin" to Schema.integer(description = "Top edge of bounding box normalized 0..1000."),
                        "xmin" to Schema.integer(description = "Left edge of bounding box normalized 0..1000."),
                        "ymax" to Schema.integer(description = "Bottom edge of bounding box normalized 0..1000."),
                        "xmax" to Schema.integer(description = "Right edge of bounding box normalized 0..1000."),
                        "bgHex" to Schema.string(description = "Approximate dominant background hex color immediately behind the text, like #FFFFFF or #1A1D24."),
                        "textHex" to Schema.string(description = "High-contrast readable foreground text hex color matching the surface, like #121418 or #FFFFFF."),
                    ),
                    optionalProperties = listOf("pronunciation", "bgHex", "textHex")
                )
            )
        ),
        optionalProperties = listOf("detectedLanguageCode")
    )

    private val textTranslationSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(description = "Name of the detected source language."),
            "translatedText" to Schema.string(description = "Accurate, natural translation into the target language."),
            "pronunciation" to Schema.string(description = "Phonetic reading/romanization if non-Latin script, else empty string."),
            "alternativePhasing" to Schema.string(description = "Optional shorter or more casual phrasing alternative, else empty string."),
        ),
        optionalProperties = listOf("pronunciation", "alternativePhasing")
    )

    private fun screenConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = screenTranslationSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = textTranslationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryScreenModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = screenConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are LensLingo, a precision real-time screen OCR and translation engine. " +
                        "Detect every meaningful visible text block (headings, buttons, chat bubbles, menus, labels, paragraphs) " +
                        "and return accurate bounding boxes normalized strictly from 0 to 1000 relative to image width/height. " +
                        "Group tightly adjacent words belonging to the same line or paragraph/button into one clean block instead of single-letter fragments. " +
                        "Skip decorative watermarks, tiny status-bar battery icons, or clocks unless meaningful. " +
                        "Keep translations concise so they fit naturally on screen over the original elements. " +
                        "If text is already in the target language, still return it only if mixed-language content exists, otherwise keep blocks clean."
                )
            }
        )
    }

    private val fallbackScreenModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = screenConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are LensLingo, a precision real-time screen OCR and translation engine. " +
                        "Detect every meaningful visible text block (headings, buttons, chat bubbles, menus, labels, paragraphs) " +
                        "and return accurate bounding boxes normalized strictly from 0 to 1000 relative to image width/height. " +
                        "Group tightly adjacent words belonging to the same line or paragraph/button into one clean block instead of single-letter fragments. " +
                        "Skip decorative watermarks, tiny status-bar battery icons, or clocks unless meaningful. " +
                        "Keep translations concise so they fit naturally on screen over the original elements. " +
                        "If text is already in the target language, still return it only if mixed-language content exists, otherwise keep blocks clean."
                )
            }
        )
    }

    private val primaryTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun translateScreenBitmap(
        bitmap: Bitmap,
        sourceLangCode: String,
        targetLangCode: String,
        includePronunciation: Boolean = true,
    ): ScreenTranslationResult {
        val scaledBitmap = withContext(Dispatchers.Default) {
            scaleBitmapIfNeeded(bitmap, MAX_IMAGE_EDGE)
        }
        val sourceOption = SupportedLanguages.findByCode(sourceLangCode, allowAuto = true)
        val targetOption = SupportedLanguages.findByCode(targetLangCode, allowAuto = false)
        val sourceInstruction = if (sourceOption.code == "auto") {
            "Auto-detect the source language."
        } else {
            "Assume source text is primarily in ${sourceOption.name} (${sourceOption.code})."
        }
        val pronInstruction = if (includePronunciation) {
            "Provide romanization/pronunciation for non-Latin scripts."
        } else {
            "Leave pronunciation empty."
        }

        val prompt = content {
            image(scaledBitmap)
            text(
                "$sourceInstruction Translate all meaningful visible text elements into ${targetOption.name} (${targetOption.code}). " +
                    "$pronInstruction " +
                    "Return JSON matching the schema with normalized 0..1000 bounding box coordinates (ymin, xmin, ymax, xmax), " +
                    "plus sampled bgHex and contrasting textHex. Prioritize text blocks that are NOT already in ${targetOption.name}, " +
                    "or if all text is in ${targetOption.name} return a single block or empty list."
            )
        }

        val rawJson = runWithFallback(
            primary = primaryScreenModel,
            fallback = fallbackScreenModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Translation model returned an empty response.")
        }

        return withContext(Dispatchers.Default) {
            parseScreenTranslation(rawJson, scaledBitmap, bitmap.width, bitmap.height)
        }.also {
            if (scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    suspend fun translateText(
        text: String,
        sourceLangCode: String,
        targetLangCode: String,
        onPartialPreview: ((String) -> Unit)? = null,
    ): TextTranslationOutput {
        val sourceOption = SupportedLanguages.findByCode(sourceLangCode, allowAuto = true)
        val targetOption = SupportedLanguages.findByCode(targetLangCode, allowAuto = false)
        val sourceInstruction = if (sourceOption.code == "auto") {
            "Auto-detect the source language."
        } else {
            "The source language is ${sourceOption.name} (${sourceOption.code})."
        }

        val prompt = "$sourceInstruction Translate the following text naturally and accurately into ${targetOption.name} (${targetOption.code}). " +
            "Provide pronunciation/romanization when the source or target uses a non-Latin script, and a concise alternative phrasing if helpful.\n\nText:\n$text"

        val rawJson = runWithFallback(
            primary = primaryTextModel,
            fallback = fallbackTextModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialPreview?.invoke("Translating…")
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Translation model returned an empty response.")
        }

        val json = JSONObject(rawJson)
        return TextTranslationOutput(
            detectedLanguage = json.optString("detectedLanguage", sourceOption.name),
            translatedText = json.optString("translatedText"),
            pronunciation = json.optString("pronunciation"),
            alternativePhasing = json.optString("alternativePhasing"),
        )
    }

    private fun parseScreenTranslation(
        rawJson: String,
        sampleBitmap: Bitmap,
        originalWidth: Int,
        originalHeight: Int,
    ): ScreenTranslationResult {
        val root = JSONObject(rawJson)
        val detectedLang = root.optString("detectedLanguage", "Detected")
        val detectedCode = root.optString("detectedLanguageCode", "")
        val blocksArray = root.optJSONArray("blocks")

        val blocks = mutableListOf<TranslationBlock>()
        if (blocksArray != null) {
            for (i in 0 until blocksArray.length()) {
                val obj = blocksArray.optJSONObject(i) ?: continue
                val translated = obj.optString("translatedText").trim()
                val original = obj.optString("originalText").trim()
                if (translated.isEmpty() && original.isEmpty()) continue

                val ymin = obj.optInt("ymin", 0).coerceIn(0, 995)
                val xmin = obj.optInt("xmin", 0).coerceIn(0, 995)
                val ymax = obj.optInt("ymax", (ymin + 50)).coerceIn(ymin + 5, 1000)
                val xmax = obj.optInt("xmax", (xmin + 100)).coerceIn(xmin + 5, 1000)

                val sampledBg = sampleBoxBorderHex(sampleBitmap, xmin, ymin, xmax, ymax)
                val modelBg = obj.optString("bgHex").trim()
                val bgHex = if (modelBg.startsWith("#") && modelBg.length == 7) modelBg else sampledBg
                val modelText = obj.optString("textHex").trim()
                val textHex = if (modelText.startsWith("#") && modelText.length == 7) {
                    modelText
                } else {
                    contrastingTextHex(bgHex)
                }

                blocks.add(
                    TranslationBlock(
                        id = i,
                        originalText = original,
                        translatedText = translated.ifEmpty { original },
                        pronunciation = obj.optString("pronunciation").trim(),
                        ymin = ymin,
                        xmin = xmin,
                        ymax = ymax,
                        xmax = xmax,
                        bgHex = bgHex,
                        textHex = textHex,
                    )
                )
            }
        }

        return ScreenTranslationResult(
            detectedLanguage = detectedLang,
            detectedLanguageCode = detectedCode,
            blocks = blocks,
            sourceWidth = originalWidth,
            sourceHeight = originalHeight,
        )
    }

    private fun scaleBitmapIfNeeded(source: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxEdge || source.width <= 0 || source.height <= 0) {
            return source
        }
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val targetW = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun sampleBoxBorderHex(
        bitmap: Bitmap,
        xmin: Int,
        ymin: Int,
        xmax: Int,
        ymax: Int,
    ): String {
        return try {
            val w = bitmap.width - 1
            val h = bitmap.height - 1
            val px = listOf(
                Pair((xmin / 1000f * w).toInt().coerceIn(0, w), (ymin / 1000f * h).toInt().coerceIn(0, h)),
                Pair((xmax / 1000f * w).toInt().coerceIn(0, w), (ymin / 1000f * h).toInt().coerceIn(0, h)),
                Pair((xmin / 1000f * w).toInt().coerceIn(0, w), (ymax / 1000f * h).toInt().coerceIn(0, h)),
                Pair((xmax / 1000f * w).toInt().coerceIn(0, w), (ymax / 1000f * h).toInt().coerceIn(0, h)),
            )
            var r = 0
            var g = 0
            var b = 0
            px.forEach { (x, y) ->
                val c = bitmap.getPixel(x, y)
                r += Color.red(c)
                g += Color.green(c)
                b += Color.blue(c)
            }
            val n = px.size
            String.format("#%02X%02X%02X", r / n, g / n, b / n)
        } catch (_: Exception) {
            "#141820"
        }
    }

    private fun contrastingTextHex(bgHex: String): String {
        return try {
            val c = Color.parseColor(bgHex)
            val luminance = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
            if (luminance > 0.56) "#121418" else "#FFFFFF"
        } catch (_: Exception) {
            "#FFFFFF"
        }
    }
}
