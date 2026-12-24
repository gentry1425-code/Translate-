package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.OverlayStatus
import kotlin.math.abs

@SuppressLint("ViewConstructor")
class FloatingControlBubbleView(
    context: Context,
    private val onTranslateClick: () -> Unit,
    private val onToggleAutoClick: () -> Unit,
    private val onToggleVisibilityClick: () -> Unit,
    private val onOpenAppClick: () -> Unit,
    private val onStopClick: () -> Unit,
    private val onDragBy: (dx: Int, dy: Int) -> Unit,
    private val onDragEnd: () -> Unit,
) : FrameLayout(context) {

    private var isExpanded = false
    private val collapsedOrb: FrameLayout
    private val orbRing: GradientDrawable
    private val statusDot: View
    private val expandedBar: LinearLayout
    private val autoButton: ImageButton
    private val visibilityButton: ImageButton
    private val statusLabel: TextView
    private val translateButton: ImageButton

    private val monoTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE

    init {
        val outerGap = dp(4)
        setPadding(outerGap, outerGap, outerGap, outerGap)

        // Collapsed tactile lens orb (52dp x 52dp touch target)
        collapsedOrb = FrameLayout(context).apply {
            contentDescription = context.getString(R.string.cd_floating_bubble)
            layoutParams = LayoutParams(dp(52), dp(52))
            elevation = dp(10).toFloat()
        }
        orbRing = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#E610151D"))
            setStroke(dp(2), Color.parseColor("#3B82F6"))
        }
        collapsedOrb.background = orbRing

        val lensIcon = ImageView(context).apply {
            setImageResource(android.R.drawable.ic_menu_compass)
            setColorFilter(Color.WHITE)
            val iconSize = dp(24)
            layoutParams = LayoutParams(iconSize, iconSize, Gravity.CENTER)
        }
        collapsedOrb.addView(lensIcon)

        statusDot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#10B981"))
                setStroke(dp(1), Color.parseColor("#10151D"))
            }
            layoutParams = LayoutParams(dp(11), dp(11), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(6)
                marginEnd = dp(6)
            }
        }
        collapsedOrb.addView(statusDot)

        // Expanded frosted HUD control bar
        expandedBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            elevation = dp(12).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.parseColor("#EC10151D"))
                setStroke(dp(1), Color.parseColor("#4DFFFFFF"))
            }
            setPadding(dp(8), dp(2), dp(6), dp(2))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, dp(52))
        }

        statusLabel = TextView(context).apply {
            text = "LIVE"
            typeface = monoTypeface
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(dp(8), 0, dp(6), 0)
            maxLines = 1
        }
        expandedBar.addView(statusLabel)

        translateButton = makeHudIconButton(
            resId = android.R.drawable.ic_menu_search,
            contentDesc = "Translate screen now",
            tintColor = Color.parseColor("#6096FF"),
            onClick = { onTranslateClick() },
        )
        expandedBar.addView(translateButton)

        autoButton = makeHudIconButton(
            resId = android.R.drawable.ic_menu_rotate,
            contentDesc = "Toggle auto real-time mode",
            tintColor = Color.parseColor("#10B981"),
            onClick = { onToggleAutoClick() },
        )
        expandedBar.addView(autoButton)

        visibilityButton = makeHudIconButton(
            resId = android.R.drawable.ic_menu_view,
            contentDesc = "Show or hide translated boxes",
            tintColor = Color.WHITE,
            onClick = { onToggleVisibilityClick() },
        )
        expandedBar.addView(visibilityButton)

        val openAppBtn = makeHudIconButton(
            resId = android.R.drawable.ic_menu_manage,
            contentDesc = "Open LensLingo app",
            tintColor = Color.parseColor("#CBD5E1"),
            onClick = { onOpenAppClick() },
        )
        expandedBar.addView(openAppBtn)

        val collapseBtn = makeHudIconButton(
            resId = android.R.drawable.ic_menu_revert,
            contentDesc = "Collapse floating controls",
            tintColor = Color.parseColor("#94A3B8"),
            onClick = { setExpanded(false) },
        )
        expandedBar.addView(collapseBtn)

        val stopBtn = makeHudIconButton(
            resId = android.R.drawable.ic_menu_close_clear_cancel,
            contentDesc = "Stop floating overlay",
            tintColor = Color.parseColor("#F87171"),
            onClick = { onStopClick() },
        )
        expandedBar.addView(stopBtn)

        addView(collapsedOrb)
        addView(expandedBar)

        attachDragAndTapHandler(collapsedOrb) {
            setExpanded(true)
        }
        attachDragAndTapHandler(statusLabel) {
            setExpanded(false)
        }
    }

    private fun makeHudIconButton(
        resId: Int,
        contentDesc: String,
        tintColor: Int,
        onClick: () -> Unit,
    ): ImageButton {
        return ImageButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(48))
            setImageResource(resId)
            setColorFilter(tintColor)
            background = null
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            contentDescription = contentDesc
            setOnClickListener { onClick() }
        }
    }

    private fun setExpanded(expand: Boolean) {
        isExpanded = expand
        collapsedOrb.visibility = if (expand) View.GONE else View.VISIBLE
        expandedBar.visibility = if (expand) View.VISIBLE else View.GONE
    }

    fun updateStatus(
        status: OverlayStatus,
        isAutoRealtime: Boolean,
        isOverlayVisible: Boolean,
        shortLabel: String,
    ) {
        val ringColor = when (status) {
            OverlayStatus.CAPTURING, OverlayStatus.TRANSLATING -> Color.parseColor("#F59E0B")
            OverlayStatus.ERROR -> Color.parseColor("#EF4444")
            OverlayStatus.ACTIVE -> if (isAutoRealtime) Color.parseColor("#10B981") else Color.parseColor("#3B82F6")
            OverlayStatus.PAUSED -> Color.parseColor("#94A3B8")
            else -> Color.parseColor("#3B82F6")
        }
        orbRing.setStroke(dp(2), ringColor)
        (statusDot.background as? GradientDrawable)?.setColor(ringColor)

        autoButton.setColorFilter(
            if (isAutoRealtime) Color.parseColor("#34D399") else Color.parseColor("#64748B")
        )
        visibilityButton.setColorFilter(
            if (isOverlayVisible) Color.WHITE else Color.parseColor("#64748B")
        )
        statusLabel.text = shortLabel
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTapHandler(target: View, onTap: () -> Unit) {
        var initialRawX = 0f
        var initialRawY = 0f
        var lastRawX = 0f
        var lastRawY = 0f
        var isDragging = false
        val slop = dp(6)

        target.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialRawX = event.rawX
                    initialRawY = event.rawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val totalDx = event.rawX - initialRawX
                    val totalDy = event.rawY - initialRawY
                    if (!isDragging && (abs(totalDx) > slop || abs(totalDy) > slop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val dx = (event.rawX - lastRawX).toInt()
                        val dy = (event.rawY - lastRawY).toInt()
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        onDragBy(dx, dy)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        onDragEnd()
                    } else {
                        onTap()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    if (isDragging) onDragEnd()
                    true
                }

                else -> false
            }
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
