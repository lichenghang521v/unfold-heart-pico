package com.unfold.heart.stage

import com.unfold.heart.data.ExhibitFocus
import kotlin.math.abs

/** 所有装饰都是体积窗口的独立子实体，单位米，不继承心脏的缩放与旋转。 */
internal object ExhibitLayout {
    const val DIAMETER = 0.772f
    const val Y = 0.009f
    const val Z = -0.252f
    const val CAPTION_X = 0.282f

    /** 后缘保留 20 mm 心动余量。剖面转向、1:1 和完整课都不启用背衬。 */
    fun canShow(enabled: Boolean, magnified: Boolean, whole: Boolean, atRest: Boolean,
                recall: Boolean, backZ: Float): Boolean =
        enabled && magnified && whole && atRest && !recall && backZ > Z + 0.020f

    data class Leader(val captionX: Float, val middleX: Float, val length: Float, val y: Float, val z: Float)

    /** 引线与当前结构的前表面同深度，中间留下手柄、血滴与瓣口所在的禁画区。 */
    fun leader(spot: ExhibitFocus, point: FlowPoint, scale: Float, lift: Float, forward: Float): Leader {
        val side = if (spot == ExhibitFocus.SOURCE) -1f else 1f
        val keepOut = if (spot == ExhibitFocus.GATE) 0.060f else 0.032f
        val start = point.x * scale + side * keepOut
        // 右室外壁已经向左拉开，起点签再让出 22 mm；80 cm 的窗口内保留边距。
        val caption = if (spot == ExhibitFocus.SOURCE) -0.304f else CAPTION_X
        val end = caption - 0.085f * side
        return Leader(
            caption, (start + end) / 2f, abs(end - start),
            (point.y * scale + lift).coerceIn(-0.318f, 0.318f),
            (point.z * scale + forward).coerceIn(-0.36f, 0.370f),
        )
    }
}
