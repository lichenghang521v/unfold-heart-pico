package com.unfold.heart.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ValveRecallAngleTest {
    @Test fun shortRoundRepeatsTheTaughtExitWithoutRandomisingTheTarget() {
        val round = ValveRecall.start(ValveRecall.Target.RIGHT)
        val taught = ValveJourney.steps[round.target.journeyIndex]
        assertEquals("right_ventricle", taught.fromPartId)
        assertEquals("pulmonary_valve", taught.partId)
        assertNull(round.wrongFeedback)
        assertTrue(round.choose(taught.partId).independentPass)
    }

    @Test fun bothRoutesCorrectTheActualMisconceptionWithoutGivingAwayTheAnswer() {
        for (target in ValveRecall.Target.values()) {
            val round = ValveRecall.start(target)
            val right = target == ValveRecall.Target.RIGHT
            val sameSideInlet = if (right) "tricuspid_valve" else "mitral_valve"
            val otherInlet = if (right) "mitral_valve" else "tricuspid_valve"
            val otherOutlet = if (right) "aortic_valve" else "pulmonary_valve"
            val same = round.choose(sameSideInlet)
            val across = same.choose(otherInlet)
            val opposite = across.choose(otherOutlet)
            assertTrue(same.wrongFeedback!!.contains("入口"))
            assertFalse(same.wrongFeedback.contains("另一侧"))
            assertTrue(across.wrongFeedback!!.contains("另一侧的入口"))
            assertTrue(opposite.wrongFeedback!!.contains("另一侧的出口"))
            for (step in listOf(same, across, opposite)) {
                assertEquals(target, step.target)
                assertFalse(step.isComplete)
                val message = step.wrongFeedback!!
                assertTrue(message.contains(if (right) "右心室" else "左心室"))
                assertFalse(listOf("肺", "主动脉", "全身", "二尖瓣", "三尖瓣").any(message::contains))
            }
            assertEquals(3, opposite.mistakes)
            assertSame(opposite, opposite.choose("right_ventricle"))
            val corrected = opposite.choose(target.partId)
            assertTrue(corrected.isComplete)
            assertFalse(corrected.independentPass)
            assertNull(corrected.wrongFeedback)
            assertSame(corrected, corrected.choose(otherOutlet))
        }
    }

    @Test fun hintsAndNewRoundsDoNotRecycleOldWrongFeedback() {
        val round = ValveRecall.start(ValveRecall.Target.LEFT)
        val hinted = round.choose("pulmonary_valve").hint()
        assertNull(hinted.wrongFeedback)
        assertTrue(hinted.hintRequested)
        assertEquals(1, hinted.mistakes)
        val fresh = ValveRecall.start(ValveRecall.Target.LEFT)
        assertEquals(round, fresh)
        assertTrue(fresh.choose("aortic_valve").independentPass)
    }
}
