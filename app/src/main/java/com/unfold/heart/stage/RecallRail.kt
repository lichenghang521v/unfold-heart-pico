package com.unfold.heart.stage

import android.util.Log
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.ViewCoordinateSpace
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.geometry.Offset3D
import com.unfold.heart.data.HeartSession
import com.unfold.heart.data.RecallDrag

/** 固定在体积窗口内，独立于心脏根节点。只有白色圆钮可拖，横杆和终点无碰撞体。 */
internal class RecallRail {
    private var view: SpatialViewContent? = null
    private var rail: Entity? = null
    private var knob: Entity? = null
    private var gesture: RecallDrag? = null
    private var band = -1
    private var blockUntil = 0L

    fun attach(content: SpatialViewContent) {
        val group = Entity().apply {
            setName("recall_rail")
            transform().position = Vector3(0f, RecallDrag.Y, RecallDrag.Z)
            enabled = false
        }
        val dark = UnlitMaterial.create().apply { setBaseColor(Color4(0.18f, 0.23f, 0.28f, 1f)) }
        val white = UnlitMaterial.create().apply { setBaseColor(Color4(0.97f, 0.98f, 1f, 1f)) }
        val width = RecallDrag.WIDTH
        val radius = RecallDrag.RADIUS
        group.addChild(ModelEntity(MeshResource.createBox(Vector3(width, 0.014f, 0.006f), 0f), dark).apply {
            transform().position = Vector3(0f, 0f, -0.017f)
        })
        group.addChild(ModelEntity(MeshResource.createSphere(0.013f), dark).apply {
            transform().position = Vector3(width / 2f, 0f, -0.017f)
        })
        val thumb = ModelEntity(MeshResource.createSphere(radius), white).apply {
            setName(KNOB)
            transform().scaleVector = Vector3(1f, 1f, 0.32f)
            components.set(CollisionComponent(listOf(ShapeResource.createSphere(radius)), PhysicsMaterialResource()))
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
        }
        // 三条短纹只代表可以抓握，不指向任一答案。
        val groove = MeshResource.createBox(Vector3(0.0028f, 0.018f, 0.001f), 0f)
        for (i in -1..1) thumb.addChild(ModelEntity(groove, dark).apply {
            transform().position = Vector3(i * 0.007f, 0f, radius + 0.001f)
        })
        group.addChild(thumb)
        content.addEntity(group)
        rail = group
        knob = thumb
        view = content
    }

    fun update(seekDegrees: Float?) {
        val group = rail ?: return
        val visible = seekDegrees != null
        if (group.selfEnabled != visible) group.enabled = visible
        if (seekDegrees != null) {
            knob?.transform()?.position = Vector3(RecallDrag.knobX(seekDegrees), 0f, 0f)
        }
    }

    fun owns(entity: Entity?) = entity?.getName() == KNOB

    // 拖动时被另一个入口退出，也要吞掉旧指针松手产生的尾随 tap。
    fun blocksTap() = gesture != null || System.nanoTime() < blockUntil

    /** 待转时只认圆钮。判分阶段的普通拖动走防误触路径，不再改变角度。 */
    fun accepts(entity: Entity): Boolean =
        if (HeartSession.turnPending) owns(entity)
        else HeartSession.recall?.isComplete == false

    fun begin() {
        gesture = HeartSession.beginTurn() ?: return
        band = -1
        Log.i(TAG, "drag start adjust=${gesture?.adjustsPose}")
    }

    fun move(delta: Offset3D) {
        val token = gesture ?: return
        if (HeartSession.turn !== token || !token.adjustsPose) return
        val content = view ?: return
        // 轨道与体积窗口同尺度，不除以心脏的放大倍数。
        val space = content.localSpatialCoordinateSpace
        val origin = content.convertPosition(Vector3(0f), ViewCoordinateSpace.Local, space)
        val end = content.convertPosition(Vector3(delta.x, delta.y, delta.z), ViewCoordinateSpace.Local, space)
        token.move(end.x - origin.x)
        val next = (token.degrees / 8f).toInt()
        if (next != band) {
            band = next
            Log.i(TAG, "degrees=${token.degrees}")
        }
    }

    fun finish(cancel: Boolean) {
        val token = gesture ?: return
        gesture = null
        val now = System.nanoTime()
        blockUntil = now + RecallDrag.RELEASE_GUARD_NS
        HeartSession.endTurn(token, cancelled = cancel, now = now)
        Log.i(TAG, "drag end degrees=${token.degrees} cancel=$cancel pending=${HeartSession.turnPending}")
    }

    fun dispose() {
        finish(cancel = true)
        view = null
        knob = null
        rail = null
    }

    private companion object {
        const val KNOB = "recall_turn_knob"
        const val TAG = "HeartRecallTurn"
    }
}
