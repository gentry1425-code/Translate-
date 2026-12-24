package com.example.quickaccess

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.OverlayStatus
import com.example.data.PreferencesManager
import com.example.data.SupportedLanguages
import com.example.overlay.OverlayStateHolder
import com.example.overlay.OverlayTranslationService

class LensLingoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (widgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            LensLingoShortcutsUpdater.updateWidgets(context)
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.quickaccess.ACTION_REFRESH_WIDGET"

        fun buildRemoteViews(context: Context): RemoteViews {
            val prefs = PreferencesManager.getInstance(context).apply { refreshFromDisk() }
            val settings = prefs.settings.value
            val runtime = OverlayStateHolder.state.value

            val srcShort = SupportedLanguages.findByCode(settings.sourceLangCode, allowAuto = true).shortCode
            val dstShort = SupportedLanguages.findByCode(settings.targetLangCode).shortCode

            val views = RemoteViews(context.packageName, R.layout.widget_lenslingo)
            views.setTextViewText(R.id.widget_lang_badge, "$srcShort → $dstShort")

            when {
                runtime.status == OverlayStatus.TRANSLATING -> {
                    views.setImageViewResource(R.id.widget_status_dot, R.drawable.bg_widget_dot_scanning)
                    views.setTextViewText(R.id.widget_status_text, "SCANNING…")
                }
                runtime.isRunning -> {
                    views.setImageViewResource(R.id.widget_status_dot, R.drawable.bg_widget_dot_live)
                    views.setTextViewText(
                        R.id.widget_status_text,
                        if (runtime.isAutoRealtime) "LIVE · ${runtime.blockCount} BLOCKS" else "ACTIVE",
                    )
                }
                else -> {
                    views.setImageViewResource(R.id.widget_status_dot, R.drawable.bg_widget_dot_idle)
                    views.setTextViewText(
                        R.id.widget_status_text,
                        context.getString(R.string.widget_status_ready),
                    )
                }
            }

            // Tap card header to open the app normally
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context,
                    100,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )

            // Primary action: Stop overlay if running, otherwise launch MainActivity to start overlay
            if (runtime.isRunning) {
                views.setInt(R.id.widget_btn_primary, "setBackgroundResource", R.drawable.bg_widget_stop_btn)
                views.setImageViewResource(R.id.widget_btn_primary_icon, R.drawable.ic_widget_stop)
                views.setTextViewText(
                    R.id.widget_btn_primary_label,
                    context.getString(R.string.widget_action_stop),
                )
                val stopIntent = Intent(context, OverlayTranslationService::class.java).apply {
                    action = OverlayTranslationService.ACTION_STOP
                }
                views.setOnClickPendingIntent(
                    R.id.widget_btn_primary,
                    PendingIntent.getService(
                        context,
                        101,
                        stopIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            } else {
                views.setInt(R.id.widget_btn_primary, "setBackgroundResource", R.drawable.bg_widget_primary_btn)
                views.setImageViewResource(R.id.widget_btn_primary_icon, R.drawable.ic_widget_play)
                views.setTextViewText(
                    R.id.widget_btn_primary_label,
                    context.getString(R.string.widget_action_start),
                )
                val startIntent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_QUICK_LAUNCH
                    putExtra(MainActivity.EXTRA_LAUNCH_MODE, MainActivity.LAUNCH_MODE_AUTO_START_OVERLAY)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                views.setOnClickPendingIntent(
                    R.id.widget_btn_primary,
                    PendingIntent.getActivity(
                        context,
                        102,
                        startIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }

            // Screenshot shortcut
            val imageIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_QUICK_LAUNCH
                putExtra(MainActivity.EXTRA_LAUNCH_MODE, MainActivity.LAUNCH_MODE_IMAGE_PICKER)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_image,
                PendingIntent.getActivity(
                    context,
                    103,
                    imageIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )

            // Text shortcut
            val textIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_QUICK_LAUNCH
                putExtra(MainActivity.EXTRA_LAUNCH_MODE, MainActivity.LAUNCH_MODE_TEXT_TRANSLATE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_text,
                PendingIntent.getActivity(
                    context,
                    104,
                    textIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )

            return views
        }
    }
}

object LensLingoShortcutsUpdater {
    fun syncAll(context: Context) {
        updateWidgets(context)
        requestTileRefresh(context)
    }

    fun updateWidgets(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, LensLingoWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                val views = LensLingoWidgetProvider.buildRemoteViews(context)
                for (id in ids) {
                    manager.updateAppWidget(id, views)
                }
            }
        }
    }

    fun requestTileRefresh(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, LensLingoTileService::class.java),
                )
            }
        }
    }
}
