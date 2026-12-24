package com.example

import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.OverlayStatus
import com.example.data.ThemeMode
import com.example.overlay.OverlayStateHolder
import com.example.overlay.OverlayTranslationService
import com.example.quickaccess.LensLingoTileService
import com.example.quickaccess.LensLingoWidgetProvider
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OverlayHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TranslateScreen
import com.example.ui.screens.TranslateStudioMode
import com.example.ui.theme.LensLingoTheme
import com.example.viewmodel.LensLingoViewModel
import kotlinx.coroutines.flow.MutableStateFlow

private enum class AppTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    OVERLAY("overlay", "Overlay", Icons.Rounded.Layers, Icons.Outlined.Layers, "tab_overlay"),
    TRANSLATE("translate", "Translate", Icons.Rounded.Translate, Icons.Outlined.Translate, "tab_translate"),
    HISTORY("history", "History", Icons.Rounded.History, Icons.Outlined.History, "tab_history"),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "tab_settings"),
}

private sealed interface PendingSharePayload {
    data class SharedImage(val uri: Uri) : PendingSharePayload
    data class SharedText(val text: String) : PendingSharePayload
    data object AutoStartOverlay : PendingSharePayload
    data object OpenImagePicker : PendingSharePayload
    data object OpenTextTranslate : PendingSharePayload
}

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_QUICK_LAUNCH = "com.example.ACTION_QUICK_LAUNCH"
        const val EXTRA_LAUNCH_MODE = "extra_launch_mode"
        const val LAUNCH_MODE_AUTO_START_OVERLAY = "auto_start_overlay"
        const val LAUNCH_MODE_IMAGE_PICKER = "open_image_picker"
        const val LAUNCH_MODE_TEXT_TRANSLATE = "open_text_translate"
    }

    private val incomingShareFlow = MutableStateFlow<PendingSharePayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase call
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        captureIncomingShare(intent)

        setContent {
            val vm: LensLingoViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LensLingoTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    LensLingoApp(
                        viewModel = vm,
                        incomingShareFlow = incomingShareFlow,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIncomingShare(intent)
    }

    private fun captureIncomingShare(intent: Intent?) {
        if (intent == null) return
        if (intent.action == ACTION_QUICK_LAUNCH) {
            when (intent.getStringExtra(EXTRA_LAUNCH_MODE)) {
                LAUNCH_MODE_AUTO_START_OVERLAY -> {
                    incomingShareFlow.value = PendingSharePayload.AutoStartOverlay
                }
                LAUNCH_MODE_IMAGE_PICKER -> {
                    incomingShareFlow.value = PendingSharePayload.OpenImagePicker
                }
                LAUNCH_MODE_TEXT_TRANSLATE -> {
                    incomingShareFlow.value = PendingSharePayload.OpenTextTranslate
                }
            }
            return
        }
        if (intent.action != Intent.ACTION_SEND) return
        val mime = intent.type.orEmpty()
        when {
            mime.startsWith("image/") -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    incomingShareFlow.value = PendingSharePayload.SharedImage(uri)
                }
            }

            mime == "text/plain" -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) {
                    incomingShareFlow.value = PendingSharePayload.SharedText(text)
                }
            }
        }
    }
}

