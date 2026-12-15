package com.unfold.heart.stage

import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.dsl.registerSystem
import com.pico.spatial.ui.foundation.dsl.unregisterSystem
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.unfold.heart.NARRATION_WINDOW_ID
import com.unfold.heart.data.HeartSession
import com.unfold.heart.ui.PartLabelChip
import com.unfold.heart.data.Part
import com.unfold.heart.data.PartsCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "HeartVolume"

/** 一个零件在场景里对应的实体：节点本身 + 它下面所有带网格的实体 */
private class PartEntities(val node: Entity, val models: List<Entity>)

/**
 * 心脏主窗口（立体窗口）的内容：心脏从掌心大小“长”出来，放大显示并按心动周期跳动，
 * 心音从瓣膜的位置发出（空间音频）；动画由 [HeartBeatSystem] 每帧驱动。
 * 点击零件 → 写入 [HeartSession.selectedPartId] → 高亮 + 讲解窗口显示名字。
 */
@Composable
fun HeartVolume() {
    val context = LocalContext.current
    val catalog = remember { HeartSession.catalog(context) }
    val partEntities = remember { mutableMapOf<String, PartEntities>() }
    val grip = remember { WallGrip() }
    val rail = remember { RecallRail() }
    val highlighter = remember { PartHighlighter() }
    val navigator = LocalSpatialNavigator.current
    val animatorHolder = remember { arrayOfNulls<HeartAnimator>(1) }

    DisposableEffect(Unit) {
        registerSystem<HeartBeatSystem>()
        onDispose {
            unregisterSystem<HeartBeatSystem>()
            animatorHolder[0]?.release()
            rail.dispose()
            grip.dispose()
            highlighter.release()
        }
    }

    // 多窗口：打开主窗口时同时打开讲解窗口
    LaunchedEffect(Unit) { navigator.openWindowContainer(NARRATION_WINDOW_ID) }

    // 在 Composable 里读取，选中变化时触发 SpatialView 的 update
    val selectedId = HeartSession.highlightedPartId

    SpatialView(
        modifier =
            Modifier.fillMaxSize().pointerInput(grip) {
                try {
                    detectSpatialDragGesture(
                        context = context,
                        targetedToEntity = TargetEntity.any { grip.owns(it) },
                        onDragStart = { _, _ -> grip.begin() },
                        onDragEnd = { grip.finish(cancel = false) },
                        onDragCancel = { grip.finish(cancel = true) },
                        onDrag = { grip.move(it.dragAmount) },
                    )
                } finally {
                    grip.finish(cancel = true)
                }
            }.pointerInput(rail) {
                try {
                    detectSpatialDragGesture(
                        context = context,
                        targetedToEntity = TargetEntity.any { rail.accepts(it) },
                        onDragStart = { _, _ -> rail.begin() },
                        onDragEnd = { rail.finish(cancel = false) },
                        onDragCancel = { rail.finish(cancel = true) },
                        onDrag = { rail.move(it.dragAmount) },
                    )
                } finally {
                    rail.finish(cancel = true)
                }
            }.pointerInput(catalog) {
                detectSpatialTapGesture(context = context, targetedToEntity = null) { tap ->
                    if (grip.blocksTap() || rail.blocksTap() || rail.owns(tap.targetEntity)) return@detectSpatialTapGesture
                    if (grip.owns(tap.targetEntity)) {
                        grip.tap()
                        return@detectSpatialTapGesture
                    }
                    val part = tap.targetEntity?.let { findPart(it, catalog) }
                    Log.i(TAG, "tap entity=${tap.targetEntity?.getName()} part=${part?.id}")
                    part?.let { HeartSession.tapPart(it.id, fromModel = true) }
                }
            },
        attachments = {
            // 每个要显示名字的零件一个小标签；拆开后由动画器摆到零件旁边
            for (part in catalog.parts.filter { it.label }) {
                AttachmentPanel(id = part.id) { PartLabelChip(part) }
            }
        },
        initial = { content, attachments ->
            val heart =
                runCatching {
                        withContext(Dispatchers.IO) {
                            Entity.load(uriString = "asset://${catalog.modelFile}")
                        }
                    }
                    .getOrElse {
                        Log.e(TAG, "load ${catalog.modelFile} failed", it)
                        HeartSession.modelStatus = "心脏模型加载失败：${it.message}"
                        return@SpatialView
                    }

            // 模型单位是米、按真实大小；把包围盒中心移到窗口原点
            val c = catalog.modelCenter
            heart.transform().position = Vector3(-c[0], -c[1], -c[2])

            val root = Entity().apply { setName("heart_root") }
            root.transform().scaleVector = Vector3(0f) // 第一帧前先藏起来，由动画“长”出来
            root.addChild(heart)
            content.addEntity(root)

            var found = 0
            for (part in catalog.parts) {
                val node = heart.findEntity(part.node)
                if (node == null) {
                    Log.w(TAG, "node not found: ${part.node}")
                    continue
                }
                val models = collectModels(node)
                models.forEach(::makeTappable)
                partEntities[part.id] = PartEntities(node, models)
                found++
            }
            Log.i(TAG, "heart loaded, parts=$found/${catalog.parts.size}")

            val atria = beatGroup("atrium", catalog)
            val ventricles = beatGroup("ventricle", catalog)
            val animated =
                catalog.parts.mapNotNull { part ->
                    val e = partEntities[part.id] ?: return@mapNotNull null
                    val group =
                        when (part.beat) {
                            "atrium" -> atria
                            "ventricle" -> ventricles
                            else -> null
                        }
                    AnimatedPart(part, e.node, group)
                }
            val labels =
                animated.mapNotNull { a ->
                    val panel = attachments.entity(a.part.id) ?: return@mapNotNull null
                    // 标签不挂在心脏下面：心脏缩放时字的大小不变
                    content.addEntity(panel)
                    panel.enabled = false
                    PartLabel(panel, a, labelAnchor(a.part), labelLevel(a.part))
                }
            Log.i(TAG, "labels=${labels.size}")

            grip.attach(content, root)
            // 即使特定设备不支持轨道实体，也保留侧卡「一键转向」。
            runCatching { rail.attach(content) }.onFailure { Log.w(TAG, "turn rail unavailable", it) }
            val animator =
                HeartAnimator(
                    grip = grip,
                    rail = rail,
                    exhibit = HeartExhibit(content),
                    root = root,
                    center = catalog.modelCenter,
                    parts = animated,
                    atria = atria,
                    ventricles = ventricles,
                    labels = labels,
                    bpm = catalog.beat.bpm,
                    sounds = attachHeartSounds(heart, catalog),
                    journeyFx = ValveJourneyFx(root, c, animated),
                )
            animatorHolder[0] = animator
            root.components.set(HeartBeatComponent(animator))
            HeartSession.modelStatus = "点击心脏上的任意零件"
        },
        update = { _, _ ->
            val target = selectedId?.let { partEntities[it] }
            if (target == null) highlighter.clear() else highlighter.highlight(target.models)
        },
    )
}

