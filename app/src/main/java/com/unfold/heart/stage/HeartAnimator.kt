package com.unfold.heart.stage

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.math.Vector3
import com.unfold.heart.data.CardiacPhase
import com.unfold.heart.data.HeartSession
import com.unfold.heart.data.ExhibitFocus
import com.unfold.heart.data.Part
import com.unfold.heart.data.ValveCue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** 拆解与课程的基础放大倍率；整颗心脏的开场构图独立处理 */
const val MAGNIFIED_SCALE = 3f

/** 心脏（含拆开后的零件和标签）在窗口里允许占到的半宽（米）。窗口是 0.8 米立方体，留一点边 */
private const val FIT_HALF_EXTENT = 0.36f

/** 一组一起跳动的零件（心房 / 心室）绕同一个中心缩放，同组零件之间不会裂开 */
class BeatGroup(val pivot: FloatArray) {
    var side = 1f
    var up = 1f
}

/** 场景里的一个零件：节点 + 当前拆解偏移 */
class AnimatedPart(val part: Part, val node: Entity, val beat: BeatGroup?) {
    val baseOffset = FloatArray(3)
    val offset = FloatArray(3)
}

/** 零件的名字标签：挂在心脏外面（不随心脏缩放，字不会变大变小），每帧跟着零件走 */
class PartLabel(val entity: Entity, val target: AnimatedPart, val anchor: FloatArray, val minLevel: Int) {
    var shown = true
    /** 标签大约的宽高（米），用来互相避让；按中文字数估算 */
    val width = 0.03f + 0.017f * target.part.nameZh.length
    val height = 0.042f
    /** 当前显示位置（窗口平面内，米），平滑地追向避让后的位置 */
    var x = Float.NaN
    var y = 0f
    var wantX = 0f
    var wantY = 0f
}

/**
 * 心脏的全部动画：开场“长大”、放大/真实大小、拆解、按心动周期跳动、在瓣膜位置发出心音、标签跟随。
 *
 * 由 [HeartBeatSystem] 每帧调用 [tick]。心动周期按 75 次/分（0.8 秒）的教科书时相：
 * - 0.0–0.1 s 心房收缩
 * - 0.1–0.4 s 心室收缩，开始时房室瓣关闭 → 第一心音“咚”
 * - 0.4–0.8 s 全心舒张，开始时半月瓣关闭 → 第二心音“哒”
 */
