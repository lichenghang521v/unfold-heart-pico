package com.unfold.heart.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Divider
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleButton
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.unfold.heart.data.EXPLODE_LEVELS
import com.unfold.heart.data.HeartSession
import com.unfold.heart.data.ValveCue
import com.unfold.heart.data.ValveRecall
import kotlinx.coroutines.delay

internal val GUIDE_HEIGHT = 248.dp
private val SPEEDS = listOf(1f to "正常", 0.5f to "0.5×", 0.25f to "0.25×", 0f to "暂停")

/** 讲解窗口（平面窗口）：心跳阶段、速度与大小控制、当前选中零件。 */
@Composable
fun WindowContainerScope.NarrationWindow() {
    val context = LocalContext.current
    val catalog = remember { HeartSession.catalog(context) }
    val part = HeartSession.selectedPartId?.let { catalog.partById(it) }
    val expanded = HeartSession.controlsExpanded
    val progress = HeartSession.journey
    val lessonOpen = progress != null
    val recall = HeartSession.recall
    val travel = (HeartSession.journeyCue as? ValveCue.Travel)?.takeIf { it.guided }

    LaunchedEffect(travel?.started) {
        if (travel != null) {
            while (true) {
                val wait = travel.remainingMillis()
                if (wait == 0L) break
                delay(wait)
            }
            HeartSession.finishTravel(travel)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            HeartSession.controlsExpanded = false
            HeartSession.exitJourney()
        }
    }

    // 收起时真的缩短平面窗口，不在一块空白大面板的顶部放几行文字。
    val compact = !lessonOpen && !expanded && part == null
    val height = when {
        compact -> GUIDE_HEIGHT
        progress?.short == true -> if (recall == null) 396.dp else 368.dp
        else -> 1080.dp
    }
    val panel = Modifier.windowConstraints(width = 640.dp, height = height).fillMaxSize()
    if (compact) {
        Column(
            modifier = panel.padding(horizontal = 32.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (HeartSession.handleAvailable) "拆开学 · 青色箭头向左下拉，变成勾就松手"
                else "拆开学 · 心脏",
                style = PicoTheme.typography.titleMedium, color = PicoTheme.colorScheme.labelSecondary,
            )
            Text(
                if (HeartSession.modelStatus.startsWith("心脏模型加载失败")) "模型未能载入，请展开查看。"
                else HeartSession.pull?.prompt ?: "拉开右心室，找出口",
                style = PicoTheme.typography.headlineMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleButton(checked = true, onCheckedChange = { HeartSession.startJourney(short = true) }) { Text("拆开找出口") }
                ToggleButton(checked = false, onCheckedChange = { HeartSession.startJourney() }) { Text("一滴血的旅程") }
                ToggleButton(checked = false, onCheckedChange = { HeartSession.controlsExpanded = true }) { Text("展开控制") }
                ToggleButton(checked = false, onCheckedChange = { HeartSession.magnified = !HeartSession.magnified }) {
                    Text(if (HeartSession.magnified) "真实大小" else "放大看")
                }
            }
            Text("模型：${catalog.attribution}", style = PicoTheme.typography.bodyTiny,
                color = PicoTheme.colorScheme.labelTertiary)
        }
        return
    }

    if (progress?.short == true) {
        Column(
            modifier = panel.padding(horizontal = 32.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (recall != null) {
                ValveRecallPanel(
                    state = recall,
                    nonValve = HeartSession.recallNonValve,
                    short = true,
                    onHint = HeartSession::hintRecall,
                    onNext = { HeartSession.startJourney(short = true) },
                    onBack = HeartSession::backFromRecall,
                )
            } else {
                ShortJourneyPanel(progress, catalog, travel)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleButton(checked = false, onCheckedChange = { HeartSession.exitJourney() }) { Text("合上并返回") }
                    ToggleButton(checked = false, onCheckedChange = { HeartSession.startJourney() }) { Text("一滴血的旅程") }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text("模型：${catalog.attribution}", style = PicoTheme.typography.bodyTiny,
                color = PicoTheme.colorScheme.labelTertiary)
        }
        return
    }

    Column(
        modifier = panel.padding(40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "拆开学", style = PicoTheme.typography.displaySmall)
        Text(
            text = "心脏 · 第一课",
            style = PicoTheme.typography.titleMedium,
            color = PicoTheme.colorScheme.labelSecondary,
        )
        Divider()

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleButton(checked = !lessonOpen, onCheckedChange = {
                if (lessonOpen) HeartSession.exitJourney()
            }) { Text("自由观察") }
            ToggleButton(checked = lessonOpen, onCheckedChange = {
                if (!lessonOpen) HeartSession.startJourney()
            }) { Text("一滴血的旅程") }
            if (!lessonOpen) {
                ToggleButton(checked = false, onCheckedChange = {
                    HeartSession.selectedPartId = null
                    HeartSession.controlsExpanded = false
                }) { Text("收起控制") }
            }
        }
        Divider()
        if (!lessonOpen) {
            BeatSection()
            Divider()
            ExplodeSection()
            Divider()
        }

        val assessment = recall
        if (assessment != null) {
            ValveRecallPanel(
                state = assessment,
                nonValve = HeartSession.recallNonValve,
                onHint = HeartSession::hintRecall,
                short = false,
                onNext = { HeartSession.enterRecall(ValveRecall.start(1 - assessment.target.ordinal)) },
                onBack = HeartSession::backFromRecall,
            )
        } else if (progress != null) {
            ValveJourneyPanel(progress, part?.nameZh, travel) { HeartSession.startJourney() }
            if (progress.isComplete && travel == null) {
                ToggleButton(checked = false, onCheckedChange = { HeartSession.enterRecall(ValveRecall.start()) }) {
                    Text("换角度自测")
                }
            }
        } else if (part == null) {
            Text(text = "未选中零件", style = PicoTheme.typography.headlineMedium)
            Text(
                text = HeartSession.modelStatus,
                style = PicoTheme.typography.bodyLargeMultiline,
                color = PicoTheme.colorScheme.labelSecondary,
            )
        } else {
            Text(text = part.nameZh, style = PicoTheme.typography.displayMedium)
            Text(
                text = part.nameEn,
                style = PicoTheme.typography.titleMedium,
                color = PicoTheme.colorScheme.labelSecondary,
            )
            part.summaryZh?.let {
                Text(text = it, style = PicoTheme.typography.bodyLargeMultiline)
            }
        }

        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "模型：${catalog.attribution}",
            style = PicoTheme.typography.bodyTiny,
            color = PicoTheme.colorScheme.labelTertiary,
        )
    }
}

