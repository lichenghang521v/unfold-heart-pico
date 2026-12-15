package com.unfold.heart.stage

import com.unfold.heart.data.WallPull
import kotlin.math.max

/**
 * 只牵动右室网格、随行右冠脉和遮挡瓣口的肺动脉干及两支。其余结构不爆炸、不缩放。
 * 原模型没有独立瓣叶或切片；局部让位是结构示意，不是切开组织。
 */
internal class WallReveal {
    var amount = 0f
        private set

    fun advance(dt: Float, open: Boolean, pull: WallPull?) {
        // 拖动即停即看；单击、松手吸附和取消才使用缓动。
        val target = if (open) 1f else 0f
        val step = dt.coerceAtLeast(0f) / 0.32f
        amount = pull?.amount ?: (amount + (target - amount).coerceIn(-step, step)).coerceIn(0f, 1f)
    }

    // 预留教学血流的 86 mm 纵向包络，答对后不会因局部让位又缩放一次。
    fun fitExtent(extent: Float) = max(extent, 0.086f * amount)

    companion object {
        val WALL = floatArrayOf(WallPull.X, WallPull.Y, 0.002f)
        private val VESSELS = floatArrayOf(0.007f, 0.018f, -0.003f)
        fun shift(id: String) = when (id) {
            "right_ventricle", "right_coronary_artery" -> WALL
            "pulmonary_trunk", "left_pulmonary_artery", "right_pulmonary_artery" -> VESSELS
            else -> null
        }
    }
}
