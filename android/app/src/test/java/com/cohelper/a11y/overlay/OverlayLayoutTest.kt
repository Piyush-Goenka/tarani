package com.cohelper.a11y.overlay

import kotlin.test.Test
import kotlin.test.assertEquals

class OverlayLayoutTest {

    @Test fun clampKeepsRectOnScreen() = assertEquals(listOf(6, 50, 1074, 300), OverlayLayout.clampRect(listOf(-10, 50, 1200, 300), 1080, 2400))

    @Test fun degenerateRectIsEmpty() = assertEquals(emptyList<Int>(), OverlayLayout.clampRect(listOf(1200, 50, 1300, 300), 1080, 2400))

    @Test fun choicesHeightForThreeButtons() = assertEquals(480, OverlayLayout.choicesHeightPx(3, density = 2f))

    @Test
    fun clampLeavesAnOnScreenRectAlone() {
        assertEquals(listOf(100, 800, 980, 1000), OverlayLayout.clampRect(listOf(100, 800, 980, 1000), 1080, 2400))
    }

    @Test
    fun malformedOrInvertedBoundsAreEmpty() {
        assertEquals(emptyList(), OverlayLayout.clampRect(listOf(10, 20, 30), 1080, 2400))
        assertEquals(emptyList(), OverlayLayout.clampRect(listOf(500, 300, 400, 200), 1080, 2400))
    }

    @Test
    fun choicesHeightCountsGapsOnlyBetweenButtons() {
        assertEquals(0, OverlayLayout.choicesHeightPx(0, density = 2f))
        assertEquals(144, OverlayLayout.choicesHeightPx(1, density = 2f))
    }

    @Test
    fun choicesHeightRoundsEachButtonAndGapLikeTheViews() {
        // At 2.625 a button is 189 px and a gap 31.5 -> 32 px, so three buttons take 3 * 189 + 2 * 32 px.
        assertEquals(631, OverlayLayout.choicesHeightPx(3, density = 2.625f))
    }

    @Test
    fun highlightFramesTheTargetFromOutside() {
        // A 16 px frame is drawn on a rectangle 8 px outside the node, so its inner edge touches the node.
        assertEquals(listOf(92, 792, 988, 1008), OverlayLayout.highlightRect(listOf(100, 800, 980, 1000), 1080, 2400, strokePx = 16))
    }

    @Test
    fun highlightOfANodeAtTheScreenEdgeStaysFullyOnScreen() {
        assertEquals(listOf(8, 8, 1072, 208), OverlayLayout.highlightRect(listOf(0, 0, 1080, 200), 1080, 2400, strokePx = 16))
    }

    @Test
    fun noHighlightForAnOffScreenEmptyOrMalformedNode() {
        assertEquals(emptyList(), OverlayLayout.highlightRect(listOf(1200, 50, 1300, 300), 1080, 2400, strokePx = 16))
        assertEquals(emptyList(), OverlayLayout.highlightRect(listOf(500, 500, 500, 600), 1080, 2400, strokePx = 16))
        assertEquals(emptyList(), OverlayLayout.highlightRect(listOf(100, 800, 980), 1080, 2400, strokePx = 16))
    }

    @Test
    fun micSitsInTheCornerWithTheStopPillAboveIt() {
        // 24 dp margin, a 96 dp mic, then a 12 dp gap before the stop pill, at density 2.
        assertEquals(OverlayLayout.MicStack(endPx = 48, micBottomPx = 48, stopBottomPx = 264), OverlayLayout.micStack(density = 2f))
    }

    @Test
    fun micAndStopMoveUpAboveTheChoicesPanel() {
        assertEquals(OverlayLayout.MicStack(endPx = 48, micBottomPx = 528, stopBottomPx = 744), OverlayLayout.micStack(density = 2f, liftPx = 480))
    }
}
