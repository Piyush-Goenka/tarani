package com.cohelper.a11y.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.cohelper.a11y.service.displaySize
import com.cohelper.core.ports.OverlayEvent
import kotlin.math.min

/** Logcat tag for every overlay message. */
internal const val OVERLAY_LOG_TAG = "CoHelperOverlay"
private const val TEXT_SP = 24f
private const val MARGIN_DP = 24
private const val MIC_DP = 96
private const val STACK_GAP_DP = 12
private const val STOP_DP = 72
private const val CHOICE_DP = 72
private const val CHOICE_GAP_DP = 12
private const val HIGHLIGHT_DP = 6
private const val HIGHLIGHT_EDGE_DP = 2
private const val RIPPLE = 0x59FFFFFF

/**
 * The overlay's windows on one connected accessibility service, built from plain Views (no Compose) with the
 * service as their context. It only draws the [OverlayLook] it is given; OverlayLayout does the sums.
 *
 * - Every window is TYPE_ACCESSIBILITY_OVERLAY and FLAG_NOT_FOCUSABLE (which implies FLAG_NOT_TOUCH_MODAL), so
 *   the app underneath keeps its focus and keyboard, and touches outside a window reach the app.
 * - The banner and the highlight are FLAG_NOT_TOUCHABLE too. Only the mic, the stop pill and the choice buttons
 *   take touches.
 * - A window is added on its first show, updated in place, and removed on hide, so showing or hiding twice
 *   changes nothing. A WindowManager failure (the service going away mid-call) is logged and skipped.
 * - The mic's label sits in a pill beside the 96 dp circle: at the 24sp Elder UI minimum the Hindi labels do
 *   not fit inside the circle. Label and circle are one button.
 *
 * Only the main thread calls in: AccessibilityOverlay draws from one collector on the main dispatcher.
 */
