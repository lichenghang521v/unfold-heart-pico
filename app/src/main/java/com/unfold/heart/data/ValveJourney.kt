package com.unfold.heart.data

/** Follow one drop of blood through the four gates of the heart. */
data class ValveStep(
    val partId: String,
    val fromPartId: String,
    val toPartId: String,
    val oxygenated: Boolean,
    val clue: String,
    val explanation: String,
)

sealed interface ValveCue {
    val step: ValveStep

    /** UI、局部让位和血滴共享一次作答的同一个单调时钟，不各自累积帧时间。 */
    data class Travel(override val step: ValveStep, val guided: Boolean = true) : ValveCue {
        val started = System.nanoTime()
        val closeup = guided && step.fromPartId in setOf("right_atrium", "right_ventricle")
        val durationMillis = if (closeup) 3_800L else ValveJourney.TRAVEL_MILLIS

        fun remainingMillis(now: Long = System.nanoTime()) =
            (durationMillis - (now - started).coerceAtLeast(0L) / 1_000_000L).coerceAtLeast(0L)

        fun fraction(now: Long = System.nanoTime()): Float =
            1f - remainingMillis(now).toFloat() / durationMillis
    }
    data class Hint(override val step: ValveStep) : ValveCue
}

object ValveJourney {
    const val TRAVEL_MILLIS = 1_600L

    val steps = listOf(
        ValveStep("tricuspid_valve", "right_atrium", "right_ventricle", false, "从右心房进入右心室，要经过哪道门？", "三尖瓣：右心房 → 右心室。"),
        ValveStep("pulmonary_valve", "right_ventricle", "pulmonary_trunk", false, "从右心室出发去肺，要经过哪道门？", "肺动脉瓣：右心室 → 肺动脉。血接下来在肺中获得氧气。"),
        ValveStep("mitral_valve", "left_atrium", "left_ventricle", true, "血从肺回到左心房，接着进入左心室。找出中间的门。", "二尖瓣：左心房 → 左心室。"),
        ValveStep("aortic_valve", "left_ventricle", "aorta", true, "从左心室流向全身前，最后经过哪道门？", "主动脉瓣：左心室 → 主动脉 → 全身。"),
    )

    private fun misconception(step: ValveStep, choice: String): String {
        if (choice == step.fromPartId) return "这是血流的起点。要找的是血离开它时经过的门。"
        if (choice == step.toPartId) return "这是血流的终点。再往前找一道门。"
        val other = steps.firstOrNull { it.partId == choice }
            ?: return "这是其他结构。看看青色起点与金色终点之间，哪一道是瓣膜？"
        val right = step.fromPartId.startsWith("right_")
        val sameSide = right == other.fromPartId.startsWith("right_")
        val inlet = other.fromPartId.endsWith("_atrium")
        val role = if (inlet) "入口" else "出口"
        val side = if (right) "右心室" else "左心室"
        val wanted = if (step.fromPartId.endsWith("_atrium")) "入口" else "出口"
        return if (!sameSide) "那是另一侧的${role}。这次找${side}的${wanted}。"
            else "这是${side}的${role}，方向反了。再找它的${wanted}。"
    }

    data class Progress(
        val completed: Int = 0,
        val mistakes: Int = 0,
        val feedback: String? = null,
        val cue: ValveCue? = null,
        val short: Boolean = false,
    ) {
        val isComplete: Boolean get() = completed >= (if (short) 1 else steps.size)
        val current: ValveStep? get() = when {
            isComplete -> null
            short -> steps[ValveRecall.Target.RIGHT.journeyIndex]
            else -> steps[completed]
        }

        fun choose(partId: String): Progress {
            val step = current ?: return this
            if (partId != step.partId) {
                return copy(
                    mistakes = mistakes + 1,
                    feedback = misconception(step, partId),
                    cue = ValveCue.Hint(step),
                )
            }
            return copy(completed = completed + 1, feedback = step.explanation, cue = ValveCue.Travel(step))
        }
    }
}
