package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.OverlaySettings
import com.example.data.OverlayStyle
import com.example.data.ThemeMode
import com.example.ui.components.OverlayPreviewMiniCanvas
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: OverlaySettings,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    onUpdateSettings: ((OverlaySettings) -> OverlaySettings) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onAddQuickSettingsTile: () -> Unit,
    onPinHomeWidget: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showClearDialog by remember { mutableStateOf(false) }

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
                        text = "Overlay Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Tune real-time rendering style, legibility, and privacy controls",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                OverlayPreviewMiniCanvas(
                    style = settings.overlayStyle,
                    opacity = settings.overlayOpacity,
                    fontScale = settings.fontScale,
                    showPronunciation = settings.showPronunciation,
                    showHudChip = settings.showHudStatusChip,
                )
            }

            // Visual tuning card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "RENDERING STYLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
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

                        SliderSettingRow(
                            label = "Background Opacity",
                            valueText = "${(settings.overlayOpacity * 100).roundToInt()}%",
                            value = settings.overlayOpacity,
                            valueRange = 0.45f..1.0f,
                            onValueChange = { v -> onUpdateSettings { it.copy(overlayOpacity = v) } },
                        )

                        SliderSettingRow(
                            label = "Overlay Text Scale",
                            valueText = "${(settings.fontScale * 100).roundToInt()}%",
                            value = settings.fontScale,
                            valueRange = 0.75f..1.35f,
                            onValueChange = { v -> onUpdateSettings { it.copy(fontScale = v) } },
                        )

                        SliderSettingRow(
                            label = "Auto Scan Interval",
                            valueText = "${String.format("%.1f", settings.realtimeIntervalSeconds)}s",
                            value = settings.realtimeIntervalSeconds,
                            valueRange = 2.0f..8.0f,
                            onValueChange = { v -> onUpdateSettings { it.copy(realtimeIntervalSeconds = v) } },
                        )
                    }
                }
            }

            // Behavior toggles
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SwitchSettingRow(
                            title = "Show Pronunciation",
                            subtitle = "Display romanization for non-Latin scripts",
                            checked = settings.showPronunciation,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(showPronunciation = c) } },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Floating Status Chip",
                            subtitle = "Show live language pair & block count at top edge",
                            checked = settings.showHudStatusChip,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(showHudStatusChip = c) } },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow(
                            title = "Auto-Save History",
                            subtitle = "Store captured translations privately on this device",
                            checked = settings.autoSaveToHistory,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(autoSaveToHistory = c) } },
                        )
                    }
                }
            }

            // Theme selector
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "APPEARANCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // Quick Access shortcuts (Drop-down tile & Home screen widget)
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(
                            text = "QUICK ACCESS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                        )
                        SettingsActionRow(
                            title = "Add drop-down menu tile",
                            badge = "ADD TILE",
                            onClick = onAddQuickSettingsTile,
                            modifier = Modifier.testTag("add_qs_tile_button"),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            title = "Add home screen widget",
                            badge = "PIN WIDGET",
                            onClick = onPinHomeWidget,
                            modifier = Modifier.testTag("pin_widget_button"),
                        )
                    }
                }
            }

            // Permissions & Data
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingsActionRow(
                            title = "Display over other apps",
                            badge = if (hasOverlayPermission) "ALLOWED" else "REQUIRED",
                            onClick = onOpenOverlaySettings,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            title = "Overlay notifications",
                            badge = if (hasNotificationPermission) "ON" else "OFF",
                            onClick = onOpenNotificationSettings,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            title = "Clear translation history",
                            badge = "DELETE",
                            isDestructive = true,
                            onClick = { showClearDialog = true },
                            modifier = Modifier.testTag("clear_history_button"),
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear all saved history?") },
            text = { Text("This deletes every local overlay, screenshot, and text translation stored on this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearHistory()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
        )
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    badge: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = if (isDestructive) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            color = if (isDestructive) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
        )
    }
}
