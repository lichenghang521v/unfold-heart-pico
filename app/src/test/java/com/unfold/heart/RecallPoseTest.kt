package com.unfold.heart.stage

import com.pico.spatial.core.math.Vector3
import com.unfold.heart.data.ValveRecall
import kotlin.math.sin
import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecallPoseTest {
    @Test fun turnsOnceKeepsGuidesAlignedAndRestoresTheOriginalPose() {
        val pose = RecallPose()
        val point = Vector3(-0.03f, 0.04f, -0.055f)
        val front = 0.082f
        assertTrue(pose.atRest)
        assertNull(pose.advance(0.1f, false))
        for (dt in listOf(0.2f, ValveRecall.TURN_SECONDS)) {
            val q = pose.advance(dt, true)!!
            assertFalse(pose.atRest)
            val guide = Vector3(pose.frontX(point.x, point.z, front), point.y, front)
            assertEquals(q.rotateVector(point).x, q.rotateVector(guide).x, 1e-5f)
        }
        assertNull(pose.advance(0.1f, true))
        val original = pose.advance(ValveRecall.TURN_SECONDS, false)!!.rotateVector(point)
        assertTrue(pose.atRest)
        assertEquals(point.x, original.x, 1e-5f)
        assertEquals(point.z, original.z, 1e-5f)
        assertEquals(point.x, pose.frontX(point.x, point.z, front), 1e-5f)
    }

    @Test fun interruptedEntryReturnsToNeutralAndCanRestart() {
        val pose = RecallPose()
        val axis = Vector3(0f, 0f, 1f)
        val partial = pose.advance(0.15f, true)!!.rotateVector(axis).x
        assertTrue(partial > 0f)
        assertEquals(0f, pose.advance(0.2f, false)!!.rotateVector(axis).x, 1e-5f)
        val turned = pose.advance(0.6f, true)!!.rotateVector(axis)
        val angle = Math.toRadians(ValveRecall.YAW_DEGREES.toDouble())
        assertEquals(sin(angle).toFloat(), turned.x, 1e-5f)
        assertEquals(cos(angle).toFloat(), turned.z, 1e-5f)
    }
}