@Composable
private fun LensLingoApp(
    viewModel: LensLingoViewModel,
    incomingShareFlow: MutableStateFlow<PendingSharePayload?>,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val runtime by viewModel.overlayRuntime.collectAsStateWithLifecycle()
    val history by viewModel.historyRecords.collectAsStateWithLifecycle()
    val imageState by viewModel.imageState.collectAsStateWithLifecycle()
    val textState by viewModel.textState.collectAsStateWithLifecycle()
    val textInput by viewModel.textInput.collectAsStateWithLifecycle()
    val pendingShare by incomingShareFlow.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.OVERLAY) }
    var studioMode by remember { mutableStateOf(TranslateStudioMode.IMAGE) }
    var showOverlayPermissionDialog by remember { mutableStateOf(false) }

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasNotificationPermission by remember {
        mutableStateOf(checkNotificationPermission(context))
    }

    // Refresh permissions & settings whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasNotificationPermission = checkNotificationPermission(context)
                viewModel.refreshPreferencesFromService()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Back handler returns to Overlay Hub from secondary tabs
    BackHandler(enabled = currentTab != AppTab.OVERLAY) {
        currentTab = AppTab.OVERLAY
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            OverlayTranslationService.startOverlay(context, result.resultCode, result.data!!)
        } else {
            OverlayStateHolder.update {
                it.copy(
                    status = OverlayStatus.ERROR,
                    isRunning = false,
                    errorMessage = context.getString(R.string.error_projection_denied),
                )
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            currentTab = AppTab.TRANSLATE
            studioMode = TranslateStudioMode.IMAGE
            viewModel.translateImageUri(uri)
        }
    }

    // Handle Android Share Sheet & Quick Access (Tile / Widget) launch payloads
    LaunchedEffect(pendingShare) {
        val payload = pendingShare ?: return@LaunchedEffect
        incomingShareFlow.value = null
        when (payload) {
            is PendingSharePayload.SharedImage -> {
                currentTab = AppTab.TRANSLATE
                studioMode = TranslateStudioMode.IMAGE
                viewModel.translateImageUri(payload.uri)
            }
            is PendingSharePayload.SharedText -> {
                currentTab = AppTab.TRANSLATE
                studioMode = TranslateStudioMode.TEXT
                viewModel.translateText(payload.text)
            }
            PendingSharePayload.AutoStartOverlay -> {
                currentTab = AppTab.OVERLAY
                if (!Settings.canDrawOverlays(context)) {
                    showOverlayPermissionDialog = true
                } else {
                    val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
                    projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
                }
            }
            PendingSharePayload.OpenImagePicker -> {
                currentTab = AppTab.TRANSLATE
                studioMode = TranslateStudioMode.IMAGE
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
            PendingSharePayload.OpenTextTranslate -> {
                currentTab = AppTab.TRANSLATE
                studioMode = TranslateStudioMode.TEXT
            }
        }
    }

    fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun triggerStartOverlay() {
        if (!Settings.canDrawOverlays(context)) {
            showOverlayPermissionDialog = true
            return
        }
        val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    fun requestAddQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = context.getSystemService(StatusBarManager::class.java)
            statusBarManager?.requestAddTileService(
                ComponentName(context, LensLingoTileService::class.java),
                context.getString(R.string.qs_tile_label),
                Icon.createWithResource(context, R.drawable.ic_qs_lenslingo),
                ContextCompat.getMainExecutor(context),
            ) { resultCode ->
                val message = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "LensLingo added to Quick Settings!"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "LensLingo is already in your Quick Settings menu."
                    else -> null
                }
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Toast.makeText(
                context,
                "Swipe down twice, tap Edit, and drag LensLingo into Quick Settings.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    fun requestPinHomeWidget() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val provider = ComponentName(context, LensLingoWidgetProvider::class.java)
            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                appWidgetManager.requestPinAppWidget(provider, null, null)
            } else {
                Toast.makeText(
                    context,
                    "Long-press your home screen and pick Widgets → LensLingo.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        } else {
            Toast.makeText(
                context,
                "Long-press your home screen and pick Widgets → LensLingo.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Crossfade(
                        targetState = currentTab,
                        label = "tab_crossfade",
                    ) { tab ->
                        when (tab) {
                            AppTab.OVERLAY -> OverlayHubScreen(
                                settings = settings,
                                runtime = runtime,
                                hasOverlayPermission = hasOverlayPermission,
                                hasNotificationPermission = hasNotificationPermission,
                                onStartOverlayClick = ::triggerStartOverlay,
                                onStopOverlayClick = {
                                    OverlayTranslationService.sendAction(
                                        context,
                                        OverlayTranslationService.ACTION_STOP,
                                    )
                                },
                                onTranslateNowClick = {
                                    OverlayTranslationService.sendAction(
                                        context,
                                        OverlayTranslationService.ACTION_TRANSLATE_NOW,
                                    )
                                },
                                onRequestOverlayPermission = ::openOverlayPermissionSettings,
                                onRequestNotificationPermission = ::openNotificationSettings,
                                onSelectSource = { code ->
                                    viewModel.updateSettings { it.copy(sourceLangCode = code) }
                                },
                                onSelectTarget = { code ->
                                    viewModel.updateSettings { it.copy(targetLangCode = code) }
                                },
                                onSwapLanguages = viewModel::swapLanguages,
                                onUpdateSettings = viewModel::updateSettings,
                                onPickImageShortcut = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onTextTranslateShortcut = {
                                    studioMode = TranslateStudioMode.TEXT
                                    currentTab = AppTab.TRANSLATE
                                },
                            )

                            AppTab.TRANSLATE -> TranslateScreen(
                                mode = studioMode,
                                onModeChange = { studioMode = it },
                                settings = settings,
                                imageState = imageState,
                                textState = textState,
                                textInput = textInput,
                                onTextInputChange = viewModel::updateTextInput,
                                onSelectSource = { code ->
                                    viewModel.updateSettings { it.copy(sourceLangCode = code) }
                                },
                                onSelectTarget = { code ->
                                    viewModel.updateSettings { it.copy(targetLangCode = code) }
                                },
                                onSwapLanguages = viewModel::swapLanguages,
                                onPickImage = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onRetranslateImage = viewModel::retranslateCurrentImage,
                                onResetImage = viewModel::resetImageState,
                                onTranslateText = { viewModel.translateText() },
                                onUpdateSettings = viewModel::updateSettings,
                                onCopy = viewModel::copyToClipboard,
                                onSpeak = viewModel::speak,
                            )

                            AppTab.HISTORY -> HistoryScreen(
                                records = history,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDeleteRecord = viewModel::deleteRecord,
                                onCopy = viewModel::copyToClipboard,
                                onSpeak = viewModel::speak,
                                onStartTranslatingClick = {
                                    currentTab = AppTab.OVERLAY
                                },
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                hasOverlayPermission = hasOverlayPermission,
                                hasNotificationPermission = hasNotificationPermission,
                                onUpdateSettings = viewModel::updateSettings,
                                onOpenOverlaySettings = ::openOverlayPermissionSettings,
                                onOpenNotificationSettings = ::openNotificationSettings,
                                onAddQuickSettingsTile = ::requestAddQuickSettingsTile,
                                onPinHomeWidget = ::requestPinHomeWidget,
                                onClearHistory = viewModel::clearHistory,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showOverlayPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showOverlayPermissionDialog = false },
            title = { Text("Enable Floating Overlay") },
            text = {
                Text(
                    "To render translated text directly on top of other apps in real time, " +
                        "allow \"Display over other apps\" for LensLingo on the next screen."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOverlayPermissionDialog = false
                        openOverlayPermissionSettings()
                    },
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverlayPermissionDialog = false }) {
                    Text("Not Now")
                }
            },
        )
    }
}

private fun checkNotificationPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
