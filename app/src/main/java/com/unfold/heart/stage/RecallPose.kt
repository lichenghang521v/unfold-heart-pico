package com.unfold.heart.stage

import com.pico.spatial.core.math.Quat
import com.unfold.heart.data.ValveRecall
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** 两道题使用同一角度，避免转动方向泄露答案。心脏根节点初始为单位旋转。 */
internal class RecallPose {
    private var phase = 0f
    private var yaw = 0f
    val atRest: Boolean get() = phase == 0f
    val turned: Boolean get() = phase == 1f

    /** 只在过渡时写入旋转；中途退出或重进从当前姿态反向，沿同一路径归位。 */
    fun advance(dt: Float, active: Boolean, seekDegrees: Float? = null): Quat? {
        val step = dt.coerceAtLeast(0f) / ValveRecall.TURN_SECONDS
        val seek = seekDegrees?.takeIf { active && it.isFinite() }
            ?.coerceIn(0f, ValveRecall.YAW_DEGREES)?.div(ValveRecall.YAW_DEGREES)
        // 手动时直接按手柄进度转动；反解缓动曲线，松手吸附、辅助转向或中途退出不会跳帧。
        val next = when (seek) {
            null -> (if (active) phase + step else phase - step).coerceIn(0f, 1f)
            0f, 1f -> seek
            else -> 0.5f - sin(asin(1f - 2f * seek) / 3f)
        }
        if (next == phase) return null
        phase = next
        val ratio = seek ?: (phase * phase * (3f - 2f * phase))
        yaw = PI.toFloat() * ValveRecall.YAW_DEGREES / 180f * ratio
        return Quat(0f, sin(yaw / 2f), 0f, cos(yaw / 2f))
    }

    /** 将提示点投到模型前方，保持旋转后的正视投影 x 与实际结构一致。 */
    fun frontX(x: Float, z: Float, front: Float): Float = x + (z - front) * tan(yaw)
}
