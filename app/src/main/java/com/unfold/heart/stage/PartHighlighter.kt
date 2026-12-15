package com.unfold.heart.stage

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import kotlin.math.pow

/**
 * 高亮选中零件：保留零件原本的颜色，只让它“亮起来”（提亮 + 暖色自发光），
 * 这样选中右心室时它仍然是心肌的颜色，一眼能认出是哪一块。
 *
 * GLB 里多个零件共用同一个材质（例如所有心肌都用 heart_mat），
 * 所以不能直接改原材质，而是为每种原材质建一个对应的高亮材质，临时替换。
 * 必须在主线程调用（SpatialView 的 update 回调就在主线程）。
 */
class PartHighlighter {
    private val originals = mutableMapOf<Entity, List<Material>>()
    private val glowFor = mutableMapOf<Material, Material>()
    private val retained = mutableSetOf<Material>()

    // A Kotlin reference does not keep an ECS resource alive after a material slot is replaced.
    private fun retain(material: Material): Material {
        if (retained.add(material)) material.toGlobal()
        return material
    }

    fun release() {
        originals.clear()
        glowFor.clear()
        retained.forEach { it.close() }
        retained.clear()
    }

    fun highlight(models: List<Entity>) {
        clear()
        for (entity in models) {
            val model = entity.components.get<ModelComponent>() ?: continue
            originals[entity] = model.materials.toList()
            for (i in 0 until model.materials.size) {
                val original = retain(model.materials[i])
                model.materials[i] = glowFor.getOrPut(original) { retain(glowing(original)) }
            }
        }
    }

    fun clear() {
        for ((entity, materials) in originals) {
            val model = entity.components.get<ModelComponent>() ?: continue
            materials.forEachIndexed { i, m -> model.materials[i] = m }
        }
        originals.clear()
    }

    private fun glowing(original: Material): Material {
        val pbr = original as? PhysicallyBasedMaterial
        // getBaseColor 返回的是 sRGB 编码值，setBaseColor 要的是线性值，先换算回来，否则会越来越亮
        val base = pbr?.getBaseColor()?.let(::srgbToLinear) ?: Color4(0.6f, 0.2f, 0.2f, 1f)
        return PhysicallyBasedMaterial.create().apply {
            setBaseColor(mix(base, WARM, 0.12f))
            setEmissiveColor(mix(base, WARM, 0.4f).let { Color4(it.red * GLOW, it.green * GLOW, it.blue * GLOW, 1f) })
            setMetallic(0f)
            setRoughness(pbr?.getRoughness() ?: 0.4f)
            pbr?.let { setCullingMode(it.getCullingMode()) }
        }
    }

    private companion object {
        val WARM = Color4(1f, 0.86f, 0.55f, 1f)
        const val GLOW = 0.22f

        fun srgbToLinear(c: Color4) =
            Color4(c.red.pow(2.2f), c.green.pow(2.2f), c.blue.pow(2.2f), c.alpha)

        fun mix(a: Color4, b: Color4, t: Float) =
            Color4(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)
    }
}
