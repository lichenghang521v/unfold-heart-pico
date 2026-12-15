package com.unfold.heart.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningFrameTest {
    @Test fun wholeHeartIsLargerAndCentredButRealSizeIsUnchanged() {
        val frame = OpeningFrame()
        frame.advance(0.35f, true, 0, false, false)
        assertFalse(frame.neutral)
        // 全部 24 块模型在 parts.json 中相对原点的纵向、纵深最大半径。
        assertEquals(4.45f, frame.scale(3f, 0.07544f, 0.06049f), 0.0001f)
        assertEquals(0.045f, frame.lift, 0.0001f)
        assertEquals(0.09f, frame.forward, 0.0001f)
        frame.advance(0.35f, false, 0, false, false)
        assertTrue(frame.neutral)
        assertEquals(1f, frame.scale(1f, 0.07544f, 0.06049f), 0f)
        assertEquals(0f, frame.lift, 0f)
        assertEquals(0f, frame.forward, 0f)
    }

    @Test fun coursesAndRecallKeepTheirOwnTransformsEvenDuringQuickReentry() {
        val frame = OpeningFrame()
        repeat(3) {
            frame.advance(0.5f, true, 0, false, false)
            frame.advance(0.12f, true, 1, true, false)
            frame.advance(0.04f, true, 0, false, false)
            frame.advance(0.35f, true, 1, true, false)
            assertTrue(frame.neutral)
            assertEquals(3f, frame.scale(3f, 0.115f, 0.08f), 0f)
            frame.advance(0.35f, true, 2, true, true)
            assertTrue(frame.neutral)
            assertEquals(2.59f, frame.scale(2.59f, 0.139f, 0.10f), 0f)
            frame.advance(0.5f, true, 2, false, false)
            assertTrue(frame.neutral)
        }
    }

    @Test fun overshootAndMovingBoundsStayInsideVolumeWithRoomForBeat() {
        val frame = OpeningFrame()
        repeat(36) { i ->
            frame.advance(1f / 60, true, if (i < 18) 0 else 2, false, false)
            for ((extent, depth) in listOf(0.07544f to 0.06049f, 0.112f to 0.098f, 0.127f to 0.126f)) {
                if (frame.neutral) continue
                val scale = frame.scale(3.25f, extent, depth)
                assertTrue(scale * extent + frame.lift <= 0.38401f)
                assertTrue(scale * depth + frame.forward <= 0.38401f)
            }
        }
    }
}