class HeartAnimator internal constructor(
    private val grip: WallGrip,
    private val rail: RecallRail,
    private val exhibit: HeartExhibit,
    private val root: Entity,
    /** 模型包围盒中心（模型坐标），心脏被平移到这里为原点 */
    private val center: FloatArray,
    private val parts: List<AnimatedPart>,
    private val atria: BeatGroup?,
    private val ventricles: BeatGroup?,
    private val labels: List<PartLabel>,
    bpm: Float,
    /** 心音 id（s1/s2）→ 挂在瓣膜位置的播放器 */
    private val sounds: Map<String, AudioPlayerController>,
    private val journeyFx: ValveJourneyFx,
) {
    private val recallPose = RecallPose()
    private val opening = OpeningFrame()
    private val wall = WallReveal()
    private var baseScale = 0f
    private val period = 60f / bpm
    private var elapsed = 0f
    private var cycle = 0f
    private var displayScale = 0f
    private var soundSpeed = -1f

    /** 每一档拆开后，所有零件离中心最远处（米，模型尺度），用来自动缩小以放进窗口 */
    private val halfExtent = FloatArray(3) { level -> extentAt(level) }

    fun tick(dt: Float) {
        elapsed += dt
        val level = HeartSession.explodeLevel.coerceIn(0, 2)
        val round = HeartSession.recall
        val cue = HeartSession.journeyCue
        val short = HeartSession.wallLesson
        wall.advance(dt, short, HeartSession.pull?.takeIf { HeartSession.handleAvailable })
        val frame = (cue as? ValveCue.Travel)?.let { FlowFrame(it, throughWall = short) }
        updateExplode(dt, level, frame)
        updateScale(dt, level)
        val seek = HeartSession.seekDegrees
        recallPose.advance(dt, round != null, seek)?.let { root.transform().quaternion = it }
        rail.update(seek?.takeIf { wall.amount == 0f && opening.neutral })
        updateBeat(dt)
        applyTransforms()
        grip.update(
            displayScale,
            HeartSession.handleAvailable && recallPose.atRest && elapsed >= GROW_SECONDS,
            wall.amount,
        )
        val focus = ExhibitFocus.at(
            short, wall.amount == 1f && recallPose.atRest && HeartSession.pull == null,
            frame?.progress, frame?.done == true,
        )
        if (HeartSession.wallFocus != focus) HeartSession.presentFocus(cue, focus)
        val leader = focus?.let { spot ->
            journeyFx.nearPoint(spot.partId, recallPose)?.let { point ->
                ExhibitLayout.leader(spot, point, displayScale, opening.lift, opening.forward)
            }
        }
        val show = ExhibitLayout.canShow(
            HeartSession.backdropEnabled, HeartSession.magnified,
            level == 0 && (short || !HeartSession.journeyActive),
            recallPose.atRest && elapsed > 0.55f, round != null,
            opening.forward - displayScale * extentAt(null, depthOnly = true),
        )
        exhibit.update(show, leader)
        updateLabels(level, focus, leader)
        journeyFx.tick(dt, cue, recallPose, frame)
        if (round != null && seek == null && !HeartSession.recallInputReady &&
            recallPose.turned && wall.amount == 0f && cue !is ValveCue.Travel) {
            HeartSession.onCleanRecallFrame(round)
            if (HeartSession.recallInputReady && HeartSession.turnMethod != null) {
                android.util.Log.i("HeartRecallTurn", "ready method=${HeartSession.turnMethod}")
            }
        }
    }

    private fun updateExplode(dt: Float, level: Int, frame: FlowFrame?) {
        // 指数趋近：开始快、结尾慢，像被轻轻拉开
        val k = 1f - exp(-dt * 4.5f)
        for (p in parts) {
            val target = p.part.explodeOffset(level)
            val shift = frame?.offset(p.part.id)
            val pulled = if (wall.amount > 0f) WallReveal.shift(p.part.id) else null
            for (i in 0..2) {
                p.baseOffset[i] += (target[i] - p.baseOffset[i]) * k
                p.offset[i] = p.baseOffset[i] +
                    (if (pulled == null) 0f else pulled[i] * wall.amount) +
                    (if (shift == null) 0f else shift[i] * frame.clearance)
            }
        }
    }

    private fun updateScale(dt: Float, level: Int) {
        val wanted = if (HeartSession.magnified) MAGNIFIED_SCALE else 1f
        val target = min(wanted, FIT_HALF_EXTENT / halfExtent[level])
        baseScale =
            if (elapsed < GROW_SECONDS) {
                // 从掌心大小“长”出来，结尾略微回弹
                target * (START_FRACTION + (1 - START_FRACTION) * easeOutBack(elapsed / GROW_SECONDS))
            } else {
                baseScale + (target - baseScale) * min(1f, dt * 4f)
            }
        val wasNeutral = opening.neutral
        opening.advance(dt, HeartSession.magnified, level,
            HeartSession.journeyActive && !HeartSession.wallLesson, HeartSession.recallActive)
        displayScale = if (opening.neutral) baseScale else
            opening.scale(baseScale, wall.fitExtent(extentAt(null)), extentAt(null, depthOnly = true))
        root.transform().apply {
            if (!opening.neutral || !wasNeutral) position = Vector3(0f, opening.lift, opening.forward)
            scaleVector = Vector3(displayScale)
        }
    }

    private fun updateBeat(dt: Float) {
        // 长到一半以后才开始跳，第一声心音和“长大”的动作衔接
        if (elapsed < GROW_SECONDS * 0.6f) return
        val speed = HeartSession.beatSpeed
        if (speed != soundSpeed) {
            if (speed > 0f) sounds.values.forEach { it.setPlaybackSpeed(speed.coerceIn(0.25f, 4f)) }
            soundSpeed = speed
        }
        if (speed <= 0f) return // 暂停：保持当前形状

        val before = cycle
        cycle = (cycle + dt * speed) % period
        // 映射到 0.8 秒的标准周期，心率不同时各阶段按比例伸缩
        val t0 = before / period * STANDARD_CYCLE
        val t = cycle / period * STANDARD_CYCLE
        if (crossed(t0, t, S1_AT)) play("s1")
        if (crossed(t0, t, S2_AT)) play("s2")
        updatePhase(t)

        // 心房：0–0.1 s 收缩再放松
        val atrial = if (t < S1_AT) sin(PI.toFloat() * t / S1_AT) else 0f
        // 心室：0.1 s 开始快速收缩，约 0.48 s 放松完；心房收缩时被充盈得略微鼓起
        val ventricular =
            if (t in S1_AT..VENTRICLE_RELAXED) sin(PI.toFloat() * (t - S1_AT) / (VENTRICLE_RELAXED - S1_AT)).pow(1.5f)
            else 0f
        val filling = if (t < S1_AT) sin(PI.toFloat() * t / S1_AT) * 0.015f else 0f
        atria?.apply {
            side = 1f - 0.07f * atrial
            up = side
        }
        ventricles?.apply {
            side = 1f + filling - 0.09f * ventricular
            up = 1f + filling * 0.5f - 0.045f * ventricular // 心尖向上收：竖直方向幅度小一些
        }
    }

    /** 位置 = 绕跳动中心缩放产生的位移 + 拆解偏移 */
    private fun applyTransforms() {
        for (p in parts) {
            val g = p.beat
            val side = g?.side ?: 1f
            val up = g?.up ?: 1f
            val pivot = g?.pivot ?: ZERO
            val t = p.node.transform()
            t.position =
                Vector3(
                    pivot[0] * (1 - side) + p.offset[0],
                    pivot[1] * (1 - up) + p.offset[1],
                    pivot[2] * (1 - side) + p.offset[2],
                )
            t.scaleVector = Vector3(side, up, side)
        }
    }

    private fun updateLabels(level: Int, focus: ExhibitFocus?, leader: ExhibitLayout.Leader?) {
        // 所有标签放在心脏最前面一层再往前一点，不会被任何零件挡住，读起来像课本上的引线标注
        var front = 0f
        for (p in parts) {
            val hi = p.part.boundsMax ?: continue
            front = max(front, hi[2] + p.offset[2] - center[2])
        }
        val short = HeartSession.wallLesson
        val labelZ = displayScale * front + LABEL_GAP + if (short) opening.forward else 0f
        for (label in labels) {
            val part = label.target.part
            val hint = HeartSession.journeyCue as? ValveCue.Hint
            val endpoint = hint?.step?.let { part.id == it.fromPartId || part.id == it.toPartId } == true
            val lessonAllows = !HeartSession.journeyActive ||
                (!HeartSession.journeyPlaying && (part.group == "valve" || endpoint))
            val show = if (short) {
                leader != null && part.id == focus?.partId
            } else {
                level >= label.minLevel && lessonAllows && !HeartSession.recallActive && recallPose.atRest && opening.neutral
            }
            if (show != label.shown) {
                label.entity.enabled = show
                label.shown = show
                label.x = Float.NaN
            }
            if (!show) continue
            if (short && leader != null) {
                // 跟随同一帧的引线，不再把四个备选标签叠在瓣口上方。
                label.entity.transform().position = Vector3(leader.captionX, leader.y, leader.z)
                continue
            }
            val o = label.target.offset
            val a = label.anchor
            label.wantX = displayScale * (a[0] + o[0] - center[0])
            label.wantY = displayScale * (a[1] + o[1] - center[1])
        }
        if (short) return
        separateLabels()
        for (label in labels) {
            if (!label.shown) continue
            if (label.x.isNaN()) {
                label.x = label.wantX
                label.y = label.wantY
            }
            label.x += (label.wantX - label.x) * 0.25f
            label.y += (label.wantY - label.y) * 0.25f
            label.entity.transform().position = Vector3(label.x, label.y, labelZ)
        }
    }

    /** 标签互相推开：两两比较，重叠了就沿重叠较少的方向各退一半（几轮就能排开十几个标签） */
    private fun separateLabels() {
        val shown = labels.filter { it.shown }
        repeat(8) {
            for (i in shown.indices) {
                for (j in i + 1 until shown.size) {
                    val a = shown[i]
                    val b = shown[j]
                    val dx = b.wantX - a.wantX
                    val dy = b.wantY - a.wantY
                    val ox = (a.width + b.width) / 2f + LABEL_MARGIN - abs(dx)
                    val oy = (a.height + b.height) / 2f + LABEL_MARGIN - abs(dy)
                    if (ox <= 0f || oy <= 0f) continue
                    if (oy < ox) {
                        val push = oy / 2f * (if (dy >= 0f) 1f else -1f)
                        a.wantY -= push
                        b.wantY += push
                    } else {
                        val push = ox / 2f * (if (dx >= 0f) 1f else -1f)
                        a.wantX -= push
                        b.wantX += push
                    }
                }
            }
        }
    }

    private fun updatePhase(t: Float) {
        val phase =
            when {
                t < S1_AT -> CardiacPhase.ATRIAL_SYSTOLE
                t < S2_AT -> CardiacPhase.VENTRICULAR_SYSTOLE
                else -> CardiacPhase.DIASTOLE
            }
        if (phase != HeartSession.phase) HeartSession.phase = phase
    }

    private fun play(id: String) {
        val player = sounds[id] ?: return
        player.seekTo(0)
        player.play()
    }

    private fun extentAt(level: Int?, depthOnly: Boolean = false): Float {
        var m = 0.01f
        for (p in parts) {
            val lo = p.part.boundsMin ?: continue
            val hi = p.part.boundsMax ?: continue
            val o = if (level == null) p.offset else p.part.explodeOffset(level)
            for (i in (if (depthOnly) 2 else 0)..2) {
                m = max(m, abs(lo[i] + o[i] - center[i]))
                m = max(m, abs(hi[i] + o[i] - center[i]))
            }
        }
        return m
    }

    fun release() {
        sounds.values.forEach { runCatching { it.close() } }
    }

    companion object {
        const val GROW_SECONDS = 1.4f
        private const val START_FRACTION = 0.08f
        private const val STANDARD_CYCLE = 0.8f
        private const val S1_AT = 0.1f
        private const val S2_AT = 0.4f
        private const val VENTRICLE_RELAXED = 0.48f
        private val ZERO = FloatArray(3)
        /** 标签离心脏最前面的距离（米） */
        private const val LABEL_GAP = 0.02f
        private const val LABEL_MARGIN = 0.006f

        private fun crossed(from: Float, to: Float, at: Float) =
            if (to >= from) at > from && at <= to else at > from || at <= to

        private fun easeOutBack(x: Float): Float {
            val c1 = 1.4f
            val c3 = c1 + 1
            val p = x.coerceIn(0f, 1f) - 1
            return 1 + c3 * p * p * p + c1 * p * p
        }
    }
}

internal fun Entity.transform(): TransformComponent =
    components.get<TransformComponent>() ?: TransformComponent().also { components.set(it) }

/** 挂在心脏根实体上，让 [HeartBeatSystem] 找到动画器 */
class HeartBeatComponent(val animator: HeartAnimator) : Component() {
    override fun clone(): Component = HeartBeatComponent(animator)
}

/** 每帧驱动场景里所有心脏的动画 */
class HeartBeatSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val dt = min(context.deltaTime, 0.1f) // 卡顿后不要一下子跳过好几拍
        for (entity in context.scene.queryEntity(query)) {
            entity.components[HeartBeatComponent::class.java]?.animator?.tick(dt)
        }
    }

    private companion object {
        val query: EntityQueryCondition = EntityQueryCondition.hasComponent(HeartBeatComponent::class.java)
    }
}
