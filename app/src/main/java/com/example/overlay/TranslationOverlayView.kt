package com.example.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.example.R
import com.example.data.OverlayStyle
import com.example.data.TranslationBlock
import kotlin.math.max
import kotlin.math.min

class TranslationOverlayView(context: Context) : View(context) {

    private var blocks: List<TranslationBlock> = emptyList()
    private var overlayStyle: OverlayStyle = OverlayStyle.FROSTED
    private var overlayOpacity: Float = 0.90f
    private var fontScale: Float = 1.0f
    private var showPronunciation: Boolean = true
    private var showHudChip: Boolean = true
    private var isScanning: Boolean = false
    private var hudLabel: String = ""
    private var scanProgress: Float = 0f

    private val bodyTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT
    private val monoTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }
    private val cornerTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#6096FF")
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(60, 0, 0, 0)
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(bodyTypeface, Typeface.BOLD)
    }
    private val pronPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = monoTypeface
        textSize = sp(9.5f)
    }
    private val hudBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(226, 14, 18, 24)
    }
    private val hudStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = Color.argb(72, 255, 255, 255)
    }
    private val hudDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#10B981")
    }
    private val hudTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = monoTypeface
        color = Color.WHITE
        textSize = sp(11f)
    }
    private val scanLinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val shadowRect = RectF()

    private var lastScanFrameTime = 0L

    fun updateData(
        newBlocks: List<TranslationBlock>,
        style: OverlayStyle,
        opacity: Float,
        scale: Float,
        showPron: Boolean,
        showChip: Boolean,
        label: String,
    ) {
        blocks = newBlocks
        overlayStyle = style
        overlayOpacity = opacity.coerceIn(0.45f, 1.0f)
        fontScale = scale.coerceIn(0.75f, 1.4f)
        showPronunciation = showPron
        showHudChip = showChip
        hudLabel = label
        invalidate()
    }

    fun setScanning(scanning: Boolean, label: String = hudLabel) {
        isScanning = scanning
        hudLabel = label
        lastScanFrameTime = System.currentTimeMillis()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Draw subtle optical scan pulse along top when translating
        if (isScanning) {
            drawScanningPulse(canvas, w)
        }

        val padH = dp(6f)
        val padV = dp(4f)
        val cornerRadius = dp(9f)
        val alphaInt = (overlayOpacity * 255f).toInt().coerceIn(100, 255)

        for (block in blocks) {
            val rawLeft = (block.xmin / 1000f) * w
            val rawTop = (block.ymin / 1000f) * h
            val rawRight = (block.xmax / 1000f) * w
            val rawBottom = (block.ymax / 1000f) * h

            val boxWidth = max(dp(44f), rawRight - rawLeft)
            val boxHeight = max(dp(24f), rawBottom - rawTop)

            val left = (rawLeft - dp(2f)).coerceIn(dp(4f), max(dp(4f), w - boxWidth - dp(4f)))
            val top = (rawTop - dp(1f)).coerceIn(dp(8f), max(dp(8f), h - boxHeight - dp(8f)))
            val right = (left + boxWidth + dp(4f)).coerceAtMost(w - dp(4f))
            var bottom = (top + boxHeight + dp(2f)).coerceAtMost(h - dp(8f))

            val innerWidth = max(dp(24f), (right - left) - padH * 2f).toInt()
            val displayText = block.translatedText.trim()
            if (displayText.isEmpty()) continue

            val includePron = showPronunciation &&
                block.pronunciation.isNotBlank() &&
                boxHeight >= dp(36f) &&
                block.pronunciation.length <= 42

            // Pick colors according to selected overlay style
            when (overlayStyle) {
                OverlayStyle.FROSTED -> {
                    bgPaint.color = Color.argb(alphaInt, 14, 18, 25)
                    strokePaint.color = Color.argb((alphaInt * 0.48f).toInt(), 96, 150, 255)
                    textPaint.color = Color.WHITE
                    pronPaint.color = Color.parseColor("#93C5FD")
                    // Subtle drop shadow for crisp lift
                    shadowRect.set(left, top + dp(2f), right, bottom + dp(2f))
                    canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, shadowPaint)
                }

                OverlayStyle.SEAMLESS_REPLACE -> {
                    val baseBg = block.bgColorInt(Color.parseColor("#FFFFFF"))
                    val baseText = block.textColorInt(
                        if (ColorUtils.calculateLuminance(baseBg) > 0.55) {
                            Color.parseColor("#121418")
                        } else {
                            Color.WHITE
                        }
                    )
                    bgPaint.color = ColorUtils.setAlphaComponent(baseBg, max(215, alphaInt))
                    strokePaint.color = ColorUtils.setAlphaComponent(
                        Color.parseColor("#3B82F6"),
                        (alphaInt * 0.25f).toInt()
                    )
                    textPaint.color = baseText
                    pronPaint.color = ColorUtils.setAlphaComponent(baseText, 185)
                }

                OverlayStyle.MINIMAL_OUTLINE -> {
                    bgPaint.color = Color.argb((alphaInt * 0.72f).toInt(), 11, 15, 22)
                    strokePaint.color = Color.argb(210, 59, 130, 246)
                    textPaint.color = Color.parseColor("#F8FAFC")
                    pronPaint.color = Color.parseColor("#FBBF24")
                }
            }

            // Fit text size smartly inside box
            val maxAvailH = max(dp(16f), (bottom - top) - padV * 2f)
            val targetH = if (includePron) maxAvailH * 0.74f else maxAvailH
            val layout = buildFittedLayout(displayText, innerWidth, targetH, boxHeight)
            val requiredHeight = layout.height + padV * 2f + if (includePron) dp(13f) else 0f

            // Expand bottom gently if translation wraps slightly taller than source text
            if (top + requiredHeight > bottom) {
                bottom = min(h - dp(8f), top + requiredHeight)
            }

            rect.set(left, top, right, bottom)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)

            if (overlayStyle == OverlayStyle.MINIMAL_OUTLINE) {
                drawCornerTicks(canvas, rect, dp(6f))
            }

            canvas.save()
            val textTop = top + max(padV, ((bottom - top) - (layout.height + if (includePron) dp(12f) else 0f)) / 2f)
            canvas.translate(left + padH, textTop)
            layout.draw(canvas)
            if (includePron) {
                canvas.translate(0f, layout.height + dp(2f))
                val ellipsized = truncateText(block.pronunciation, pronPaint, innerWidth.toFloat())
                canvas.drawText(ellipsized, 0f, dp(9f), pronPaint)
            }
            canvas.restore()
        }

        // Draw compact floating HUD chip near top center
        if (showHudChip && hudLabel.isNotBlank()) {
            drawHudChip(canvas, w)
        }

        if (isScanning) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawScanningPulse(canvas: Canvas, width: Float) {
        val now = System.currentTimeMillis()
        val elapsed = (now - lastScanFrameTime) / 1000f
        scanProgress = (elapsed % 1.4f) / 1.4f
        val barWidth = width * 0.42f
        val startX = -barWidth + (width + barWidth) * scanProgress
        val shader = LinearGradient(
            startX, 0f, startX + barWidth, 0f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.parseColor("#3B82F6"),
                Color.parseColor("#38BDF8"),
                Color.TRANSPARENT,
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        scanLinePaint.shader = shader
        val topY = dp(2f)
        canvas.drawRoundRect(
            startX,
            topY,
            startX + barWidth,
            topY + dp(4f),
            dp(2f),
            dp(2f),
            scanLinePaint,
        )
    }

    private fun drawCornerTicks(canvas: Canvas, r: RectF, len: Float) {
        canvas.drawLine(r.left, r.top + len, r.left, r.top, cornerTickPaint)
        canvas.drawLine(r.left, r.top, r.left + len, r.top, cornerTickPaint)
        canvas.drawLine(r.right - len, r.bottom, r.right, r.bottom, cornerTickPaint)
        canvas.drawLine(r.right, r.bottom, r.right, r.bottom - len, cornerTickPaint)
    }

    private fun drawHudChip(canvas: Canvas, viewWidth: Float) {
        val textW = hudTextPaint.measureText(hudLabel)
        val dotSpace = dp(14f)
        val chipPadH = dp(12f)
        val chipW = textW + dotSpace + chipPadH * 2f
        val chipH = dp(28f)
        val left = (viewWidth - chipW) / 2f
        val top = dp(42f)

        hudDotPaint.color = if (isScanning) {
            Color.parseColor("#F59E0B")
        } else {
            Color.parseColor("#10B981")
        }

        rect.set(left, top, left + chipW, top + chipH)
        canvas.drawRoundRect(rect, chipH / 2f, chipH / 2f, hudBgPaint)
        canvas.drawRoundRect(rect, chipH / 2f, chipH / 2f, hudStrokePaint)
        canvas.drawCircle(left + chipPadH + dp(3f), top + chipH / 2f, dp(3.5f), hudDotPaint)
        val baseline = top + chipH / 2f - (hudTextPaint.descent() + hudTextPaint.ascent()) / 2f
        canvas.drawText(hudLabel, left + chipPadH + dotSpace, baseline, hudTextPaint)
    }

    private fun buildFittedLayout(
        text: String,
        widthPx: Int,
        maxHeightPx: Float,
        boxHeightPx: Float,
    ): StaticLayout {
        val maxSp = (if (boxHeightPx > dp(52f)) 16f else 13.5f) * fontScale
        val minSp = 8.5f * fontScale
        var currentSp = maxSp

        while (currentSp >= minSp) {
            textPaint.textSize = sp(currentSp)
            val layout = createStaticLayout(text, widthPx)
            if (layout.height <= maxHeightPx * 1.18f || currentSp <= minSp + 0.5f) {
                return layout
            }
            currentSp -= 1.0f
        }
        textPaint.textSize = sp(minSp)
        return createStaticLayout(text, widthPx)
    }

    private fun createStaticLayout(text: String, widthPx: Int): StaticLayout {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            StaticLayout.Builder.obtain(text, 0, text.length, textPaint, widthPx.coerceAtLeast(1))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.08f)
                .setIncludePad(false)
                .build()
        } else {
            @Suppress("DEPRECATION")
            StaticLayout(
                text,
                textPaint,
                widthPx.coerceAtLeast(1),
                Layout.Alignment.ALIGN_NORMAL,
                1.08f,
                0f,
                false,
            )
        }
    }

    private fun truncateText(text: String, paint: TextPaint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)
}