internal class OverlayWindows(
    private val service: AccessibilityService,
    private val tap: (OverlayEvent) -> Unit,
) : OverlayHost {

    private val windowManager: WindowManager = service.getSystemService(WindowManager::class.java)
    private val density = service.resources.displayMetrics.density

    private fun dp(value: Int): Int = OverlayLayout.px(value, density)

    private val bannerText = label(bold = false).apply {
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setBackgroundColor(OverlayColors.INK)
        setPadding(dp(20), dp(12), dp(20), dp(12))
    }

    private val highlightView = HighlightView(service)

    private val micLabelShape = GradientDrawable().apply { cornerRadius = dp(28).toFloat() }
    private val micCircleShape = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    private val micLabel = label(bold = true).apply {
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        maxWidth = dp(160)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        background = pressable(micLabelShape)
        setOnClickListener { tap(OverlayEvent.MicPressed) }
    }
    private val micCircle = MicGlyphView(service).apply {
        background = pressable(micCircleShape)
        setOnClickListener { tap(OverlayEvent.MicPressed) }
    }
    private val micDock = LinearLayout(service).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(micLabel, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8) })
        addView(micCircle, LinearLayout.LayoutParams(dp(MIC_DP), dp(MIC_DP)))
        setOnClickListener { tap(OverlayEvent.MicPressed) } // the gap between label and circle counts too
    }

    private val stopPill = label(bold = true).apply {
        gravity = Gravity.CENTER
        minWidth = dp(120)
        setPadding(dp(28), 0, dp(28), 0)
        background = pressable(GradientDrawable().apply {
            cornerRadius = dp(STOP_DP / 2).toFloat()
            setColor(OverlayColors.RED)
        })
        setOnClickListener { tap(OverlayEvent.StopPressed) }
    }

    private val prompt = label(bold = false).apply {
        maxLines = 4
        ellipsize = TextUtils.TruncateAt.END
    }
    private val buttonColumn = LinearLayout(service).apply { orientation = LinearLayout.VERTICAL }
    private val panel = LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(OverlayColors.INK)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        addView(prompt, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(buttonColumn, LinearLayout.LayoutParams(MATCH_PARENT, 0).apply { topMargin = dp(12) })
    }
    private var buttonsShown: List<OverlayLook.Button> = emptyList()

    // Created in this order, so on a first full draw the highlight lies lowest and the mic on top.
    private val highlight = Slot("highlight", highlightView, fullScreenParams())
    private val banner = Slot("banner", bannerText, params(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP, touchable = false))
    private val choices = Slot("choices", panel, params(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM, touchable = true))
    private val stop = Slot("stop", stopPill, params(WRAP_CONTENT, dp(STOP_DP), Gravity.BOTTOM or Gravity.END, touchable = true))
    private val mic = Slot("mic", micDock, params(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.END, touchable = true))

    override fun render(look: OverlayLook) {
        drawHighlight(look.highlight)
        drawBanner(look.banner)
        val stack = OverlayLayout.micStack(density, liftPx = drawPanel(look.panel), marginDp = MARGIN_DP, micDp = MIC_DP, gapDp = STACK_GAP_DP)
        drawMic(look.mic, stack)
        drawStop(look.stopLabel, stack)
    }

    override fun clear() {
        listOf(mic, stop, choices, banner, highlight).forEach { it.hide() }
    }

    private fun drawHighlight(bounds: List<Int>?) {
        val rect = if (bounds == null) {
            emptyList()
        } else {
            val (width, height) = displaySize(service)
            OverlayLayout.highlightRect(bounds, width, height, highlightView.strokePx)
        }
        if (rect.isEmpty()) return highlight.hide()
        highlightView.target = rect
        highlight.show()
    }

    private fun drawBanner(text: String?) {
        if (text == null) return banner.hide()
        bannerText.setTextIfChanged(text)
        banner.show()
    }

    /** Shows or hides the choices; returns the panel's height in px while it shows, so the mic and stop clear it. */
    private fun drawPanel(look: OverlayLook.Panel?): Int {
        if (look == null) {
            choices.hide()
            return 0
        }
        prompt.setTextIfChanged(look.prompt)
        prompt.visibility = if (look.prompt.isEmpty()) View.GONE else View.VISIBLE
        if (look.buttons != buttonsShown) {
            buttonsShown = look.buttons
            buttonColumn.removeAllViews()
            look.buttons.forEachIndexed { index, button ->
                val place = LinearLayout.LayoutParams(MATCH_PARENT, dp(CHOICE_DP)).apply { if (index > 0) topMargin = dp(CHOICE_GAP_DP) }
                buttonColumn.addView(choiceButton(button), place)
            }
            buttonColumn.layoutParams = buttonColumn.layoutParams.apply {
                height = OverlayLayout.choicesHeightPx(look.buttons.size, density, CHOICE_DP, CHOICE_GAP_DP)
            }
        }
        choices.show()
        val (width, height) = displaySize(service)
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST),
        )
        return panel.measuredHeight
    }

    private fun drawMic(look: OverlayLook.Mic?, stack: OverlayLayout.MicStack) {
        if (look == null) return mic.hide()
        micLabel.setTextIfChanged(look.label)
        micCircle.contentDescription = look.label
        micLabelShape.setColor(look.color)
        micCircleShape.setColor(look.color)
        mic.show(x = stack.endPx, y = stack.micBottomPx)
    }

    private fun drawStop(label: String?, stack: OverlayLayout.MicStack) {
        if (label == null) return stop.hide()
        stopPill.setTextIfChanged(label)
        stop.show(x = stack.endPx, y = stack.stopBottomPx)
    }

    private fun choiceButton(button: OverlayLook.Button): TextView = label(bold = true).apply {
        text = button.label
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        background = pressable(GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(button.color)
        })
        setOnClickListener { tap(OverlayEvent.ChoiceTapped(button.choice)) }
    }

    /** White text at the Elder UI minimum of 24sp. */
    private fun label(bold: Boolean): TextView = TextView(service).apply {
        setTextColor(OverlayColors.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    /** [shape] with a ripple, so a press shows. */
    private fun pressable(shape: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(RIPPLE), shape, null)

    private fun TextView.setTextIfChanged(value: String) {
        if (text.toString() != value) text = value
    }

    private fun params(width: Int, height: Int, gravity: Int, touchable: Boolean) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply { this.gravity = gravity }

    /** The highlight's window covers the whole screen, status bar and cutout included, and never takes a touch. */
    private fun fullScreenParams() = params(MATCH_PARENT, MATCH_PARENT, Gravity.TOP or Gravity.START, touchable = false).apply {
        flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
    }

    /** One window: added on its first show, moved only when its place changes, removed on hide. */
    private inner class Slot(private val name: String, private val view: View, private val params: WindowManager.LayoutParams) {
        private var added = false

        init {
            params.title = "Co-helper $name"
        }

        fun show(x: Int = params.x, y: Int = params.y) {
            val moved = x != params.x || y != params.y
            params.x = x
            params.y = y
            try {
                if (!added) {
                    windowManager.addView(view, params)
                    added = true
                } else if (moved) {
                    windowManager.updateViewLayout(view, params)
                }
            } catch (e: RuntimeException) {
                Log.w(OVERLAY_LOG_TAG, "Could not show the $name window", e)
            }
        }

        fun hide() {
            if (!added) return
            added = false
            try {
                windowManager.removeViewImmediate(view)
            } catch (e: RuntimeException) {
                Log.w(OVERLAY_LOG_TAG, "Could not remove the $name window", e)
            }
        }
    }
}

/**
 * A see-through view over the whole screen that frames [target], a rectangle in screen pixels: a 6 dp yellow
 * band with a 2 dp dark edge each side, so it stands out on light and dark apps alike.
 */
private class HighlightView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val bandPx = OverlayLayout.px(HIGHLIGHT_DP, density)
    private val cornerPx = OverlayLayout.px(8, density).toFloat()

    /** The frame's full width, band and both edges. */
    val strokePx = bandPx + 2 * OverlayLayout.px(HIGHLIGHT_EDGE_DP, density)

    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = OverlayColors.INK
        strokeWidth = strokePx.toFloat()
    }
    private val band = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = OverlayColors.YELLOW
        strokeWidth = bandPx.toFloat()
    }
    private val origin = IntArray(2)
    private val box = RectF()

    var target: List<Int> = emptyList()
        set(value) {
            if (value == field) return
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val rect = target
        if (rect.size != 4) return
        getLocationOnScreen(origin) // the window may not start at the screen's corner; the rectangle does
        box.set(
            (rect[0] - origin[0]).toFloat(),
            (rect[1] - origin[1]).toFloat(),
            (rect[2] - origin[0]).toFloat(),
            (rect[3] - origin[1]).toFloat(),
        )
        canvas.drawRoundRect(box, cornerPx, cornerPx, edge)
        canvas.drawRoundRect(box, cornerPx, cornerPx, band)
    }
}

/** The face of the round mic button: a white microphone drawn to the view's size. The circle is its background. */
private class MicGlyphView(context: Context) : View(context) {

    private val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = OverlayColors.WHITE
        style = Paint.Style.FILL
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = OverlayColors.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val box = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val unit = min(width, height) / 96f // drawn on a 96-unit grid, the size of the circle in dp
        val cx = width / 2f
        val cy = height / 2f
        line.strokeWidth = 4 * unit
        box.set(cx - 11 * unit, cy - 28 * unit, cx + 11 * unit, cy + 6 * unit)
        canvas.drawRoundRect(box, 11 * unit, 11 * unit, solid) // the head
        box.set(cx - 19 * unit, cy - 14 * unit, cx + 19 * unit, cy + 16 * unit)
        canvas.drawArc(box, 0f, 180f, false, line) // the cradle under it
        canvas.drawLine(cx, cy + 16 * unit, cx, cy + 26 * unit, line) // the stand
        canvas.drawLine(cx - 10 * unit, cy + 26 * unit, cx + 10 * unit, cy + 26 * unit, line)
    }
}
