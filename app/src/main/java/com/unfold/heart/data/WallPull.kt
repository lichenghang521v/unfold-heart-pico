package com.unfold.heart.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 右室外壁沿左下轨道让位；模型局部单位为米。非离散手势：按住不动会停在原开度。 */
internal class WallPull(val wasOpen: Boolean) {
    @Volatile var amount = if (wasOpen) 1f else 0f
        private set

    // 位置只供每帧渲染消费；只有跨过吸附点才让侧卡重组。合上和打开共用同一边界。
    var ready by mutableStateOf(false)
        private set
    val prompt: String
        get() = when {
            wasOpen && ready -> "松手合上右心室"
            wasOpen -> "继续向右上推"
            ready -> "松手打开右心室"
            else -> "继续向左下拉"
        }

    /** 手柄位移先转成体积窗口米，再投影到与模型相同的轨道。反向可拉回，正交抖动不影响开度。 */
    fun move(dx: Float, dy: Float, scale: Float) {
        if (!dx.isFinite() || !dy.isFinite() || !scale.isFinite() || scale < 1f) return
        val step = (dx * X + dy * Y) / (scale * (X * X + Y * Y))
        amount = (amount + step).coerceIn(0f, 1f)
        val toggle = (amount >= 0.5f) != wasOpen
        if (ready != toggle) ready = toggle
    }

    companion object {
        const val X = -0.018f
        const val Y = -0.016f
    }
}
