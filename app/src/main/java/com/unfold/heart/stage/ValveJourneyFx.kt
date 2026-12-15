package com.unfold.heart.stage

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.unfold.heart.data.ValveCue
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** Schematic guide across the exposed anatomy; not a blood-flow physics simulation. */
class ValveJourneyFx(root: Entity, private val center: FloatArray, parts: List<AnimatedPart>) {
    private val byId = parts.associateBy { it.part.id }
    private val centers = parts.mapNotNull { p -> p.part.center?.let { p.part.id to it } }.toMap()
    private var active: ValveCue? = null
    private var seconds = 0f

    private val startMarker = marker(root, "journey_hint_start", Color4(0.11f, 1f, 0.86f, 1f), 0.0045f)
    private val endMarker = marker(root, "journey_hint_destination", Color4(1f, 0.78f, 0.16f, 1f), 0.0045f)
    private val blueDrop = marker(root, "journey_drop_right", Color4(0.30f, 0.65f, 1f, 1f), 0.0045f)
    private val redDrop = marker(root, "journey_drop_left", Color4(1f, 0.32f, 0.26f, 1f), 0.0045f)
    private val trail = List(4) { i ->
        marker(root, "journey_trail_$i", Color4(0.23f, 0.80f, 1f, 1f), 0.0034f - 0.0005f * i)
    }
    private val markers = listOf(startMarker, endMarker, blueDrop, redDrop) + trail

    internal fun nearPoint(id: String, pose: RecallPose): FlowPoint? =
        anchor(id, pose, local = false, near = true)

    internal fun tick(dt: Float, cue: ValveCue?, pose: RecallPose, frame: FlowFrame?) {
        val newCue = active !== cue
        if (newCue) {
            active = cue
            seconds = 0f
            markers.forEach { it.enabled = false }
        } else {
            seconds += dt
        }
        cue ?: return
        if (frame?.done == true) {
            markers.forEach { if (it.selfEnabled) it.enabled = false }
            return
        }
        val step = cue.step
        val local = frame?.local == true
        val guide = frame?.guide == true
        val from = anchor(step.fromPartId, pose, local && !guide, near = guide) ?: return
        val to = anchor(step.toPartId, pose, local && !guide, near = guide) ?: return
        when (cue) {
            is ValveCue.Hint -> {
                val pulse = 1f + 0.17f * sin(2 * PI.toFloat() * seconds)
                place(startMarker, from, pulse)
                place(endMarker, to, pulse)
                if (newCue) Log.i(TAG, "hint from=${step.fromPartId} to=${step.toPartId}")
            }
            is ValveCue.Travel -> {
                val valve = anchor(step.partId, pose, local) ?: return
                val p = frame?.progress ?: return
                if (newCue) Log.i(TAG, "travel from=${step.fromPartId} via=${step.partId} to=${step.toPartId}")
                val reveal = frame.guideStrength
                if (reveal <= 0f) {
                    markers.forEach { if (it.selfEnabled) it.enabled = false }
                    return
                }
                fun path(u: Float) = if (guide) from.guideVia(valve, to, u) else from.via(valve, to, u)
                if (local) {
                    // 只有完整课保留双端点；短练由单颗蓝滴接力，不和固定色点重叠。
                    if (!guide) {
                        val first = nearPoint(step.fromPartId, pose) ?: return
                        val last = nearPoint(step.toPartId, pose) ?: return
                        place(startMarker, first, reveal * (1f - 0.5f * p))
                        place(endMarker, last, reveal * (0.55f + 0.8f * p))
                    }
                    for ((i, bead) in trail.withIndex()) {
                        val u = p - (i + 1) * 0.046f
                        if (u > 0f) place(bead, path(u), reveal)
                        else if (bead.selfEnabled) bead.enabled = false
                    }
                }
                val scale = (1f + 0.25f * sin(PI.toFloat() * p)) * reveal
                place(if (step.oxygenated) redDrop else blueDrop, path(p), scale)
            }
        }
    }

    private fun anchor(id: String, pose: RecallPose, local: Boolean, near: Boolean = false): FlowPoint? {
        val target = byId[id] ?: return null
        val c = centers[id] ?: return null
        val o = target.offset
        // Artery segment midpoint lies too close to or below the valve in this projection.
        // Use its upper visible segment so the teaching arrow does not look like backflow.
        val anchorY = if (local || near) c[1] else when (id) {
            "aorta", "pulmonary_trunk" -> {
                val yHi = target.part.boundsMax?.get(1) ?: c[1]
                yHi * 0.82f + c[1] * 0.18f
            }
            else -> c[1]
        }
        val beat = target.beat
        val px = beat?.let { it.pivot[0] + (c[0] - it.pivot[0]) * it.side } ?: c[0]
        val py = beat?.let { it.pivot[1] + (anchorY - it.pivot[1]) * it.up } ?: anchorY
        val pz = beat?.let { it.pivot[2] + (c[2] - it.pivot[2]) * it.side } ?: c[2]
        val x = px + o[0] - center[0]
        val y = py + o[1] - center[1]
        val depth = pz + o[2] - center[2]
        if (local) return FlowPoint(x, y, depth)
        val z = if (near) (target.part.boundsMax?.get(2) ?: c[2]) + o[2] - center[2] + 0.004f
            else byId.values.fold(0f) { front, part ->
                val hi = part.part.boundsMax ?: return@fold front
                max(front, hi[2] + part.offset[2] - center[2])
            } + 0.008f
        return FlowPoint(pose.frontX(x, depth, z), y, z)
    }

    private fun place(entity: Entity, p: FlowPoint, scale: Float) {
        entity.transform().apply {
            position = Vector3(p.x, p.y, p.z)
            scaleVector = Vector3(scale)
        }
        if (!entity.selfEnabled) entity.enabled = true
    }

    private fun marker(root: Entity, name: String, color: Color4, radius: Float): Entity {
        val mesh = MeshResource.createSphere(radius)
        val material = UnlitMaterial.create().apply { setBaseColor(color) }
        return ModelEntity(mesh, material).also { entity ->
            entity.setName(name)
            entity.enabled = false
            root.addChild(entity)
        }
    }

    private companion object {
        const val TAG = "ValveJourneyFx"
    }
}
