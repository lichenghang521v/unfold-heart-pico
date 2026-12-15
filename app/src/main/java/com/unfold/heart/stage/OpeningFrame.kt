package com.unfold.heart.stage

/** 仅用于整颗心脏的放大观察。拆解或切回 1:1 后完全交还原有构图。 */
internal class OpeningFrame {
    private var phase = 0f
    private var focus = 0f
    val neutral: Boolean get() = phase == 0f
    val lift: Float get() = focus * 0.045f
    val forward: Float get() = focus * 0.09f

    fun advance(dt: Float, magnified: Boolean, level: Int, lesson: Boolean, recall: Boolean) {
        val focusWhole = magnified && level == 0 && !lesson && !recall
        val change = dt.coerceAtLeast(0f) / 0.30f
        phase = (phase + if (focusWhole) change else -change).coerceIn(0f, 1f)
        focus = phase * phase * (3f - 2f * phase)
    }

    /** 开场回弹、拆合过渡时都按当帧包围盒限幅，0.8 m 窗口每侧至少留 16 mm 给心跳。 */
    fun scale(base: Float, extent: Float, depth: Float): Float {
        if (neutral) return base
        val enlarged = base * (1f + (4.45f / MAGNIFIED_SCALE - 1f) * focus)
        return minOf(enlarged, (0.384f - lift) / extent, (0.384f - forward) / depth)
    }
}
