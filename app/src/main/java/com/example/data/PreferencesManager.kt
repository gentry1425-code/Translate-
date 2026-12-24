package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<OverlaySettings> = _settings.asStateFlow()

    private fun readSettings(): OverlaySettings {
        return OverlaySettings(
            sourceLangCode = prefs.getString(KEY_SOURCE_LANG, "auto") ?: "auto",
            targetLangCode = prefs.getString(KEY_TARGET_LANG, "en") ?: "en",
            overlayStyle = OverlayStyle.fromId(
                prefs.getString(KEY_OVERLAY_STYLE, OverlayStyle.FROSTED.id) ?: OverlayStyle.FROSTED.id
            ),
            overlayOpacity = prefs.getFloat(KEY_OPACITY, 0.90f).coerceIn(0.45f, 1.0f),
            fontScale = prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.75f, 1.4f),
            autoRealtimeEnabled = prefs.getBoolean(KEY_AUTO_REALTIME, true),
            realtimeIntervalSeconds = prefs.getFloat(KEY_INTERVAL_SEC, 3.5f).coerceIn(2.0f, 8.0f),
            showPronunciation = prefs.getBoolean(KEY_SHOW_PRONUNCIATION, true),
            showHudStatusChip = prefs.getBoolean(KEY_SHOW_HUD_CHIP, true),
            autoSaveToHistory = prefs.getBoolean(KEY_AUTO_SAVE_HISTORY, true),
            themeMode = ThemeMode.fromId(
                prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.id) ?: ThemeMode.SYSTEM.id
            ),
        )
    }

    fun update(transform: (OverlaySettings) -> OverlaySettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString(KEY_SOURCE_LANG, next.sourceLangCode)
            .putString(KEY_TARGET_LANG, next.targetLangCode)
            .putString(KEY_OVERLAY_STYLE, next.overlayStyle.id)
            .putFloat(KEY_OPACITY, next.overlayOpacity)
            .putFloat(KEY_FONT_SCALE, next.fontScale)
            .putBoolean(KEY_AUTO_REALTIME, next.autoRealtimeEnabled)
            .putFloat(KEY_INTERVAL_SEC, next.realtimeIntervalSeconds)
            .putBoolean(KEY_SHOW_PRONUNCIATION, next.showPronunciation)
            .putBoolean(KEY_SHOW_HUD_CHIP, next.showHudStatusChip)
            .putBoolean(KEY_AUTO_SAVE_HISTORY, next.autoSaveToHistory)
            .putString(KEY_THEME_MODE, next.themeMode.id)
            .apply()
    }

    fun refreshFromDisk() {
        _settings.value = readSettings()
    }

    companion object {
        private const val PREFS_NAME = "lenslingo_prefs"
        private const val KEY_SOURCE_LANG = "source_lang"
        private const val KEY_TARGET_LANG = "target_lang"
        private const val KEY_OVERLAY_STYLE = "overlay_style"
        private const val KEY_OPACITY = "overlay_opacity"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_AUTO_REALTIME = "auto_realtime"
        private const val KEY_INTERVAL_SEC = "interval_sec"
        private const val KEY_SHOW_PRONUNCIATION = "show_pronunciation"
        private const val KEY_SHOW_HUD_CHIP = "show_hud_chip"
        private const val KEY_AUTO_SAVE_HISTORY = "auto_save_history"
        private const val KEY_THEME_MODE = "theme_mode"

        @Volatile
        private var instance: PreferencesManager? = null

        fun getInstance(context: Context): PreferencesManager {
            return instance ?: synchronized(this) {
                instance ?: PreferencesManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
