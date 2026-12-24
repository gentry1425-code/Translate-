package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LanguageOption
import com.example.data.OverlayStyle
import com.example.data.SupportedLanguages
import com.example.ui.theme.HudAccent
import com.example.ui.theme.LiveEmeraldBright

@Composable
fun LanguagePairBar(
    sourceCode: String,
    targetCode: String,
    onSelectSource: (String) -> Unit,
    onSelectTarget: (String) -> Unit,
    onSwap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickingSource by remember { mutableStateOf<Boolean?>(null) }
    var swapRotation by remember { mutableStateOf(0f) }
    val animatedRotation by animateFloatAsState(
        targetValue = swapRotation,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
        label = "swap_rotation",
    )

    val source = SupportedLanguages.findByCode(sourceCode, allowAuto = true)
    val target = SupportedLanguages.findByCode(targetCode, allowAuto = false)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LanguagePillButton(
                label = "FROM",
                option = source,
                modifier = Modifier
                    .weight(1f)
                    .testTag("source_language_button"),
                onClick = { pickingSource = true },
            )

            IconButton(
                onClick = {
                    swapRotation += 180f
                    onSwap()
                },
                modifier = Modifier
                    .testTag("swap_languages_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = stringResource(R.string.cd_swap_languages),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(animatedRotation),
                    )
                }
            }

            LanguagePillButton(
                label = "TO",
                option = target,
                modifier = Modifier
                    .weight(1f)
                    .testTag("target_language_button"),
                onClick = { pickingSource = false },
            )
        }
    }

    pickingSource?.let { isSource ->
        LanguagePickerSheet(
            title = if (isSource) "Translate from" else "Translate into",
            options = if (isSource) SupportedLanguages.allSources else SupportedLanguages.allTargets,
            selectedCode = if (isSource) sourceCode else targetCode,
            onDismiss = { pickingSource = null },
            onSelected = { code ->
                if (isSource) onSelectSource(code) else onSelectTarget(code)
                pickingSource = null
            },
        )
    }
}

@Composable
private fun LanguagePillButton(
    label: String,
    option: LanguageOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$label · ${option.shortCode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(Modifier.height(1.dp))
            Text(
                text = option.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
    title: String,
    options: List<LanguageOption>,
    selectedCode: String,
    onDismiss: () -> Unit,
    onSelected: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, options) {
        if (query.isBlank()) options
        else {
            val q = query.trim().lowercase()
            options.filter {
                it.name.lowercase().contains(q) ||
                    it.nativeName.lowercase().contains(q) ||
                    it.shortCode.lowercase().contains(q)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search language or code") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("language_search_input"),
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(filtered, key = { it.code }) { option ->
                    val isSelected = option.code == selectedCode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else Color.Transparent
                            )
                            .clickable { onSelected(option.code) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerLow
                                )
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.shortCode,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = option.nativeName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatusPulseDot(
    color: Color = LiveEmeraldBright,
    isPulsing: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "pulse_dot")
    val pulseAlpha by infinite.animateFloat(
        initialValue = if (isPulsing) 0.45f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = pulseAlpha)),
    )
}

@Composable
fun OverlayPreviewMiniCanvas(
    style: OverlayStyle,
    opacity: Float,
    fontScale: Float,
    showPronunciation: Boolean,
    showHudChip: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFE9EEF5),
                        Color(0xFFD6DFEB),
                        Color(0xFFC6D2E3),
                    )
                )
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp),
            )
            .padding(12.dp),
    ) {
        // Subtle simulated app frame lines representing an underlying screen
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(68.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF94A3B8).copy(alpha = 0.45f)),
                )
                if (showHudChip) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xE00E1218))
                            .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(LiveEmeraldBright),
                        )
                        Text(
                            text = "LIVE · JA → EN",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            color = Color.White,
                        )
                    }
                }
            }

            PreviewOverlayPill(
                text = "Today's Special Menu",
                pron = if (showPronunciation) "Kyo no osusume" else "",
                style = style,
                opacity = opacity,
                fontScale = fontScale,
                modifier = Modifier.fillMaxWidth(0.76f),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PreviewOverlayPill(
                    text = "Order Now",
                    pron = "",
                    style = style,
                    opacity = opacity,
                    fontScale = fontScale,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF94A3B8).copy(alpha = 0.30f)),
                )
            }
        }

        Text(
            text = "PREVIEW",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = Color(0xFF334155).copy(alpha = 0.65f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.72f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun PreviewOverlayPill(
    text: String,
    pron: String,
    style: OverlayStyle,
    opacity: Float,
    fontScale: Float,
    modifier: Modifier = Modifier,
) {
    val bgColor = when (style) {
        OverlayStyle.FROSTED -> Color(0xFF0E1219).copy(alpha = opacity)
        OverlayStyle.SEAMLESS_REPLACE -> Color.White.copy(alpha = maxOf(0.86f, opacity))
        OverlayStyle.MINIMAL_OUTLINE -> Color(0xFF0B0F16).copy(alpha = (opacity * 0.70f).coerceIn(0.4f, 0.85f))
    }
    val borderColor = when (style) {
        OverlayStyle.FROSTED -> HudAccent.copy(alpha = 0.55f)
        OverlayStyle.SEAMLESS_REPLACE -> HudAccent.copy(alpha = 0.25f)
        OverlayStyle.MINIMAL_OUTLINE -> HudAccent.copy(alpha = 0.9f)
    }
    val textColor = when (style) {
        OverlayStyle.SEAMLESS_REPLACE -> Color(0xFF121418)
        else -> Color.White
    }
    val pronColor = when (style) {
        OverlayStyle.FROSTED -> Color(0xFF93C5FD)
        OverlayStyle.SEAMLESS_REPLACE -> Color(0xFF475569)
        OverlayStyle.MINIMAL_OUTLINE -> Color(0xFFFBBF24)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bgColor)
            .border(1.2.dp, borderColor, RoundedCornerShape(9.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = (12.5f * fontScale).sp,
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (pron.isNotBlank()) {
            Text(
                text = pron,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                color = pronColor,
                maxLines = 1,
                modifier = Modifier.alpha(0.95f),
            )
        }
    }
}
