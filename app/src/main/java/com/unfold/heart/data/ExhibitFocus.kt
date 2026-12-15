package com.unfold.heart.data

/**
 * 短练的视觉焦点来自同一滴血的实时进度，不创建另一套定时器。
 * 复测、退出、收拢过程中不保留文字、引线或教学材质。
 */
internal enum class ExhibitFocus(val number: String, val explanation: String) {
    SOURCE("01", "右心室收缩，把血液送向出口。"),
    GATE("02", "血液通过肺动脉瓣，离开右心室。"),
    TRUNK("03", "进入肺动脉干，再经左右肺动脉前往肺。");

    val partId: String
        get() {
            val step = ValveJourney.steps[ValveRecall.Target.RIGHT.journeyIndex]
            return when (this) {
                SOURCE -> step.fromPartId
                GATE -> step.partId
                TRUNK -> step.toPartId
            }
        }

    companion object {
        /** null 进度表示仍在观察或作答。只提示题干中的出发点，绝不提前亮出瓣口。 */
        fun at(shortLesson: Boolean, ready: Boolean, progress: Float?, done: Boolean): ExhibitFocus? = when {
            !shortLesson || !ready || done -> null
            progress == null || progress < 0.30f -> SOURCE
            progress < 0.70f -> GATE
            else -> TRUNK
        }
    }
}
