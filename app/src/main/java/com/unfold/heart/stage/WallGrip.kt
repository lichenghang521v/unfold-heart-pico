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
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.geometry.Offset3D
import com.unfold.heart.data.HeartSession
import com.unfold.heart.data.WallPull

/** 仅这个带碰撞体的小拉柄接管拖动；模型射线和其他窗口仍走原输入路径。 */
internal class WallGrip {
    private var content: SpatialViewContent? = null
    private var disc: Entity? = null
    private var drag: WallPull? = null
    private val strokes = ArrayList<Entity>(3)
    private var checked = false
    private var scale = 0f
    private var lastBand = -1
    private var released = 0L

    fun attach(view: SpatialViewContent, root: Entity) {
        val mint = UnlitMaterial.create().apply { setBaseColor(Color4(0.28f, 1f, 0.87f, 1f)) }
        val ink = UnlitMaterial.create().apply { setBaseColor(Color4(0.012f, 0.065f, 0.085f, 1f)) }
        val radius = 0.0068f
        val pad = ModelEntity(MeshResource.createSphere(radius), mint).apply {
            setName("heart_wall_grip")
            transform().scaleVector = Vector3(1f, 1f, 0.32f)
            components.set(CollisionComponent(listOf(ShapeResource.createSphere(radius)), PhysicsMaterialResource()))
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
            enabled = false
        }
        pad.addChild(ModelEntity(MeshResource.createSphere(0.0058f), ink).apply {
            transform().position = Vector3(0f, 0f, 0.0022f)
        })
        // 箭头沿左下的拉开轨道。复位时整体转半圈，子网格没有碰撞体。
        fun stroke(x: Float, y: Float, size: Float, sin: Float, cos: Float) {
            val bar = MeshResource.createBox(Vector3(size, 0.0012f, 0.0006f), 0f)
            val line = ModelEntity(bar, mint)
            line.transform().position = Vector3(x, y, 0.0086f)
            line.transform().quaternion = Quat(0f, 0f, sin, cos)
            strokes.add(line)
            pad.addChild(line)
        }
        stroke(0f, 0f, 0.0068f, 0.38268343f, 0.92387953f)
        stroke(0f, -0.00225f, 0.0055f, 0f, 1f)
        stroke(-0.00225f, 0f, 0.0055f, 0.70710678f, 0.70710678f)
        root.addChild(pad)
        disc = pad
        content = view
    }

    fun update(displayScale: Float, visible: Boolean, amount: Float) {
        val pad = disc ?: return
        scale = displayScale
        if (pad.selfEnabled != visible) pad.enabled = visible
        if (!visible) return
        val ready = HeartSession.pull?.ready == true
        if (ready != checked) showCheck(ready)
        val d = WallReveal.WALL
        pad.transform().apply {
            position = Vector3(-0.013f + d[0] * amount, 0.013f + d[1] * amount, 0.057f + d[2] * amount)
            quaternion = if (!ready && HeartSession.wallLesson) Quat(0f, 0f, 1f, 0f) else Quat(0f, 0f, 0f, 1f)
        }
    }

    /** 到位时把现有三笔重排成正向的勾，不新增网格、材质或碰撞体。 */
    private fun showCheck(ready: Boolean) {
        checked = ready
        strokes[0].transform().position = if (ready) Vector3(0.0011f, 0.00025f, 0.0086f)
            else Vector3(0f, 0f, 0.0086f)
        strokes[1].transform().apply {
            position = if (ready) Vector3(-0.00245f, -0.001f, 0.0086f)
                else Vector3(0f, -0.00225f, 0.0086f)
            quaternion = if (ready) Quat(0f, 0f, -0.38268343f, 0.92387953f)
                else Quat(0f, 0f, 0f, 1f)
            scaleVector = Vector3(if (ready) 0.62f else 1f, 1f, 1f)
        }
        strokes[2].enabled = !ready
    }

    fun owns(entity: Entity?) = entity != null && entity.getName() == "heart_wall_grip"

    // 松手可能产生落在后方模型上的 tap；它也不是一次答题。
    fun blocksTap() = drag != null || (released != 0L && System.nanoTime() - released < 160_000_000L)

    fun tap() {
        HeartSession.tapHandle()
        Log.i(TAG, "tap open=${HeartSession.wallLesson}")
    }

    fun begin() {
        drag = HeartSession.beginPull() ?: return
        lastBand = -1
        Log.i(TAG, "drag start open=${HeartSession.wallLesson}")
    }

    fun move(delta: Offset3D) {
        val token = drag ?: return
        if (HeartSession.pull !== token) return
        val view = content ?: return
        // 两个点相减消掉窗口原点，使用 SDK 的当前物理比例和手性，不猜 px/m。
        val space = view.localSpatialCoordinateSpace
        val origin = view.convertPosition(Vector3(0f), ViewCoordinateSpace.Local, space)
        val point = view.convertPosition(Vector3(delta.x, delta.y, delta.z), ViewCoordinateSpace.Local, space)
        token.move(point.x - origin.x, point.y - origin.y, scale)
        val band = (token.amount * 4).toInt()
        if (band != lastBand) {
            lastBand = band
            Log.i(TAG, "drag amount=${token.amount}")
        }
    }

    fun finish(cancel: Boolean) {
        val token = drag ?: return
        drag = null
        released = System.nanoTime()
        HeartSession.endPull(token, cancel)
        Log.i(TAG, "drag end amount=${token.amount} cancel=$cancel open=${HeartSession.wallLesson}")
    }

    fun dispose() {
        finish(cancel = true)
        strokes.clear()
        checked = false
        disc = null
        content = null
    }

    private companion object { const val TAG = "HeartWallGrip" }
}
