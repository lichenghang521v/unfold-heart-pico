package com.unfold.heart.stage

import com.unfold.heart.data.HeartSession as session
import com.unfold.heart.data.ValveCue
import com.unfold.heart.data.ValveJourney
import com.unfold.heart.data.WallPull
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class PullAndGuideTest {
    @After fun reset() {
        session.exitJourney()
        session.explodeLevel = 0
        session.selectedPartId = null
        session.magnified = true
        session.controlsExpanded = false
    }

    private fun WallPull.slide(fraction: Float) = move(WallPull.X * fraction, WallPull.Y * fraction, 1f)

    @Test fun checkAndPromptUseTheSameThresholdAsTheReleaseInBothDirections() {
        val open = session.beginPull()!!
        assertFalse(open.ready)
        assertEquals("继续向左下拉", open.prompt)
        open.slide(.5f)
        assertTrue(open.ready)
        assertEquals("松手打开右心室", open.prompt)
        assertFalse(session.wallLesson)
        session.endPull(open)
        assertTrue(session.wallLesson)
        val close = session.beginPull()!!
        close.slide(-.5f)
        assertFalse(close.ready)
        assertEquals("继续向右上推", close.prompt)
        close.slide(-.001f)
        assertTrue(close.ready)
        assertEquals("松手合上右心室", close.prompt)
        assertTrue(session.wallLesson)
        session.endPull(close)
        assertFalse(session.journeyActive)
        assertNull(session.pull)
    }

    @Test fun reversingACheckAndLeavingMidGestureCannotSwitchLessons() {
        val token = session.beginPull()!!
        token.slide(.76f)
        assertTrue(token.ready)
        token.slide(-.28f)
        assertFalse(token.ready)
        session.endPull(token)
        assertFalse(session.journeyActive)
        session.tapHandle()
        val old = session.beginPull()!!
        old.slide(-.8f)
        session.startJourney()
        session.endPull(old)
        assertNull(session.pull)
        assertEquals("tricuspid_valve", session.journey!!.current!!.partId)
    }

    @Test fun headAndTrailCanOnlyMoveWhileTheWallIsClearAndVanishBeforeRetraction() {
        val travel = ValveCue.Travel(ValveJourney.steps[1])
        fun frame(ms: Int) = FlowFrame(travel, travel.started + ms * 1_000_000L, throughWall = true)
        for (ms in 0..3800) {
            val f = frame(ms)
            assertTrue(f.guide)
            assertTrue(f.guideStrength in 0f..1f)
            if (ms <= 608 || ms >= 3192) assertEquals(0f, f.guideStrength, 0f)
            if (ms in 760..2888) assertEquals(1f, f.guideStrength, .00001f)
            if (f.guideStrength > 0f) assertEquals(1f, f.clearance, .00001f)
        }
        assertEquals(.5f, frame(1748).progress, .00001f)
        assertTrue(frame(3800).done)
    }

    @Test fun nearSurfaceGuideCrossesExactGateAndNeverMovesBackTowardTheVentricle() {
        val from = FlowPoint(-.019f, -.031f, .062f)
        val gate = FlowPoint(-.0015f, .0387f, .0118f)
        val to = FlowPoint(.0074f, .0683f, .0455f)
        assertEquals(gate, from.guideVia(gate, to, .5f))
        var previous = from.y
        for (i in 0..1000) {
            val t = i / 1000f
            val q = from.guideVia(gate, to, t)
            val original = from.via(gate, to, t)
            assertEquals(original.x, q.x, .000001f)
            assertEquals(original.y, q.y, .000001f)
            assertTrue(q.y >= previous)
            previous = q.y
            if (t <= .25f) assertEquals(from.z, q.z, .000001f)
            if (t >= .75f) assertEquals(to.z, q.z, .000001f)
            assertTrue(q.z >= gate.z)
        }
    }

    @Test fun ordinaryFourValveLessonAndPostRecallKeepTheirOriginalTravel() {
        for (step in ValveJourney.steps) {
            for (guided in listOf(true, false)) {
                val travel = ValveCue.Travel(step, guided)
                for (dt in listOf(0L, 100L, 800L, travel.durationMillis - 50)) {
                    val frame = FlowFrame(travel, travel.started + dt * 1_000_000L)
                    assertFalse(frame.guide)
                    assertEquals(if (frame.local) frame.clearance else 1f, frame.guideStrength, 0f)
                }
            }
        }
    }
}
