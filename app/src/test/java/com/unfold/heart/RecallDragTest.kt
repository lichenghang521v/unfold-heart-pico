package com.unfold.heart.stage

import com.pico.spatial.core.math.Vector3
import com.unfold.heart.data.HeartSession as session
import com.unfold.heart.data.RecallDrag
import com.unfold.heart.data.TurnMethod
import com.unfold.heart.data.ValveCue
import com.unfold.heart.data.ValveJourney
import com.unfold.heart.data.ValveRecall
import kotlin.math.abs
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class RecallDragTest {
    @After fun clear() {
        session.exitJourney()
        session.magnified = true
        session.beatSpeed = 1f
        session.explodeLevel = 0
        session.selectedPartId = null
        session.controlsExpanded = false
    }

    private fun enter(): ValveRecall.State {
        session.startJourney(short = true)
        session.tapPart("pulmonary_valve", fromModel = true)
        session.finishTravel(session.journeyCue as ValveCue.Travel, Long.MAX_VALUE)
        return session.recall!!
    }

    @Test fun progressionIsLinearUndoableAndIndependentOfElapsedTime() {
        val round = enter()
        val token = session.beginTurn()!!
        val pose = RecallPose()
        val axis = Vector3(0f, 0f, 1f)
        assertTrue(token.adjustsPose)
        assertNull(pose.advance(9f, true, session.seekDegrees))
        assertTrue(pose.atRest)
        token.move(0.09f)
        val half = pose.advance(0.01f, true, session.seekDegrees)!!.rotateVector(axis)
        assertEquals(sin(Math.toRadians(16.0)).toFloat(), half.x, 1e-5f)
        assertEquals(0f, RecallDrag.knobX(token.degrees), 1e-6f)
        assertNull(pose.advance(9f, true, session.seekDegrees))
        token.move(-0.045f)
        token.move(Float.NaN)
        token.move(Float.POSITIVE_INFINITY)
        assertEquals(8f, token.degrees, 1e-4f)
        session.endTurn(token)
        assertEquals(8f, session.seekDegrees!!, 1e-4f)
        session.onCleanRecallFrame(round, Long.MAX_VALUE)
        assertFalse(session.recallInputReady)
        val follow = session.beginTurn()!!
        assertEquals(8f, follow.startDegrees, 1e-4f)
        follow.move(10f)
        assertEquals(32f, follow.degrees, 0f)
        session.endTurn(follow, cancelled = true)
        assertEquals(8f, session.seekDegrees!!, 1e-4f)
        assertTrue(session.turnPending)
    }

    @Test fun crossingWhileHeldCannotScoreOrRequestHintAndReleaseBelowThresholdStaysLocked() {
        val round = enter()
        val knob = session.beginTurn()!!
        knob.move(0.18f)
        val pose = RecallPose()
        pose.advance(1f, true, session.seekDegrees)
        assertTrue(pose.turned)
        session.turnOnce(round)
        session.onCleanRecallFrame(round, Long.MAX_VALUE)
        session.hintRecall()
        session.tapPart("aortic_valve", true)
        session.tapPart("pulmonary_valve", true)
        assertSame(round, session.recall)
        assertNull(session.turnMethod)
        assertNull(session.highlightedPartId)
        assertNull(session.wallFocus)
        assertNull(session.journeyCue)
        assertFalse(session.handleAvailable)
        assertFalse(session.recallInputReady)
        knob.move(-0.01126f)
        session.endTurn(knob)
        assertTrue(session.seekDegrees!! < 30f)
        session.onCleanRecallFrame(round, Long.MAX_VALUE)
        assertFalse(session.recallInputReady)
    }

    @Test fun minimumReleaseSettlesAt32AndRequiresANewTapAfterTheGuard() {
        val round = enter()
        val knob = session.beginTurn()!!
        knob.move(0.16875f)
        assertEquals(30f, knob.degrees, 1e-5f)
        val pose = RecallPose()
        val axis = Vector3(0f, 0f, 1f)
        val before = pose.advance(0.05f, true, session.seekDegrees)!!.rotateVector(axis)
        assertFalse(pose.turned)
        val release = System.nanoTime() + 2_000_000_000L
        session.endTurn(knob, now = release)
        assertEquals(TurnMethod.DRAG, session.turnMethod)
        assertNull(session.seekDegrees)
        assertFalse(session.recallInputReady)
        val after = pose.advance(0.001f, true, session.seekDegrees)!!.rotateVector(axis)
        assertTrue(after.x >= before.x && after.x - before.x < 0.003f)
        val final = pose.advance(0.20f, true, session.seekDegrees)!!.rotateVector(axis)
        assertEquals(sin(Math.toRadians(32.0)).toFloat(), final.x, 1e-5f)
        assertTrue(pose.turned)
        session.onCleanRecallFrame(round, release + RecallDrag.RELEASE_GUARD_NS - 1)
        session.tapPart("pulmonary_valve", true)
        assertFalse(session.recallInputReady)
        assertFalse(session.recall!!.isComplete)
        session.onCleanRecallFrame(round, release + RecallDrag.RELEASE_GUARD_NS)
        assertTrue(session.recallInputReady)
        session.tapPart("pulmonary_valve")
        assertFalse(session.recall!!.isComplete)
        session.tapPart("pulmonary_valve", true)
        assertTrue(session.recall!!.independentPass)
        assertNull(session.beginTurn())
    }

    @Test fun buttonUsesSameTurnAndNormalDragNeverBecomesAnAnswer() {
        val round = enter()
        val t = System.nanoTime() + 1_000_000_000L
        session.turnOnce(round, t)
        assertEquals(TurnMethod.BUTTON, session.turnMethod)
        assertFalse(session.turnPending)
        assertFalse(session.recall!!.hintRequested)
        session.onCleanRecallFrame(round, t + 549_999_999L)
        assertFalse(session.recallInputReady)
        session.onCleanRecallFrame(round, t + 550_000_000L)
        assertTrue(session.recallInputReady)
        val regular = session.beginTurn()!!
        assertFalse(regular.adjustsPose)
        regular.move(0.2f)
        assertNull(session.seekDegrees)
        session.onCleanRecallFrame(round, Long.MAX_VALUE)
        session.tapPart("aortic_valve", true)
        assertEquals(0, session.recall!!.mistakes)
        session.endTurn(regular, now = t + 600_000_000L)
        session.onCleanRecallFrame(round, t + 799_999_999L)
        session.tapPart("pulmonary_valve", true)
        assertFalse(session.recall!!.isComplete)
        session.onCleanRecallFrame(round, t + 800_000_000L)
        session.tapPart("aortic_valve", true)
        assertEquals(1, session.recall!!.mistakes)
        session.tapPart("pulmonary_valve", true)
        assertTrue(session.recall!!.isComplete)
        assertFalse(session.recall!!.independentPass)
    }

    @Test fun exitClearsHeldGestureRestoresPoseAndRejectsOldCallbacks() {
        session.magnified = false
        session.beatSpeed = 0f
        val old = enter()
        val knob = session.beginTurn()!!
        knob.move(0.15f)
        val pose = RecallPose()
        pose.advance(0.1f, true, session.seekDegrees)
        assertFalse(pose.atRest)
        session.backFromRecall()
        assertNull(session.turn)
        assertNull(session.seekDegrees)
        assertNull(session.turnMethod)
        assertFalse(session.turnPending)
        assertFalse(session.magnified)
        assertEquals(0f, session.beatSpeed)
        pose.advance(1f, false, session.seekDegrees)
        assertTrue(pose.atRest)
        val next = enter()
        session.turnOnce(old)
        session.endTurn(knob)
        session.onCleanRecallFrame(old, Long.MAX_VALUE)
        assertSame(next, session.recall)
        assertEquals(0f, session.seekDegrees!!, 0f)
        assertNull(session.turnMethod)
        assertFalse(session.recallInputReady)
    }

    @Test fun fullCourseKeepsAutomaticPoseAndBothTargetsUseOneRail() {
        for (target in ValveRecall.Target.entries) {
            session.startJourney()
            for (step in ValveJourney.steps) {
                session.tapPart(step.partId)
                session.finishTravel(session.journeyCue as ValveCue.Travel, Long.MAX_VALUE)
            }
            val round = ValveRecall.start(target)
            session.enterRecall(round)
            assertFalse(session.turnPending)
            assertNull(session.seekDegrees)
            assertNull(session.turnMethod)
            val pose = RecallPose()
            pose.advance(0.55f, true, session.seekDegrees)
            assertTrue(pose.turned)
            session.onCleanRecallFrame(round, Long.MAX_VALUE)
            assertTrue(session.recallInputReady)
            val guard = session.beginTurn()!!
            assertFalse(guard.adjustsPose)
            session.tapPart(target.partId, true)
            assertFalse(session.recall!!.isComplete)
            session.endTurn(guard)
            session.onCleanRecallFrame(round, Long.MAX_VALUE)
            session.tapPart(target.partId, true)
            assertTrue(session.recall!!.independentPass)
            session.exitJourney()

            enter()
            session.switchRecall(ValveRecall.start(target))
            val token = session.beginTurn()!!
            token.move(0.18f)
            assertEquals(32f, token.degrees, 0f)
            session.endTurn(token)
            assertEquals(TurnMethod.DRAG, session.turnMethod)
            session.exitJourney()
        }
    }

    @Test fun orbitStaysInsideTheVolumeWithNoDirectionalHint() {
        val r = RecallDrag.RADIUS
        assertTrue(abs(RecallDrag.Y) + r <= 0.39f)
        assertTrue(abs(RecallDrag.Z) + r <= 0.39f)
        assertEquals(-RecallDrag.knobX(0f), RecallDrag.knobX(32f), 1e-6f)
        assertTrue(RecallDrag.knobX(32f) + r < 0.39f)
    }
}
