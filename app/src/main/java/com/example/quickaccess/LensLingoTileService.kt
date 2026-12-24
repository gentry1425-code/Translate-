package com.example.quickaccess

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.data.OverlayStatus
import com.example.data.PreferencesManager
import com.example.data.SupportedLanguages
import com.example.overlay.OverlayStateHolder
import com.example.overlay.OverlayTranslationService

class LensLingoTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val runtime = OverlayStateHolder.state.value
        if (runtime.isRunning) {
            OverlayTranslationService.sendAction(this, OverlayTranslationService.ACTION_STOP)
            qsTile?.apply {
                state = Tile.STATE_INACTIVE
                label = getString(R.string.app_name)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    subtitle = getString(R.string.qs_tile_subtitle_idle)
                }
                updateTile()
            }
            return
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_QUICK_LAUNCH
            putExtra(MainActivity.EXTRA_LAUNCH_MODE, MainActivity.LAUNCH_MODE_AUTO_START_OVERLAY)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_QS_LAUNCH,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val runtime = OverlayStateHolder.state.value
        val settings = PreferencesManager.getInstance(this).apply { refreshFromDisk() }.settings.value
        val src = SupportedLanguages.findByCode(settings.sourceLangCode, allowAuto = true).shortCode
        val dst = SupportedLanguages.findByCode(settings.targetLangCode).shortCode

        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_lenslingo)
        tile.label = getString(R.string.app_name)

        if (runtime.isRunning) {
            tile.state = Tile.STATE_ACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = when (runtime.status) {
                    OverlayStatus.TRANSLATING -> "Scanning…"
                    else -> if (runtime.isAutoRealtime) "LIVE · $src→$dst" else "$src→$dst"
                }
            }
        } else {
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "Start · $src→$dst"
            }
        }
        tile.updateTile()
    }

    companion object {
        private const val REQUEST_CODE_QS_LAUNCH = 7201
    }
}