/** 心跳：当前阶段 + 速度 + 大小。阶段文字跟着跳动实时变化，慢放时能看清“咚”“哒”对应哪组瓣膜。 */
@Composable
private fun BeatSection() {
    val speed = HeartSession.beatSpeed
    val phase = HeartSession.phase
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = if (speed == 0f) "已暂停 · ${phase.title}" else phase.title,
            style = PicoTheme.typography.headlineMedium,
        )
        Text(
            text = phase.detail,
            style = PicoTheme.typography.bodyLargeMultiline,
            color = PicoTheme.colorScheme.labelSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((value, label) in SPEEDS) {
                ToggleButton(
                    checked = speed == value,
                    onCheckedChange = { HeartSession.beatSpeed = value },
                ) {
                    Text(label)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleButton(
                checked = HeartSession.magnified,
                onCheckedChange = { HeartSession.magnified = true },
            ) {
                Text("放大看")
            }
            ToggleButton(
                checked = !HeartSession.magnified,
                onCheckedChange = { HeartSession.magnified = false },
            ) {
                Text("真实大小")
            }
            ToggleButton(
                checked = HeartSession.backdropEnabled,
                onCheckedChange = { HeartSession.backdropEnabled = it },
            ) { Text("展品背衬") }
        }
    }
}

/** 拆解：三档。拆开“四个腔”后，原来藏在里面的瓣膜就露出来，可以点了。 */
@Composable
private fun ExplodeSection() {
    val level = HeartSession.explodeLevel
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = "拆开看", style = PicoTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EXPLODE_LEVELS.forEachIndexed { i, label ->
                ToggleButton(checked = level == i, onCheckedChange = { HeartSession.explodeLevel = i }) {
                    Text(label)
                }
            }
        }
        Text(
            text =
                when (level) {
                    0 -> "完整的心脏。拆开以后能看到藏在里面的瓣膜。"
                    1 -> "四个腔分开了，留在中间的是四个瓣膜和室间隔。点一下任意零件或名字看讲解。"
                    else -> "所有零件都拆开了：冠状血管从心脏表面剥下来，瓣膜和乳头肌也各自分开。"
                },
            style = PicoTheme.typography.bodyLargeMultiline,
            color = PicoTheme.colorScheme.labelSecondary,
        )
    }
}
