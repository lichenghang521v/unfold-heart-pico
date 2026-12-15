package com.unfold.heart.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 跨窗口共享的学习状态。所有窗口运行在同一个进程里，
 * 心脏主窗口写入选中的零件，讲解窗口读取并显示。
 */
object HeartSession {
    @Volatile private var catalog: PartsCatalog? = null

    fun catalog(context: Context): PartsCatalog =
        catalog
            ?: synchronized(this) {
                catalog ?: PartsCatalog.load(context.applicationContext).also { catalog = it }
            }

    /** 当前选中的零件 id（parts.json 里的 id），null 表示未选中 */
    var selectedPartId: String? by mutableStateOf(null)

    /** 模型加载状态，讲解窗口用来提示 */
    var modelStatus: String by mutableStateOf("正在加载心脏模型…")

    /** 跳动速度：1 正常，0.5 / 0.25 慢放，0 暂停 */
    var beatSpeed: Float by mutableFloatStateOf(1f)

    /** true：放大显示，方便看清；false：真实大小 */
    var magnified: Boolean by mutableStateOf(true)

    /** 拆解档位：0 整体，1 四个腔（露出瓣膜），2 全部零件 */
    var explodeLevel: Int by mutableIntStateOf(0)

    var controlsExpanded by mutableStateOf(false)
    var backdropEnabled by mutableStateOf(true)
    internal var wallFocus: ExhibitFocus? by mutableStateOf(null)
        private set

    /** ECS 只在切换焦点时通知 Compose；拒绝刚退出的上一帧。 */
    @Synchronized
    internal fun presentFocus(cue: ValveCue?, next: ExhibitFocus?) {
        if (!wallLesson || journeyCue !== cue) return
        if (!journeyPlaying && next != null && next != ExhibitFocus.SOURCE) return
        if (wallFocus != next) wallFocus = next
    }
    val wallLesson: Boolean get() = journey?.short == true && !recallActive
    val handleAvailable: Boolean
        get() = if (journeyActive) wallLesson && !journeyPlaying
            else magnified && explodeLevel == 0 && !controlsExpanded && selectedPartId == null

    internal var pull: WallPull? by mutableStateOf(null)
        private set

    /** 回调持有这一次按下的令牌；换课、退出或重新开始后迟到的松手不能打开旧题。 */
    @Synchronized
    internal fun beginPull(): WallPull? {
        if (!handleAvailable || pull != null) return null
        return WallPull(wallLesson).also { pull = it }
    }

    @Synchronized
    internal fun endPull(gesture: WallPull, cancelled: Boolean = false) {
        if (pull !== gesture) return
        pull = null
        if (cancelled || !handleAvailable || wallLesson != gesture.wasOpen) return
        if (!gesture.ready) return
        if (gesture.wasOpen) exitJourney() else startJourney(short = true)
    }

    @Synchronized
    internal fun tapHandle() {
        if (!handleAvailable || pull != null) return
        if (wallLesson) exitJourney() else startJourney(short = true)
    }

    var journeyCue: ValveCue? by mutableStateOf(null)
        private set
    var journey: ValveJourney.Progress? by mutableStateOf(null)
        private set
    val journeyActive: Boolean get() = journey != null
    val journeyPlaying: Boolean get() = !recallActive && journeyCue is ValveCue.Travel
    private var priorLevel = 0
    private var priorMagnified = true
    var recall: ValveRecall.State? by mutableStateOf(null)
        private set
    val recallActive: Boolean get() = recall != null
    var recallNonValve: Boolean by mutableStateOf(false)
        private set
    var recallInputReady: Boolean by mutableStateOf(false)
    private var acceptAfter = 0L

    /** 只有短练要亲手转。未松手或不足 30°，即使渲染出 32° 的帧也不得判分。 */
    internal var turnPending by mutableStateOf(false)
        private set
    internal var turnMethod: TurnMethod? by mutableStateOf(null)
        private set
    @Volatile internal var turn: RecallDrag? = null
        private set
    @Volatile private var heldDegrees = 0f
    internal val seekDegrees: Float?
        get() = if (turnPending) turn?.degrees ?: heldDegrees else null

    /** 进入可答状态后，普通模型拖动也取得保护令牌，不允许抬手误报答题。 */
    @Synchronized
    internal fun beginTurn(): RecallDrag? {
        val round = recall ?: return null
        if (round.isComplete || turn != null) return null
        recallInputReady = false
        return RecallDrag(heldDegrees, turnPending).also { turn = it }
    }

    @Synchronized
    internal fun endTurn(gesture: RecallDrag, cancelled: Boolean = false, now: Long = System.nanoTime()) {
        if (turn !== gesture) return
        turn = null
        acceptAfter = maxOf(acceptAfter, now + RecallDrag.RELEASE_GUARD_NS)
        if (cancelled || !gesture.adjustsPose || !turnPending) return
        // 没拉到位留在当下角度，下次从这里继续；取消则保留本次按下前的姿态。
        heldDegrees = gesture.degrees
        if (heldDegrees >= RecallDrag.MIN_DEGREES) {
            turnMethod = TurnMethod.DRAG
            turnPending = false
        }
    }

