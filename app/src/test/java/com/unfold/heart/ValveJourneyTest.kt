package com.unfold.heart

import com.unfold.heart.data.ValveCue
import com.unfold.heart.data.ValveJourney
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ValveJourneyTest {
    @Test fun startsWithRightHeartThenCrossesToLeft() {
        assertEquals(
            listOf("tricuspid_valve", "pulmonary_valve", "mitral_valve", "aortic_valve"),
            ValveJourney.steps.map { it.partId },
        )
        var progress = ValveJourney.Progress()
        for (step in ValveJourney.steps) progress = progress.choose(step.partId)
        assertTrue(progress.isComplete)
        assertEquals(0, progress.mistakes)
        assertSame(progress, progress.choose("tricuspid_valve"))
    }

    @Test fun landmarksAndOxygenationChangeAtTheLungs() {
        assertEquals(listOf(false, false, true, true), ValveJourney.steps.map { it.oxygenated })
        assertEquals("pulmonary_trunk", ValveJourney.steps[1].toPartId)
        assertEquals("left_atrium", ValveJourney.steps[2].fromPartId)
        assertEquals("aorta", ValveJourney.steps.last().toPartId)
        assertTrue(ValveJourney.steps.all { it.partId != it.fromPartId && it.partId != it.toPartId })
    }

    @Test fun wrongSelectionDoesNotAdvanceAndRetryWorks() {
        val wrong = ValveJourney.Progress().choose("mitral_valve")
        assertEquals(0, wrong.completed)
        assertEquals(1, wrong.mistakes)
        val corrected = wrong.choose("tricuspid_valve")
        assertEquals(1, corrected.completed)
        assertEquals(1, corrected.mistakes)
        assertFalse(corrected.isComplete)
        assertEquals(ValveJourney.steps.first().explanation, corrected.feedback)
        val hint = wrong.cue as ValveCue.Hint
        assertEquals("right_atrium", hint.step.fromPartId)
        assertEquals("right_ventricle", hint.step.toPartId)
        assertEquals(ValveCue.Travel(ValveJourney.steps.first()), corrected.cue)
    }
}
