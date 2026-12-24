package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.GeminiTranslationEngine
import com.example.ai.TextTranslationOutput
import com.example.data.LensLingoDatabase
import com.example.data.OverlayRuntimeState
import com.example.data.OverlaySettings
import com.example.data.PreferencesManager
import com.example.data.ScreenTranslationResult
import com.example.data.SupportedLanguages
import com.example.data.TranslationRecordEntity
import com.example.data.TranslationRepository
import com.example.overlay.OverlayStateHolder
import com.example.overlay.OverlayTranslationService
import com.example.quickaccess.LensLingoShortcutsUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val TAG = "LensLingoViewModel"

sealed interface ImageTranslateUiState {
    data object Idle : ImageTranslateUiState
    data class Loading(val bitmap: Bitmap?) : ImageTranslateUiState
    data class Success(
        val bitmap: Bitmap,
        val result: ScreenTranslationResult,
        val savedRecordId: Long? = null,
    ) : ImageTranslateUiState
    data class Error(val message: String, val bitmap: Bitmap? = null) : ImageTranslateUiState
}

sealed interface TextTranslateUiState {
    data object Idle : TextTranslateUiState
    data class Loading(val statusText: String = "Translating…") : TextTranslateUiState
    data class Success(
        val sourceText: String,
        val output: TextTranslationOutput,
        val targetLangCode: String,
        val savedRecordId: Long? = null,
    ) : TextTranslateUiState
    data class Error(val message: String) : TextTranslateUiState
}

class LensLingoViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val appContext: Context = application.applicationContext
    private val prefs = PreferencesManager.getInstance(appContext)
    private val repository = TranslationRepository(
        LensLingoDatabase.getInstance(appContext).translationDao()
    )
    private val aiEngine = GeminiTranslationEngine()

    val settings: StateFlow<OverlaySettings> = prefs.settings
    val overlayRuntime: StateFlow<OverlayRuntimeState> = OverlayStateHolder.state

    val historyRecords: StateFlow<List<TranslationRecordEntity>> = repository.allRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _imageState = MutableStateFlow<ImageTranslateUiState>(ImageTranslateUiState.Idle)
    val imageState: StateFlow<ImageTranslateUiState> = _imageState.asStateFlow()

    private val _textState = MutableStateFlow<TextTranslateUiState>(TextTranslateUiState.Idle)
    val textState: StateFlow<TextTranslateUiState> = _textState.asStateFlow()

    private val _textInput = MutableStateFlow("")
    val textInput: StateFlow<String> = _textInput.asStateFlow()

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    init {
        runCatching {
            tts = TextToSpeech(appContext, this)
        }
    }

    override fun onInit(status: Int) {
        isTtsReady = status == TextToSpeech.SUCCESS
    }

    override fun onCleared() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        super.onCleared()
    }

    fun updateTextInput(value: String) {
        _textInput.value = value
    }

    fun updateSettings(transform: (OverlaySettings) -> OverlaySettings) {
        prefs.update(transform)
        LensLingoShortcutsUpdater.syncAll(appContext)
        if (overlayRuntime.value.isRunning) {
            runCatching {
                OverlayTranslationService.sendAction(
                    appContext,
                    OverlayTranslationService.ACTION_APPLY_SETTINGS,
                )
            }
        }
    }

    fun swapLanguages() {
        updateSettings { current ->
            val newSource = current.targetLangCode
            val newTarget = if (current.sourceLangCode == "auto") {
                if (current.targetLangCode == "en") "es" else "en"
            } else {
                current.sourceLangCode
            }
            current.copy(sourceLangCode = newSource, targetLangCode = newTarget)
        }
    }

    fun translateImageUri(uri: Uri) {
        viewModelScope.launch {
            _imageState.value = ImageTranslateUiState.Loading(null)
            val bitmap = withContext(Dispatchers.IO) { decodeBitmapFromUri(uri) }
            if (bitmap == null) {
                _imageState.value = ImageTranslateUiState.Error(
                    appContext.getString(R.string.error_empty_image)
                )
                return@launch
            }
            translateBitmapInternal(bitmap)
        }
    }

    fun retranslateCurrentImage() {
        val currentBitmap = when (val state = _imageState.value) {
            is ImageTranslateUiState.Success -> state.bitmap
            is ImageTranslateUiState.Error -> state.bitmap
            is ImageTranslateUiState.Loading -> state.bitmap
            ImageTranslateUiState.Idle -> null
        } ?: return
        viewModelScope.launch {
            translateBitmapInternal(currentBitmap)
        }
    }

    private suspend fun translateBitmapInternal(bitmap: Bitmap) {
        _imageState.value = ImageTranslateUiState.Loading(bitmap)
        val currentSettings = settings.value
        try {
            val result = aiEngine.translateScreenBitmap(
                bitmap = bitmap,
                sourceLangCode = currentSettings.sourceLangCode,
                targetLangCode = currentSettings.targetLangCode,
                includePronunciation = currentSettings.showPronunciation,
            )
            val recordId = if (currentSettings.autoSaveToHistory && result.blocks.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        repository.saveScreenTranslation(
                            mode = "image",
                            targetLangCode = currentSettings.targetLangCode,
                            result = result,
                        )
                    }.getOrNull()
                }
            } else null

            _imageState.value = ImageTranslateUiState.Success(
                bitmap = bitmap,
                result = result,
                savedRecordId = recordId,
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image translation timed out", e)
            _imageState.value = ImageTranslateUiState.Error(
                message = "Translation timed out. Please check your connection and retry.",
                bitmap = bitmap,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image translation failed", e)
            _imageState.value = ImageTranslateUiState.Error(
                message = e.localizedMessage ?: "Failed to translate this image.",
                bitmap = bitmap,
            )
        }
    }

    fun saveCurrentImageToHistory() {
        val state = _imageState.value as? ImageTranslateUiState.Success ?: return
        if (state.result.blocks.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = repository.saveScreenTranslation(
                mode = "image",
                targetLangCode = settings.value.targetLangCode,
                result = state.result,
            )
            _imageState.value = state.copy(savedRecordId = id)
        }
    }

    fun resetImageState() {
        _imageState.value = ImageTranslateUiState.Idle
    }

    fun translateText(overrideText: String? = null) {
        val query = (overrideText ?: _textInput.value).trim()
        if (query.isEmpty()) return
        if (overrideText != null) _textInput.value = overrideText

        viewModelScope.launch {
            _textState.value = TextTranslateUiState.Loading("Translating…")
            val currentSettings = settings.value
            try {
                val output = aiEngine.translateText(
                    text = query,
                    sourceLangCode = currentSettings.sourceLangCode,
                    targetLangCode = currentSettings.targetLangCode,
                    onPartialPreview = { preview ->
                        _textState.value = TextTranslateUiState.Loading(preview)
                    },
                )
                val savedId = if (currentSettings.autoSaveToHistory && output.translatedText.isNotBlank()) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            repository.saveTextTranslation(
                                sourceLang = output.detectedLanguage,
                                targetLangCode = currentSettings.targetLangCode,
                                originalText = query,
                                translatedText = output.translatedText,
                                pronunciation = output.pronunciation,
                            )
                        }.getOrNull()
                    }
                } else null

                _textState.value = TextTranslateUiState.Success(
                    sourceText = query,
                    output = output,
                    targetLangCode = currentSettings.targetLangCode,
                    savedRecordId = savedId,
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Text translation timed out", e)
                _textState.value = TextTranslateUiState.Error("Translation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text translation failed", e)
                _textState.value = TextTranslateUiState.Error(
                    e.localizedMessage ?: "Failed to translate text."
                )
            }
        }
    }

    fun toggleFavorite(record: TranslationRecordEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleFavorite(record.id, record.isFavorite)
        }
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteById(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAll()
        }
    }

    fun copyToClipboard(label: String, text: String) {
        if (text.isBlank()) return
        val cm = appContext.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(appContext, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun speak(text: String, langCode: String) {
        if (!isTtsReady || text.isBlank()) return
        val locale = localeForCode(langCode)
        runCatching {
            tts?.language = locale
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lenslingo_tts")
        }
    }

    fun refreshPreferencesFromService() {
        prefs.refreshFromDisk()
    }

    private fun decodeBitmapFromUri(uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxEdge = 1600
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > maxEdge) {
                        val scale = maxEdge.toFloat() / longest
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1),
                        )
                    }
                }
            } else {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode image uri", e)
            null
        }
    }

    private fun localeForCode(code: String): Locale {
        val option = SupportedLanguages.findByCode(code)
        return when (option.code) {
            "zh-CN" -> Locale.SIMPLIFIED_CHINESE
            "zh-TW" -> Locale.TRADITIONAL_CHINESE
            else -> Locale.forLanguageTag(option.code)
        }
    }
}
