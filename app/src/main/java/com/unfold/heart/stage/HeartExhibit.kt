package com.unfold.heart.stage

import android.util.Log
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

/**
 * 仅两件程序生成的展陈物：一块薄的蓝灰色哑光圆背衬、一根短引线。
 * 不接收射线、不写背景深度、不更改房间或相机。能力不足时保留原课和实体交互。
 */
internal class HeartExhibit(content: SpatialViewContent) {
    private val backdrop = add(content, "exhibit_backdrop") {
        // 与手柄、血滴相同的实心闭合球面。压扁 Z 轴后不依赖单面平面的法向或纹理透明混合。
        val material = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.086f, 0.185f, 0.225f, 1f))
            setDepthTest(true)
            setDepthWrite(false)
        }
        val radius = ExhibitLayout.DIAMETER / 2f
        val thickness = 0.004f
        ModelEntity(MeshResource.createSphere(radius), material).apply {
            // 前表面仍为布局定义的 Z，实际厚度 8 mm，向后生长而不侵入实体或净空。
            transform().scaleVector = Vector3(1f, 1f, thickness / radius)
            transform().position = Vector3(0f, ExhibitLayout.Y, ExhibitLayout.Z - thickness)
        }
    }

    private val line = add(content, "exhibit_leader") {
        val material = UnlitMaterial.create().apply {
            setBaseColor(Color4(0.54f, 0.87f, 0.84f, 1f))
            setDepthTest(true)
            setDepthWrite(false)
        }
        ModelEntity(MeshResource.createBox(Vector3(0.1f, 0.0022f, 0.0022f), 0f), material)
    }

    private fun add(content: SpatialViewContent, id: String, create: () -> Entity): Entity? = try {
        create().apply {
            setName(id)
            enabled = false
            content.addEntity(this)
        }
    } catch (failure: Exception) {
        Log.w("HeartExhibit", "$id unavailable; continuing without decoration", failure)
        null
    }

    fun update(show: Boolean, leader: ExhibitLayout.Leader?) {
        backdrop?.let {
            if (it.selfEnabled != show) {
                it.enabled = show
                Log.i("HeartExhibit", "matte visible=$show z=${ExhibitLayout.Z}")
            }
        }
        val bar = line ?: return
        if (leader == null) {
            if (bar.selfEnabled) bar.enabled = false
            return
        }
        bar.transform().apply {
            position = Vector3(leader.middleX, leader.y, leader.z)
            scaleVector = Vector3(leader.length / 0.1f, 1f, 1f)
        }
        if (!bar.selfEnabled) bar.enabled = true
    }
}
