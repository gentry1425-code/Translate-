package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.example.R
import com.example.data.OverlaySettings
import com.example.data.OverlayStyle
import com.example.data.ScreenTranslationResult
import com.example.data.TranslationBlock
import com.example.ui.components.LanguagePairBar
import com.example.ui.theme.HudAccent
import com.example.viewmodel.ImageTranslateUiState
import com.example.viewmodel.TextTranslateUiState
import kotlin.math.roundToInt

enum class TranslateStudioMode { IMAGE, TEXT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateScreen(
    mode: TranslateStudioMode,
    onModeChange: (TranslateStudioMode) -> Unit,
    settings: OverlaySettings,
    imageState: ImageTranslateUiState,
    textState: TextTranslateUiState,
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSelectSource: (String) -> Unit,
    onSelectTarget: (String) -> Unit,
    onSwapLanguages: () -> Unit,
    onPickImage: () -> Unit,
    onRetranslateImage: () -> Unit,
    onResetImage: () -> Unit,
    onTranslateText: () -> Unit,
    onUpdateSettings: ((OverlaySettings) -> OverlaySettings) -> Unit,
    onCopy: (String, String) -> Unit,
    onSpeak: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedBlock by remember { mutableStateOf<TranslationBlock?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Translate Studio",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Inspect screenshots with in-place overlays or translate text directly",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Segmented mode toggle
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StudioTabButton(
                            label = "Screenshot Overlay",
                            selected = mode == TranslateStudioMode.IMAGE,
                            onClick = { onModeChange(TranslateStudioMode.IMAGE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_mode_image"),
                        )
                        StudioTabButton(
                            label = "Text Translate",
                            selected = mode == TranslateStudioMode.TEXT,
                            onClick = { onModeChange(TranslateStudioMode.TEXT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_mode_text"),
                        )
                    }
                }
            }

            item {
                LanguagePairBar(
                    sourceCode = settings.sourceLangCode,
                    targetCode = settings.targetLangCode,
                    onSelectSource = onSelectSource,
                    onSelectTarget = onSelectTarget,
                    onSwap = onSwapLanguages,
                )
            }

            when (mode) {
                TranslateStudioMode.IMAGE -> {
                    item {
                        ImageTranslatorSection(
                            state = imageState,
                            settings = settings,
                            onPickImage = onPickImage,
                            onRetranslate = onRetranslateImage,
                            onReset = onResetImage,
                            onUpdateSettings = onUpdateSettings,
                            onBlockTap = { selectedBlock = it },
                            onCopyAll = { result ->
                                onCopy("Translation", result.combinedTranslated)
                            },
                            onSpeakAll = { result ->
                                onSpeak(result.combinedTranslated, settings.targetLangCode)
                            },
                        )
                    }
                }

                TranslateStudioMode.TEXT -> {
                    item {
                        TextTranslatorSection(
                            textInput = textInput,
                            onTextInputChange = onTextInputChange,
                            state = textState,
                            targetLangCode = settings.targetLangCode,
                            onTranslate = onTranslateText,
                            onCopy = onCopy,
                            onSpeak = onSpeak,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    selectedBlock?.let { block ->
        ModalBottomSheet(
            onDismissRequest = { selectedBlock = null },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "TEXT REGION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "ORIGINAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = block.originalText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "TRANSLATED",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = block.translatedText,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (block.pronunciation.isNotBlank()) {
                            Text(
                                text = block.pronunciation,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onCopy("Translation", block.translatedText) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = { onSpeak(block.translatedText, settings.targetLangCode) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Listen")
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ImageTranslatorSection(
    state: ImageTranslateUiState,
    settings: OverlaySettings,
    onPickImage: () -> Unit,
    onRetranslate: () -> Unit,
    onReset: () -> Unit,
    onUpdateSettings: ((OverlaySettings) -> OverlaySettings) -> Unit,
    onBlockTap: (TranslationBlock) -> Unit,
    onCopyAll: (ScreenTranslationResult) -> Unit,
    onSpeakAll: (ScreenTranslationResult) -> Unit,
) {
    var showOverlay by remember { mutableStateOf(true) }
    var showListView by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (state) {
            ImageTranslateUiState.Idle -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onPickImage)
                        .testTag("pick_image_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.cd_pick_image),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        Text(
                            text = "Select a screenshot or photo",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Uses Android Photo Picker with zero storage permission. Gemini renders translated overlays directly over text regions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onPickImage,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .heightIn(min = 50.dp)
                                .testTag("pick_image_button"),
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Choose Image")
                        }
                    }
                }
            }

            is ImageTranslateUiState.Loading -> {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 260.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        state.bitmap?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Selected screenshot",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio((bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.45f, 2.2f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(Color.Black.copy(alpha = 0.52f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = Color.White)
                                Text(
                                    text = "Detecting & translating text…",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            is ImageTranslateUiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Translation failed",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.bitmap != null) {
                                Button(onClick = onRetranslate, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("Retry")
                                }
                            }
                            TextButton(onClick = onPickImage, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Choose Another")
                            }
                        }
                    }
                }
            }

            is ImageTranslateUiState.Success -> {
                // Toolbar row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${state.result.detectedLanguage} · ${state.result.blocks.size} blocks",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row {
                        IconButton(
                            onClick = { showOverlay = !showOverlay },
                            modifier = Modifier.testTag("toggle_image_overlay_button"),
                        ) {
                            Icon(
                                imageVector = if (showOverlay) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = "Toggle overlay visibility",
                            )
                        }
                        IconButton(
                            onClick = { showListView = !showListView },
                            modifier = Modifier.testTag("toggle_block_list_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ViewAgenda,
                                contentDescription = "Toggle block list view",
                                tint = if (showListView) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onRetranslate) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Re-translate image")
                        }
                        IconButton(onClick = onPickImage) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Pick another image")
                        }
                    }
                }

                // Interactive Image + In-Place Overlay Canvas
                InteractiveOverlayImageCanvas(
                    bitmap = state.bitmap,
                    blocks = if (showOverlay) state.result.blocks else emptyList(),
                    style = settings.overlayStyle,
                    opacity = settings.overlayOpacity,
                    fontScale = settings.fontScale,
                    onBlockTap = onBlockTap,
                )

                // Live Opacity & Style controls directly beneath image
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OverlayStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = settings.overlayStyle == style,
                                    onClick = { onUpdateSettings { it.copy(overlayStyle = style) } },
                                    label = {
                                        Text(
                                            text = when (style) {
                                                OverlayStyle.FROSTED -> "Frosted"
                                                OverlayStyle.SEAMLESS_REPLACE -> "Replace"
                                                OverlayStyle.MINIMAL_OUTLINE -> "Outline"
                                            },
                                            maxLines = 1,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "OPACITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(12.dp))
                            Slider(
                                value = settings.overlayOpacity,
                                onValueChange = { v -> onUpdateSettings { it.copy(overlayOpacity = v) } },
                                valueRange = 0.45f..1.0f,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Quick actions row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onCopyAll(state.result) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("copy_all_image_text"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy All")
                    }
                    Button(
                        onClick = { onSpeakAll(state.result) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Listen")
                    }
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Clear")
                    }
                }

                if (showListView || state.result.blocks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (state.result.blocks.isEmpty()) {
                                "No foreign text regions detected in this image."
                            } else {
                                "Tap any overlay pill above or row below to inspect"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        state.result.blocks.forEach { block ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onBlockTap(block) },
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = block.translatedText,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = block.originalText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveOverlayImageCanvas(
    bitmap: Bitmap,
    blocks: List<TranslationBlock>,
    style: OverlayStyle,
    opacity: Float,
    fontScale: Float,
    onBlockTap: (TranslationBlock) -> Unit,
) {
    val ratio = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)).coerceIn(0.45f, 2.2f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0E1218))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
    ) {
        val canvasW = constraints.maxWidth.toFloat()
        val canvasH = constraints.maxHeight.toFloat()

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Screenshot with translated overlay",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )

        blocks.forEach { block ->
            val leftPx = (block.xmin / 1000f * canvasW).roundToInt()
            val topPx = (block.ymin / 1000f * canvasH).roundToInt()
            val boxW = ((block.xmax - block.xmin) / 1000f * maxWidth.value).coerceAtLeast(38f).dp
            val boxH = ((block.ymax - block.ymin) / 1000f * maxHeight.value).coerceAtLeast(22f).dp

            val bgColor = when (style) {
                OverlayStyle.FROSTED -> Color(0xFF0E1219).copy(alpha = opacity)
                OverlayStyle.SEAMLESS_REPLACE -> {
                    val base = block.bgColorInt()
                    Color(ColorUtils.setAlphaComponent(base, (maxOf(0.86f, opacity) * 255).toInt()))
                }
                OverlayStyle.MINIMAL_OUTLINE -> Color(0xFF0B0F16).copy(alpha = (opacity * 0.7f).coerceIn(0.4f, 0.85f))
            }
            val borderColor = when (style) {
                OverlayStyle.FROSTED -> HudAccent.copy(alpha = 0.5f)
                OverlayStyle.SEAMLESS_REPLACE -> HudAccent.copy(alpha = 0.2f)
                OverlayStyle.MINIMAL_OUTLINE -> HudAccent.copy(alpha = 0.9f)
            }
            val textColor = when (style) {
                OverlayStyle.SEAMLESS_REPLACE -> Color(block.textColorInt())
                else -> Color.White
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(leftPx, topPx) }
                    .width(boxW)
                    .heightIn(min = boxH)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bgColor)
                    .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                    .clickable { onBlockTap(block) }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = block.translatedText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = (9.5f * fontScale).sp,
                        lineHeight = (11.5f * fontScale).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = textColor,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TextTranslatorSection(
    textInput: String,
    onTextInputChange: (String) -> Unit,
    state: TextTranslateUiState,
    targetLangCode: String,
    onTranslate: () -> Unit,
    onCopy: (String, String) -> Unit,
    onSpeak: (String, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = textInput,
            onValueChange = onTextInputChange,
            label = { Text("Enter or paste text") },
            placeholder = { Text("Any phrase, sign, menu item, or message…") },
            minLines = 4,
            maxLines = 8,
            shape = RoundedCornerShape(20.dp),
            trailingIcon = {
                if (textInput.isNotEmpty()) {
                    IconButton(onClick = { onTextInputChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear text")
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("text_translate_input"),
        )

        Button(
            onClick = onTranslate,
            enabled = textInput.isNotBlank() && state !is TextTranslateUiState.Loading,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("text_translate_button"),
        ) {
            if (state is TextTranslateUiState.Loading) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(state.statusText)
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Translate Text", fontWeight = FontWeight.Bold)
            }
        }

        when (state) {
            is TextTranslateUiState.Success -> {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "DETECTED: ${state.output.detectedLanguage.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row {
                                IconButton(
                                    onClick = { onCopy("Translation", state.output.translatedText) },
                                ) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy_text),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(
                                    onClick = { onSpeak(state.output.translatedText, targetLangCode) },
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = stringResource(R.string.cd_speak_text),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }

                        Text(
                            text = state.output.translatedText,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        if (state.output.pronunciation.isNotBlank()) {
                            Text(
                                text = state.output.pronunciation,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        if (state.output.alternativePhasing.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "ALTERNATIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = state.output.alternativePhasing,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            is TextTranslateUiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            else -> Unit
        }
    }
}
