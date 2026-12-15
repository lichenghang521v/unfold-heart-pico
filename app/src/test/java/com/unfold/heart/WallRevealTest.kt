package com.unfold.heart.stage

import com.unfold.heart.data.HeartSession as session
import com.unfold.heart.data.ValveCue
import com.unfold.heart.data.WallPull
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class WallRevealTest {
    @After fun restore() {
        session.exitJourney()
        session.controlsExpanded = false
        session.explodeLevel = 0
        session.selectedPartId = null
        session.magnified = true
    }

    private fun WallPull.slide(ratio: Float, scale: Float = 4.45f) =
        move(WallPull.X * ratio * scale, WallPull.Y * ratio * scale, scale)

    @Test fun followsFractionReversesAndIgnoresOrthogonalMotionAndInvalidDeltas() {
        val pull = session.beginPull()!!
        val wall = WallReveal()
        pull.slide(0.4f)
        wall.advance(0.01f, false, pull)
        assertEquals(0.4f, wall.amount, 1e-5f)
        wall.advance(1f, false, pull)
        assertEquals(0.4f, wall.amount, 1e-5f)
        pull.move(-WallPull.Y, WallPull.X, 3.9f)
        pull.move(Float.NaN, 0f, 4f)
        pull.move(1f, 1f, 0f)
        assertEquals(0.4f, pull.amount, 1e-5f)
        pull.slide(2f)
        assertEquals(1f, pull.amount, 0f)
        pull.slide(-0.65f, 3.9f)
        session.endPull(pull)
        assertFalse(session.journeyActive)
        wall.advance(0.4f, false, null)
        assertEquals(0f, wall.amount, 0f)
    }

    @Test fun onlyWallAndVesselsMoveAndTheValveStaysAnchored() {
        val moved = listOf("right_ventricle", "right_coronary_artery",
            "pulmonary_trunk", "left_pulmonary_artery", "right_pulmonary_artery")
        assertTrue(moved.all { WallReveal.shift(it) != null })
        val inlet = WallReveal.shift("right_ventricle")!!
        assertEquals(WallPull.X, inlet[0], 0f)
        assertEquals(WallPull.Y, inlet[1], 0f)
        val outlet = WallReveal.shift("pulmonary_trunk")!!
        assertTrue(inlet[1] < 0f && outlet[1] > 0f)
        for (id in listOf("left_ventricle", "left_atrium", "right_atrium", "aorta",
                "aortic_valve", "tricuspid_valve", "pulmonary_valve", "mitral_valve")) {
            assertNull(WallReveal.shift(id))
        }
        session.tapHandle()
        session.tapPart("pulmonary_valve", fromModel = true)
        val cue = session.journeyCue as ValveCue.Travel
        val frame = FlowFrame(cue, cue.started + 1_748_000_000L, throughWall = true)
        assertEquals(1f, frame.clearance, 0f)
        assertNull(frame.offset(cue.step.partId))
        assertTrue(frame.offset(cue.step.fromPartId)!![1] + inlet[1] < -0.02f)
        val top = 0.06171f + outlet[1] + frame.offset(cue.step.toPartId)!![1]
        val opened = WallReveal().apply { advance(1f, true, null) }
        assertTrue(top <= opened.fitExtent(0f))
    }

    @Test fun opensWithDragClosesWithReverseAndDoesNotScoreWhileMoving() {
        val open = session.beginPull()!!
        open.slide(0.65f)
        session.tapHandle()
        session.tapPart("right_ventricle", fromModel = true)
        assertNull(session.selectedPartId)
        assertFalse(session.journeyActive)
        session.endPull(open)
        assertTrue(session.wallLesson)
        assertEquals(0, session.explodeLevel)
        val close = session.beginPull()!!
        close.slide(-0.58f)
        session.tapPart("pulmonary_valve", fromModel = true)
        assertFalse(session.journeyPlaying)
        session.endPull(close)
        assertFalse(session.journeyActive)
        assertNull(session.selectedPartId)
        assertEquals(0, session.explodeLevel)
    }

    @Test fun tapFallbackAndCancelledOrStaleDragsCannotCorruptAnotherLesson() {
        session.tapHandle()
        val cancel = session.beginPull()!!
        cancel.slide(-1f)
        session.endPull(cancel, cancelled = true)
        assertTrue(session.wallLesson)
        session.tapHandle()
        assertFalse(session.journeyActive)
        val old = session.beginPull()!!
        old.slide(0.95f)
        session.startJourney()
        session.endPull(old)
        session.tapHandle()
        assertFalse(session.wallLesson)
        assertEquals(1, session.explodeLevel)
        assertNull(session.beginPull())
        assertEquals("tricuspid_valve", session.journey!!.current!!.partId)
    }

    @Test fun controlsRealSizeTravelAndBlindTestHaveNoHandle() {
        session.controlsExpanded = true
        assertNull(session.beginPull())
        session.controlsExpanded = false
        session.magnified = false
        assertNull(session.beginPull())
        session.startJourney(short = true)
        assertTrue(session.handleAvailable)
        session.tapPart("aortic_valve", fromModel = true)
        assertEquals(1, session.journey!!.mistakes)
        session.tapPart("pulmonary_valve", fromModel = true)
        assertNull(session.beginPull())
        session.finishTravel(session.journeyCue as ValveCue.Travel, Long.MAX_VALUE)
        assertFalse(session.wallLesson)
        assertFalse(session.handleAvailable)
        session.tapHandle()
        assertTrue(session.recallActive)
        assertNull(session.highlightedPartId)
        assertNull(session.journeyCue)
        session.backFromRecall()
        assertFalse(session.magnified)
        assertNull(session.beginPull())
    }

    @Test fun tapOpensOverTimeAndReversingMidAnimationReturnsToRest() {
        val pose = WallReveal()
        pose.advance(0.08f, true, null)
        assertEquals(0.25f, pose.amount, 1e-5f)
        pose.advance(0.08f, false, null)
        assertEquals(0f, pose.amount, 0f)
        pose.advance(0.5f, true, null)
        assertEquals(1f, pose.amount, 0f)
        pose.advance(0.5f, false, null)
        assertEquals(0f, pose.amount, 0f)
    }
}
