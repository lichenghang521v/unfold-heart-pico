package com.unfold.heart.data

import kotlin.random.Random

/** A single blind question, separate from the guided journey's score. */
object ValveRecall {
    // 两道题共用同一侧转，不用旋转方向暗示答案。仅旋转模型，保留观察者视角。
    const val YAW_DEGREES = 32f
    const val TURN_SECONDS = 0.55f

    enum class Target(
        val partId: String,
        val journeyIndex: Int,
        val question: String,
        val explanation: String,
    ) {
        RIGHT(
            "pulmonary_valve", 1,
            "先说出血液离开右心室后要去哪里，再点出右心室的出口瓣膜。",
            "肺动脉瓣位于右心室出口，血液经它进入肺动脉，流向肺。",
        ),
        LEFT(
            "aortic_valve", 3,
            "先说出血液离开左心室后要去哪里，再点出左心室的出口瓣膜。",
            "主动脉瓣位于左心室出口，血液经它进入主动脉，流向全身。",
        ),
    }

    private val targets = Target.values()
    private val valves = setOf("tricuspid_valve", "mitral_valve", Target.RIGHT.partId, Target.LEFT.partId)

    internal fun isValve(partId: String): Boolean = partId in valves

    fun start(index: Int = Random.nextInt(targets.size)): State {
        require(index in targets.indices) { "Unknown recall target: $index" }
        return start(targets[index])
    }

    /** 短练习复测刚才示范的同一道门，完整课程仍可随机或轮换。 */
    fun start(target: Target): State = State(target)

    data class State(
        val target: Target,
        val mistakes: Int = 0,
        val hintRequested: Boolean = false,
        val isComplete: Boolean = false,
        val wrongFeedback: String? = null,
    ) {
        val independentPass: Boolean
            get() = isComplete && mistakes == 0 && !hintRequested

        /** Missed taps aren't attempts. Retry by choosing again on this same state. */
        fun choose(partId: String?): State = when {
            isComplete || partId == null || !isValve(partId) -> this
            partId == target.partId -> copy(isComplete = true, wrongFeedback = null)
            else -> copy(mistakes = mistakes + 1, wrongFeedback = explainWrong(partId))
        }

        // 纠正“分不清进出”或“认反左右”，不提前点名正确瓣膜、目的地或屏幕位置。
        private fun explainWrong(partId: String): String {
            val right = target == Target.RIGHT
            val chamber = if (right) "右心室" else "左心室"
            val inlet = if (right) "tricuspid_valve" else "mitral_valve"
            return when (partId) {
                inlet -> "这是${chamber}的入口。找血离开它的那道门。"
                Target.RIGHT.partId, Target.LEFT.partId -> "这是另一侧的出口。再从${chamber}出发。"
                else -> "这是另一侧的入口。找${chamber}的出口。"
            }
        }

        fun hint(): State =
            if (isComplete || hintRequested) this else copy(hintRequested = true, wrongFeedback = null)
    }
}
