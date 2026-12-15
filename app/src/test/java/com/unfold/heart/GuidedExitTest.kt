package com.unfold.heart

import com.unfold.heart.data.HeartSession
import com.unfold.heart.data.ValveCue
import com.unfold.heart.data.ValveJourney
import com.unfold.heart.data.ValveRecall
import com.unfold.heart.stage.FlowFrame
import com.unfold.heart.stage.FlowPoint
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class GuidedExitTest {
    @After fun reset() {
        HeartSession.exitJourney()
        HeartSession.magnified = true
        HeartSession.explodeLevel = 0
        HeartSession.beatSpeed = 1f
    }

    @Test fun explicitMisconceptionsAndRepeatedWrongTapsNeverAdvance() {
        HeartSession.startJourney(short = true)
        val errors = mapOf("tricuspid_valve" to "方向反了", "aortic_valve" to "另一侧",
            "right_ventricle" to "起点", "pulmonary_trunk" to "终点")
        for ((id, reason) in errors) repeat(2) {
            HeartSession.tapPart(id)
            val lesson = HeartSession.journey!!
            assertEquals(0, lesson.completed)
            assertTrue(lesson.feedback!!.contains(reason))
            assertFalse(lesson.feedback.contains("肺动脉瓣"))
            assertNull(HeartSession.highlightedPartId)
            assertFalse(HeartSession.recallActive)
        }
        assertEquals(8, HeartSession.journey!!.mistakes)
    }

    @Test fun tutorialPrecedesSameValveRecallAndOnlyAModelTapAfterCleanFrameCanPass() {
        HeartSession.startJourney(short = true)
        val taught = HeartSession.journey!!.current!!
        assertEquals("pulmonary_valve", taught.partId)
        HeartSession.tapPart(taught.partId)
        val travel = HeartSession.journeyCue as ValveCue.Travel
        val end = travel.started + travel.durationMillis * 1_000_000L
        HeartSession.tapPart("aortic_valve")
        HeartSession.finishTravel(travel, end - 1)
        HeartSession.enterRecall(ValveRecall.start(1))
        assertTrue(HeartSession.journeyPlaying)
        assertFalse(HeartSession.recallActive)
        HeartSession.finishTravel(travel, end)
        val round = HeartSession.recall!!
        assertEquals(taught.partId, round.target.partId)
        assertNull(HeartSession.journeyCue)
        assertNull(HeartSession.selectedPartId)
        assertNull(HeartSession.highlightedPartId)
        HeartSession.tapPart(taught.partId, fromModel = true)
        assertFalse(HeartSession.recall!!.isComplete)
        HeartSession.onCleanRecallFrame(round, Long.MAX_VALUE)
        assertFalse(HeartSession.recallInputReady)
        HeartSession.turnOnce(round)
        HeartSession.onCleanRecallFrame(round, Long.MAX_VALUE)
        HeartSession.tapPart(taught.partId)
        assertFalse(HeartSession.recall!!.isComplete)
        HeartSession.tapPart(taught.partId, fromModel = true)
        assertTrue(HeartSession.recall!!.independentPass)
    }

    @Test fun oldClockCannotResurrectAnExitedOrRestartedLesson() {
        HeartSession.explodeLevel = 2
        HeartSession.magnified = false
        HeartSession.beatSpeed = 0f
        HeartSession.startJourney(short = true)
        HeartSession.tapPart("pulmonary_valve")
        val stopped = HeartSession.journeyCue as ValveCue.Travel
        HeartSession.exitJourney()
        HeartSession.finishTravel(stopped, Long.MAX_VALUE)
        assertFalse(HeartSession.journeyActive)
        assertFalse(HeartSession.recallActive)
        assertNull(HeartSession.journeyCue)
        assertFalse(HeartSession.magnified)
        assertEquals(2, HeartSession.explodeLevel)
        assertEquals(0f, HeartSession.beatSpeed)
        HeartSession.startJourney(short = true)
        HeartSession.tapPart("pulmonary_valve")
        HeartSession.finishTravel(stopped, Long.MAX_VALUE)
        assertTrue(HeartSession.journeyPlaying)
        HeartSession.finishTravel(HeartSession.journeyCue as ValveCue.Travel, Long.MAX_VALUE)
        HeartSession.backFromRecall()
        assertFalse(HeartSession.journeyActive)
        assertFalse(HeartSession.magnified)
        assertEquals(2, HeartSession.explodeLevel)
    }

    @Test fun fullLessonStillRequiresEveryGateAndRestoresPreQuizPose() {
        HeartSession.magnified = false
        HeartSession.startJourney()
        for (step in ValveJourney.steps) {
            assertEquals(step, HeartSession.journey!!.current)
            HeartSession.tapPart(step.partId)
            HeartSession.finishTravel(HeartSession.journeyCue as ValveCue.Travel, Long.MAX_VALUE)
            assertFalse(HeartSession.recallActive)
        }
        assertEquals(4, HeartSession.journey!!.completed)
        HeartSession.enterRecall(ValveRecall.start(1))
        assertEquals(2, HeartSession.explodeLevel)
        HeartSession.backFromRecall()
        assertEquals(1, HeartSession.explodeLevel)
        assertFalse(HeartSession.magnified)
        assertTrue(HeartSession.journey!!.isComplete)
    }

    @Test fun clearanceIsTemporaryAndThe3dPathGoesThroughTheRealValveCentre() {
        val cue = ValveCue.Travel(ValveJourney.steps[1])
        val start = FlowPoint(-0.018f, -0.057f, 0.036f)
        val valve = FlowPoint(-0.002f, 0.039f, 0.012f)
        val end = FlowPoint(0.001f, 0.073f, 0.017f)
        fun frame(at: Long) = FlowFrame(cue, cue.started + at * 1_000_000L)
        assertEquals(0f, frame(0).clearance, 0f)
        val middle = frame(1_748)
        assertEquals(1f, middle.clearance, 0f)
        assertNull(middle.offset(cue.step.partId))
        assertTrue(middle.offset(cue.step.toPartId)!![1] > 0f)
        val crossing = start.via(valve, end, middle.progress)
        assertEquals(valve.x, crossing.x, 1e-5f)
        assertEquals(valve.y, crossing.y, 1e-5f)
        assertEquals(valve.z, crossing.z, 1e-5f)
        assertEquals(end.y, start.via(valve, end, frame(3_000).progress).y, 1e-5f)
        assertEquals(0f, frame(cue.durationMillis).clearance, 0f)
        assertFalse(ValveCue.Travel(cue.step, guided = false).closeup)
    }
}