    @Synchronized
    internal fun turnOnce(round: ValveRecall.State, now: Long = System.nanoTime()) {
        if (recall !== round || !turnPending || turn != null || round.isComplete) return
        turnMethod = TurnMethod.BUTTON
        turnPending = false
        acceptAfter = maxOf(acceptAfter, now + (ValveRecall.TURN_SECONDS * 1_000_000_000L).toLong())
    }

    /** 经过输入保护期，且绘制系统已清掉旧示意并完成转角，才接受模型命中。 */
    @Synchronized
    internal fun onCleanRecallFrame(round: ValveRecall.State, now: Long = System.nanoTime()) {
        if (recall === round && !turnPending && turn == null &&
            now >= acceptAfter && journeyCue !is ValveCue.Travel) {
            recallInputReady = true
        }
    }

    val highlightedPartId: String?
        get() = when {
            recallActive || journeyCue is ValveCue.Hint -> null
            wallLesson && journeyPlaying -> wallFocus?.partId
            else -> selectedPartId
        }

    @Synchronized
    fun startJourney(short: Boolean = false) {
        if (!journeyActive) {
            priorLevel = explodeLevel
            priorMagnified = magnified
        }
        switchRecall(null)
        journey = ValveJourney.Progress(short = short)
        // 短练局部让位，完整课仍用四腔拆分。
        explodeLevel = if (short) 0 else 1
        magnified = short || priorMagnified
    }

    @Synchronized
    fun exitJourney() {
        pull = null
        if (!journeyActive) return
        switchRecall(null)
        journey = null
        explodeLevel = priorLevel
        magnified = priorMagnified
    }

    @Synchronized
    fun finishTravel(travel: ValveCue.Travel, now: Long = System.nanoTime()) {
        if (recallActive || journeyCue !== travel || travel.remainingMillis(now) > 0) return
        if (journey?.short == true) {
            // 只考刚刚教过的那道门，切换时一次清空高亮、提示和旧选中。
            showRecall(ValveRecall.start(ValveRecall.Target.RIGHT))
        } else {
            journeyCue = null
            selectedPartId = null
        }
    }

    @Synchronized
    fun enterRecall(next: ValveRecall.State) {
        if (journey?.isComplete != true || journeyPlaying) return
        showRecall(next)
    }

    private fun showRecall(next: ValveRecall.State) {
        switchRecall(next)
        explodeLevel = 2
        magnified = true
    }

    @Synchronized
    fun backFromRecall() {
        if (!recallActive) return
        if (journey?.short == true) return exitJourney()
        switchRecall(null)
        explodeLevel = 1
        magnified = priorMagnified
    }

    @Synchronized
    fun switchRecall(next: ValveRecall.State?) {
        turn = null
        turnMethod = null
        heldDegrees = 0f
        turnPending = next != null && journey?.short == true
        wallFocus = null
        pull = null
        recallInputReady = false
        acceptAfter = System.nanoTime() + 650_000_000L
        journeyCue = null
        selectedPartId = null
        recallNonValve = false
        recall = next
    }

    @Synchronized
    fun hintRecall() {
        val round = recall ?: return
        if (round.isComplete || turnPending || turn != null || (journey?.short == true && !recallInputReady)) return
        recallNonValve = false
        recall = round.hint()
        journeyCue = ValveCue.Hint(ValveJourney.steps[round.target.journeyIndex])
    }

    @Synchronized
    fun tapPart(partId: String, fromModel: Boolean = false) {
        if (journeyPlaying || pull != null) return
        val round = recall
        if (round == null) {
            val lesson = journey
            if (lesson == null) {
                selectedPartId = if (partId == selectedPartId) null else partId
            } else if (!lesson.isComplete) {
                // 每个有效点击都是一次尝试；不能靠选择状态的重组来判分。
                val next = lesson.choose(partId)
                selectedPartId = partId
                journey = next
                journeyCue = next.cue
            }
            return
        }
        // 自测按每次模型实点判分，不复用“再点取消”或依赖两次点击之间发生重组。
        if (!fromModel || turnPending || turn != null || !recallInputReady || round.isComplete) return
        recallNonValve = !ValveRecall.isValve(partId)
        val answered = round.choose(partId)
        recall = answered
        if (answered.isComplete) {
            journeyCue = ValveCue.Travel(ValveJourney.steps[answered.target.journeyIndex], guided = false)
        }
    }

    /** 当前心动周期阶段，由跳动系统写入，讲解窗口显示 */
    var phase: CardiacPhase by mutableStateOf(CardiacPhase.DIASTOLE)
}

/** 拆解三档的名字，讲解窗口按钮用 */
val EXPLODE_LEVELS = listOf("整体", "四个腔", "全部零件")

/** 心动周期的三个阶段（75 次/分时一个周期 0.8 秒） */
enum class CardiacPhase(val title: String, val detail: String) {
    ATRIAL_SYSTOLE("心房收缩", "心房把血挤进心室，房室瓣开着"),
    VENTRICULAR_SYSTOLE("心室收缩 · 咚", "二尖瓣、三尖瓣关上，发出第一心音；血被泵进主动脉和肺动脉"),
    DIASTOLE("全心舒张 · 哒", "主动脉瓣、肺动脉瓣关上，发出第二心音；心房、心室一起回血"),
}
