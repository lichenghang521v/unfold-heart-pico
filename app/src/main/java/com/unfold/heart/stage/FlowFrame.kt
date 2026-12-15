package com.unfold.heart.stage

import com.unfold.heart.data.ValveCue

/** 右心教学镜头：只移动邻近结构，瓣膜本身、相机和全局尺度不动。 */
internal class FlowFrame(
    val cue: ValveCue.Travel,
    now: Long = System.nanoTime(),
    private val throughWall: Boolean = false,
) {
    private val time = cue.fraction(now)
    val done: Boolean get() = time >= 1f
    val local: Boolean get() = cue.closeup
    val clearance = if (local) smooth(time / 0.16f) * smooth((1f - time) / 0.16f) else 0f
    val progress = if (local) ((time - 0.16f) / 0.60f).coerceIn(0f, 1f) else time

    val guide = throughWall && local
    // 先让出视线，再由同一时钟启动血滴；回位前收掉整条尾迹，避免看成逆流。
    val guideStrength = when {
        // fraction = 1 - remaining / duration，使用同样的减法避免边界浮点尾差。
        guide -> smooth((time - (1f - 0.84f)) / 0.04f) * smooth((1f - 0.16f - time) / 0.08f)
        local -> clearance
        else -> 1f
    }

    fun offset(id: String): FloatArray? {
        if (!local) return null
        // 短练仍是整体构图；不叠加四腔爆炸图的 67 mm 补偿。
        if (throughWall) return when (id) {
            "pulmonary_trunk", "left_pulmonary_artery", "right_pulmonary_artery" -> SHORT_OUTFLOW
            "right_ventricle", "right_coronary_artery" -> SHORT_WALL
            "aorta" -> BACK
            else -> null
        }
        return when (id) {
            // 原爆炸图中肺动脉干随心室下移。示意时把它及两支一起移到瓣膜上方。
            "pulmonary_trunk", "left_pulmonary_artery", "right_pulmonary_artery" -> OUTFLOW
            "right_ventricle", "right_coronary_artery" -> VENTRICLE
            "interventricular_septum", "papillary_anterior" -> WALL
            "tricuspid_valve" -> if (cue.step.partId == id) null else INLET
            else -> null
        }
    }

    private fun smooth(t: Float): Float {
        val p = t.coerceIn(0f, 1f)
        return p * p * (3f - 2f * p)
    }

    private companion object {
        val SHORT_OUTFLOW = floatArrayOf(-0.003f, 0.006f, 0f)
        val SHORT_WALL = floatArrayOf(0f, -0.017f, -0.003f)
        val BACK = floatArrayOf(0f, 0f, -0.008f)
        val OUTFLOW = floatArrayOf(0.014f, 0.067f, -0.024f)
        val VENTRICLE = floatArrayOf(0f, -0.021f, -0.008f)
        val WALL = floatArrayOf(0.024f, 0f, 0f)
        val INLET = floatArrayOf(-0.012f, 0f, 0f)
    }
}

/** 经过真实三维中心，而不是在最前方屏幕平面上滑过；连线仅作方向示意。 */
internal data class FlowPoint(val x: Float, val y: Float, val z: Float) {
    private fun toward(other: FlowPoint, t: Float) = FlowPoint(
        x + (other.x - x) * t, y + (other.y - y) * t, z + (other.z - z) * t,
    )

    /**
     * 短练的近面导视：X、Y 按结构中心方向前进，深度从右室近面平滑进入瓣区中心，
     * 再露出到肺动脉干近面。仅作教学方向示意，并非血流仿真或真实瓣叶开合。
     */
    fun guideVia(gate: FlowPoint, end: FlowPoint, progress: Float): FlowPoint {
        if (progress <= 0f) return this
        if (progress >= 1f) return end
        if (progress == 0.5f) return gate
        val delta = progress * 2f - 1f
        val endpoint = if (delta < 0f) this else end
        val d = kotlin.math.abs(delta)
        val t = minOf(1f, 2f * d)
        return FlowPoint(
            gate.x + (endpoint.x - gate.x) * d,
            gate.y + (endpoint.y - gate.y) * d,
            gate.z + (endpoint.z - gate.z) * (t * t * (3f - 2f * t)),
        )
    }

    fun via(gate: FlowPoint, end: FlowPoint, progress: Float): FlowPoint {
        val p = progress.coerceIn(0f, 1f)
        return if (p < 0.5f) toward(gate, p * 2f) else gate.toward(end, (p - 0.5f) * 2f)
    }
}
