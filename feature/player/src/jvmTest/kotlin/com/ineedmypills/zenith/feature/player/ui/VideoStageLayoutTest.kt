package com.ineedmypills.zenith.feature.player.ui

import com.ineedmypills.zenith.domain.model.BoundlessProjectionMode
import com.ineedmypills.zenith.feature.player.model.AspectRatioMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoStageLayoutTest {
    @Test
    fun testDesktopPillarbox4x3ExactIntegerBounds() {
        val rect = computeFittedVideoIntRect(
            containerWidth = 1271,
            containerHeight = 794,
            videoSize = 960 to 720,
            aspectRatioMode = AspectRatioMode.FIT,
        )
        assertEquals(106, rect.x)
        assertEquals(0, rect.y)
        assertEquals(1059, rect.width)
        assertEquals(794, rect.height)
        assertEquals(1165, rect.right)
        assertEquals(106, rect.rightBarWidth)
        assertEquals(1271, rect.x + rect.width + rect.rightBarWidth)
        assertTrue(rect.hasPillarboxBars)
        assertFalse(rect.hasLetterboxBars)
        assertTrue(rect.hasBars)
    }

    @Test
    fun testOddRemainderPillarboxAndBoundlessStripsMeetVideoEdges() {
        val rect = computeFittedVideoIntRect(
            containerWidth = 1271,
            containerHeight = 795,
            videoSize = 960 to 720,
            aspectRatioMode = AspectRatioMode.FIT,
        )
        assertEquals(105, rect.x)
        assertEquals(1060, rect.width)
        assertEquals(1165, rect.right)
        assertEquals(106, rect.rightBarWidth)
        assertEquals(1271, rect.x + rect.width + rect.rightBarWidth)

        val leftStrips = computeBoundlessProjectionStrips(
            bufSpan = 320,
            dstMainOrigin = 0,
            dstMainSpan = rect.x,
            perpSpan = rect.containerHeight,
            outerToInner = true,
            mode = BoundlessProjectionMode.PERSPECTIVE_3D,
            videoMainSpan = rect.width,
        )
        val rightStrips = computeBoundlessProjectionStrips(
            bufSpan = 320,
            dstMainOrigin = rect.right,
            dstMainSpan = rect.rightBarWidth,
            perpSpan = rect.containerHeight,
            outerToInner = false,
            mode = BoundlessProjectionMode.PERSPECTIVE_3D,
            videoMainSpan = rect.width,
        )

        assertEquals(0, leftStrips.first().dstMainStart)
        assertEquals(rect.x, leftStrips.last().let { it.dstMainStart + it.dstMainSize })
        assertEquals(rect.right, rightStrips.first().dstMainStart)
        assertEquals(rect.containerWidth, rightStrips.last().let { it.dstMainStart + it.dstMainSize })
    }

    @Test
    fun testLetterbox21x9ExactIntegerBounds() {
        val rect = computeFittedVideoIntRect(
            containerWidth = 1920,
            containerHeight = 1080,
            videoSize = 2520 to 1080,
            aspectRatioMode = AspectRatioMode.FIT,
        )
        assertEquals(0, rect.x)
        assertEquals(1920, rect.width)
        assertEquals(1080, rect.y + rect.height + rect.bottomBarHeight)
        assertTrue(rect.hasLetterboxBars)
        assertFalse(rect.hasPillarboxBars)
        assertTrue(rect.hasBars)
    }

    @Test
    fun testExactMatchUnknownAndZoomReturnFullContainerWithoutBars() {
        val exact = computeFittedVideoIntRect(1920, 1080, 1920 to 1080, AspectRatioMode.FIT)
        assertFalse(exact.hasBars)
        assertEquals(0, exact.x)
        assertEquals(0, exact.y)
        assertEquals(1920, exact.width)
        assertEquals(1080, exact.height)

        val unknown = computeFittedVideoIntRect(1271, 794, 0 to 0, AspectRatioMode.FIT)
        assertFalse(unknown.hasBars)
        assertEquals(1271, unknown.width)
        assertEquals(794, unknown.height)

        val zoom = computeFittedVideoIntRect(1271, 794, 960 to 720, AspectRatioMode.ZOOM)
        assertFalse(zoom.hasBars)
        assertEquals(1271, zoom.width)
        assertEquals(794, zoom.height)
    }
}