/** 同一跳动分组的零件，绕它们合起来的包围盒中心缩放 */
private fun beatGroup(beat: String, catalog: PartsCatalog): BeatGroup? {
    val parts = catalog.parts.filter { it.beat == beat }
    val los = parts.mapNotNull { it.boundsMin }
    val his = parts.mapNotNull { it.boundsMax }
    if (los.isEmpty() || his.isEmpty()) return null
    return BeatGroup(FloatArray(3) { i -> (los.minOf { it[i] } + his.maxOf { it[i] }) / 2f })
}

/** 心腔、瓣膜、大血管在“四个腔”这一档就标出名字；其余零件拆到“全部零件”才标 */
private fun labelLevel(part: Part) = if (part.group in setOf("chamber", "valve", "vessel")) 1 else 2

/** 标签放在零件朝外的一侧（沿全部拆开时的方向推出去一点），不被零件本身挡住 */
private fun labelAnchor(part: Part): FloatArray {
    val c = part.center ?: return FloatArray(3)
    val lo = part.boundsMin!!
    val hi = part.boundsMax!!
    val radius = (0..2).maxOf { (hi[it] - lo[it]) / 2f } * 0.6f
    val d = part.explodeOffset(2)
    val len = kotlin.math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
    val dir = if (len > 1e-4f) FloatArray(3) { d[it] / len } else floatArrayOf(0f, 1f, 0f)
    val anchor = FloatArray(3) { c[it] + dir[it] * radius }
    // 血管标在上部（主动脉弓、肺动脉干的根部），不要标在包围盒中间（主动脉的包围盒中心在降主动脉旁边）
    if (part.group == "vessel") anchor[1] = hi[1] - (hi[1] - lo[1]) * 0.2f
    return anchor
}

/**
 * 每种心音建一个发声实体，放在发出这种声音的瓣膜中间
 * （第一心音：二尖瓣和三尖瓣之间；第二心音：主动脉瓣和肺动脉瓣之间）。
 * 实体挂在心脏下面，放大、移动窗口时声源跟着走。
 */
private fun attachHeartSounds(heart: Entity, catalog: PartsCatalog): Map<String, AudioPlayerController> {
    val players = mutableMapOf<String, AudioPlayerController>()
    for ((soundId, path) in catalog.beat.sounds) {
        val sources = catalog.parts.filter { it.sound == soundId }.mapNotNull { it.center }
        if (sources.isEmpty()) continue
        val at = FloatArray(3) { i -> sources.map { it[i] }.average().toFloat() }
        runCatching {
                val emitter = Entity().apply { setName("sound_$soundId") }
                emitter.transform().position = Vector3(at[0], at[1], at[2])
                emitter.components.set(ObjectAudioComponent(volume = 1f, reverbVolume = 0.3f))
                heart.addChild(emitter)
                val resource = AudioResource.load("heart_$soundId", "asset://$path", LoadType.FROM_ASSETS)
                players[soundId] = emitter.prepareAudio(resource)
            }
            .onFailure { Log.e(TAG, "heart sound $soundId failed", it) }
    }
    Log.i(TAG, "heart sounds ready: ${players.keys}")
    return players
}

/** 从被点中的实体往上找，直到找到 parts.json 里登记的节点 */
private fun findPart(entity: Entity, catalog: PartsCatalog) =
    generateSequence(entity) { it.getParent() }.firstNotNullOfOrNull {
        catalog.partForNode(it.getName())
    }

private fun collectModels(entity: Entity): List<Entity> {
    val result = mutableListOf<Entity>()
    fun walk(e: Entity) {
        if (e.components.get<ModelComponent>() != null) result += e
        e.getChildren().forEach(::walk)
    }
    walk(entity)
    return result
}

/** 用网格本身做碰撞体（精确点选），并加上可交互和悬停效果 */
private fun makeTappable(entity: Entity) {
    val mesh = entity.components.get<ModelComponent>()?.mesh ?: return
    entity.components.set(
        CollisionComponent(listOf(ShapeResource.createStaticMesh(mesh)), PhysicsMaterialResource())
    )
    entity.components.set(InteractableComponent())
    entity.components.set(HoverEffectComponent())
}
