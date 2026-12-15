package com.unfold.heart.stage

import com.unfold.heart.data.ExhibitFocus
import com.unfold.heart.data.HeartSession as session
import com.unfold.heart.data.ValveCue
import com.unfold.heart.data.ValveJourney
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class ExhibitTest {
    @After fun restore() {
        session.exitJourney()
        session.explodeLevel = 0
        session.magnified = true
        session.selectedPartId = null
        session.controlsExpanded = false
        session.backdropEnabled = true
    }

    @Test fun realTravelClockDeterminesOnlyOneFocusAndNeverRevealsAtRest() {
        val cue = ValveCue.Travel(ValveJourney.steps[1])
        fun at(ms: Long): ExhibitFocus? {
            val frame = FlowFrame(cue, cue.started + ms * 1_000_000L, throughWall = true)
            return ExhibitFocus.at(true, true, frame.progress, frame.done)
        }
        val marks = (0L..3_800L step 10L).map { at(it)?.partId }.distinct()
        assertEquals(listOf("right_ventricle", "pulmonary_valve", "pulmonary_trunk", null), marks)
        assertEquals(ExhibitFocus.SOURCE, at(900))
        assertEquals(ExhibitFocus.GATE, at(1_748))
        assertEquals(ExhibitFocus.TRUNK, at(2_900))
        assertNull(at(3_800))
        assertNull(ExhibitFocus.at(false, true, 0.5f, false))
        assertNull(ExhibitFocus.at(true, false, 0.5f, false))
        assertEquals(ExhibitFocus.SOURCE, ExhibitFocus.at(true, true, null, false))
    }

    @Test fun openingAndMistakesDoNotRevealTheGate() {
        session.tapHandle()
        session.presentFocus(null, ExhibitFocus.SOURCE)
        assertEquals("right_ventricle", session.wallFocus?.partId)
        assertNull(session.highlightedPartId)
        for (id in listOf("aortic_valve", "tricuspid_valve", "mitral_valve")) {
            session.tapPart(id)
            session.presentFocus(session.journeyCue, ExhibitFocus.GATE)
            assertEquals(ExhibitFocus.SOURCE, session.wallFocus)
            assertFalse(session.journeyPlaying)
            assertNull(session.highlightedPartId)
        }
        assertEquals(3, session.journey!!.mistakes)
    }

    @Test fun controllerTapAndSideAnswerUseOneClockAndBlindRoundRemovesFocus() {
        for (viaModel in listOf(false, true)) {
            session.startJourney(short = true)
            session.presentFocus(null, ExhibitFocus.SOURCE)
            session.tapPart("pulmonary_valve", fromModel = viaModel)
            val cue = session.journeyCue as ValveCue.Travel
            for (focus in ExhibitFocus.entries) {
                session.presentFocus(cue, focus)
                assertEquals(focus.partId, session.highlightedPartId)
                session.tapPart("tricuspid_valve")
                assertSame(cue, session.journeyCue)
            }
            session.finishTravel(cue, Long.MAX_VALUE)
            session.presentFocus(cue, ExhibitFocus.GATE)
            assertTrue(session.recallActive)
            assertNull(session.wallFocus)
            assertNull(session.highlightedPartId)
            assertFalse(session.handleAvailable)
            assertTrue(session.turnPending)
            session.turnOnce(session.recall!!)
            session.onCleanRecallFrame(session.recall!!, Long.MAX_VALUE)
            session.tapPart("pulmonary_valve", fromModel = false)
            assertFalse(session.recall!!.isComplete)
            session.tapPart("pulmonary_valve", fromModel = true)
            assertTrue(session.recall!!.independentPass)
            session.backFromRecall()
        }
    }

    @Test fun staleFrameCannotPaintOnAReopenedOrFullLesson() {
        session.tapHandle()
        session.tapPart("pulmonary_valve", fromModel = true)
        val stale = session.journeyCue!!
        session.presentFocus(stale, ExhibitFocus.GATE)
        session.exitJourney()
        assertNull(session.wallFocus)
        session.tapHandle()
        session.presentFocus(stale, ExhibitFocus.TRUNK)
        assertNull(session.wallFocus)
        session.startJourney()
        session.tapPart("tricuspid_valve")
        session.presentFocus(session.journeyCue, ExhibitFocus.GATE)
        assertNull(session.wallFocus)
        assertEquals("tricuspid_valve", session.highlightedPartId)
    }

    @Test fun backdropIsInBoundsBehindTheHeartAndWithdrawsOnOverlapOrQuiz() {
        val plate = ExhibitLayout
        assertTrue(abs(plate.Y) + plate.DIAMETER / 2 < 0.4f)
        assertTrue(plate.Z > -0.4f)
        val rear = 0.09f - 4.45f * 0.0605f
        val teachingRear = 0.09f - 3.942f * 0.0685f
        for (z in listOf(rear, teachingRear)) {
            assertTrue(plate.canShow(true, true, true, true, false, z))
        }
        assertFalse(plate.canShow(false, true, true, true, false, rear))
        assertFalse(plate.canShow(true, false, true, true, false, rear))
        assertFalse(plate.canShow(true, true, false, true, false, rear))
        assertFalse(plate.canShow(true, true, true, false, false, rear))
        assertFalse(plate.canShow(true, true, true, true, true, rear))
        assertFalse(plate.canShow(true, true, true, true, false, plate.Z + 0.019f))
    }

    @Test fun captionAndLeaderStayOutsideTheGateAndAboveTheSourceOnlyWhenNeeded() {
        val near = mapOf(
            ExhibitFocus.SOURCE to FlowPoint(-0.019f, -0.031f, 0.062f),
            ExhibitFocus.GATE to FlowPoint(-0.0015f, 0.0387f, 0.0273f),
            ExhibitFocus.TRUNK to FlowPoint(0.0074f, 0.0683f, 0.0455f),
        )
        var height = -1f
        for ((focus, point) in near) {
            val line = ExhibitLayout.leader(focus, point, 3.942f, 0.045f, 0.09f)
            assertTrue(abs(line.captionX) + 0.09f < 0.4f)
            assertTrue(line.length in 0f..0.2f)
            assertTrue(abs(line.middleX) - line.length / 2 > 0.05f)
            assertTrue(line.y > height && line.y < 0.33f)
            assertTrue(line.z < 0.38f && line.z > 0.09f)
            height = line.y
        }
    }
}
