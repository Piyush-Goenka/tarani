package com.cohelper.a11y.overlay

import kotlin.math.roundToInt

/**
 * The overlay's layout math, kept free of Android so it is unit-tested. Rectangles are
 * [left, top, right, bottom] in screen pixels, the space accessibility node bounds use.
 */
object OverlayLayout {

    /** dp to px, rounded the same way for every view, so sizes computed here match the views exactly. */
    fun px(dp: Int, density: Float): Int = (dp * density).roundToInt()

    /** [bounds] pulled at least [inset] px inside a [width] x [height] screen; [] when nothing is left of it. */
    fun clampRect(bounds: List<Int>, width: Int, height: Int, inset: Int = 6): List<Int> {
        if (bounds.size != 4) return emptyList()
        val left = bounds[0].coerceAtLeast(inset)
        val top = bounds[1].coerceAtLeast(inset)
        val right = bounds[2].coerceAtMost(width - inset)
        val bottom = bounds[3].coerceAtMost(height - inset)
        return if (right > left && bottom > top) listOf(left, top, right, bottom) else emptyList()
    }

    /** The height of [count] buttons of [buttonDp] stacked with [gapDp] between them, in px. */
    fun choicesHeightPx(count: Int, density: Float, buttonDp: Int = 72, gapDp: Int = 12): Int {
        if (count <= 0) return 0
        return count * px(buttonDp, density) + (count - 1) * px(gapDp, density)
    }

    /**
     * The rectangle to stroke so that a frame [strokePx] wide sits just outside [bounds] (its inner edge on
     * the node's edge) and stays wholly on screen. [] for a malformed, empty or fully off-screen node.
     */
    fun highlightRect(bounds: List<Int>, width: Int, height: Int, strokePx: Int): List<Int> {
        if (bounds.size != 4) return emptyList()
        val (left, top, right, bottom) = bounds
        if (right <= left || bottom <= top) return emptyList()
        if (right <= 0 || bottom <= 0 || left >= width || top >= height) return emptyList()
        val half = (strokePx + 1) / 2
        return clampRect(listOf(left - half, top - half, right + half, bottom + half), width, height, inset = half)
    }

    /**
     * Where the mic and the stop pill above it sit, as WindowManager offsets with BOTTOM|END gravity:
     * [endPx] from the end edge, and [micBottomPx] / [stopBottomPx] from the bottom edge.
     */
    data class MicStack(val endPx: Int, val micBottomPx: Int, val stopBottomPx: Int)

    /**
     * The mic [marginDp] from the corner, and the stop pill [gapDp] above the mic. [liftPx] moves both up,
     * so they clear the choices panel while it is shown.
     */
    fun micStack(density: Float, liftPx: Int = 0, marginDp: Int = 24, micDp: Int = 96, gapDp: Int = 12): MicStack {
        val margin = px(marginDp, density)
        val micBottom = margin + liftPx.coerceAtLeast(0)
        return MicStack(endPx = margin, micBottomPx = micBottom, stopBottomPx = micBottom + px(micDp, density) + px(gapDp, density))
    }
}
