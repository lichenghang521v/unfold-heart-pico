package com.unfold.heart.data

/** 只认手柄横向位移，单位是体积窗口米。两种出口共用同一轨道和角度，不读题目答案。 */
internal class RecallDrag(val startDegrees: Float, val adjustsPose: Boolean) {
    @Volatile var degrees = startDegrees
        private set

    fun move(dxMeters: Float) {
        if (!adjustsPose || !dxMeters.isFinite()) return
        degrees = (degrees + dxMeters / WIDTH * ValveRecall.YAW_DEGREES)
            .coerceIn(0f, ValveRecall.YAW_DEGREES)
    }

    companion object {
        const val MIN_DEGREES = 30f
        const val WIDTH = 0.18f
        const val Y = -0.352f
        const val Z = 0.312f
        const val RADIUS = 0.028f
        const val RELEASE_GUARD_NS = 200_000_000L
        fun knobX(degrees: Float) = WIDTH * (degrees / ValveRecall.YAW_DEGREES - 0.5f)
    }
}

internal enum class TurnMethod { DRAG, BUTTON }
