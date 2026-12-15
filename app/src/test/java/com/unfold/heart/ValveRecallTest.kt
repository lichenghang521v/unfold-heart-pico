package com.unfold.heart.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ValveRecallTest {
    @Test fun bothOutflowQuestionsAllowIndependentFirstTry() {
        listOf("pulmonary_valve", "aortic_valve").forEachIndexed { index, part ->
            val round = ValveRecall.start(index)
            assertEquals(part, round.target.partId)
            assertEquals(1 + index * 2, round.target.journeyIndex)
            assertFalse(round.independentPass)
            assertTrue(round.choose(part).independentPass)
        }
    }

    @Test fun correctionDoesNotBecomeAnIndependentFirstTryOrRequestAHint() {
        val wrong = ValveRecall.start(0).choose("aortic_valve").choose("tricuspid_valve")
        assertFalse(wrong.isComplete)
        assertFalse(wrong.hintRequested)
        val corrected = wrong.choose("pulmonary_valve")
        assertEquals(2, corrected.mistakes)
        assertTrue(corrected.isComplete)
        assertFalse(corrected.independentPass)
    }

    @Test fun hintAloneDisqualifiesThisRoundButNotTheNext() {
        val hinted = ValveRecall.start(1).hint()
        assertSame(hinted, hinted.hint())
        val done = hinted.choose("aortic_valve")
        assertTrue(done.hintRequested)
        assertEquals(0, done.mistakes)
        assertTrue(done.isComplete)
        assertFalse(done.independentPass)
        assertTrue(ValveRecall.start(1).choose("aortic_valve").independentPass)
    }

    @Test fun missesAndLateEventsAreIgnored() {
        val round = ValveRecall.start(0)
        assertSame(round, round.choose(null).choose("").choose("right_ventricle"))
        val done = round.choose("pulmonary_valve")
        assertSame(done, done.choose("mitral_valve").hint().choose("pulmonary_valve"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownTarget() {
        ValveRecall.start(2)
    }

    @Test fun questionsDoNotRevealTheRouteBeforeTheLearnerNamesIt() {
        for (target in ValveRecall.Target.values()) {
            assertTrue(target.question.contains("心室"))
            assertTrue(target.question.contains("说出"))
            assertFalse(listOf("肺", "全身", "主动脉").any { target.question.contains(it) })
        }
    }

    @Test fun actualModelTapsCountTwiceWithoutRecompositionAndIgnoreLateInputs() {
        HeartSession.switchRecall(ValveRecall.start(0))
        try {
            HeartSession.tapPart("aortic_valve", fromModel = true) // pose not ready
            HeartSession.recallInputReady = true
            HeartSession.tapPart("aortic_valve") // label path
            assertEquals(0, HeartSession.recall!!.mistakes)
            repeat(2) { HeartSession.tapPart("aortic_valve", fromModel = true) }
            assertEquals(2, HeartSession.recall!!.mistakes)
            HeartSession.tapPart("pulmonary_valve", fromModel = true)
            val done = HeartSession.recall!!
            assertTrue(done.isComplete)
            assertFalse(done.independentPass)
            assertTrue(HeartSession.journeyCue is ValveCue.Travel)
            HeartSession.tapPart("aortic_valve", fromModel = true)
            HeartSession.hintRecall()
            assertSame(done, HeartSession.recall)
            assertTrue(HeartSession.journeyCue is ValveCue.Travel)
            assertEquals(null, HeartSession.selectedPartId)
        } finally {
            HeartSession.switchRecall(null)
        }
    }

    @Test fun hintClearsStaleNonValveAndNextQuestionResetsTheGate() {
        HeartSession.switchRecall(ValveRecall.start(0))
        try {
            HeartSession.recallInputReady = true
            HeartSession.tapPart("right_ventricle", fromModel = true)
            assertTrue(HeartSession.recallNonValve)
            assertEquals(0, HeartSession.recall!!.mistakes)
            HeartSession.hintRecall()
            assertFalse(HeartSession.recallNonValve)
            assertTrue(HeartSession.journeyCue is ValveCue.Hint)
            HeartSession.tapPart("pulmonary_valve", fromModel = true)
            assertFalse(HeartSession.recall!!.independentPass)
            HeartSession.switchRecall(ValveRecall.start(1))
            assertFalse(HeartSession.recallInputReady)
            assertFalse(HeartSession.recall!!.hintRequested)
            assertEquals(null, HeartSession.journeyCue)
        } finally {
            HeartSession.switchRecall(null)
        }
        assertFalse(HeartSession.recallActive)
    }
}
