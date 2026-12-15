package com.unfold.heart.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleButton
import com.unfold.heart.data.HeartSession
import com.unfold.heart.data.PartsCatalog
import com.unfold.heart.data.ValveCue
import com.unfold.heart.data.ValveJourney

/** 短练的四个等权备选收进侧卡。模型上只有一个随血流移动的短签。 */
@Composable
internal fun ShortJourneyPanel(progress: ValveJourney.Progress, catalog: PartsCatalog, travel: ValveCue.Travel?) {
    if (travel != null) {
        val focus = HeartSession.wallFocus
        Text("答对了 · 血流路径示意", style = PicoTheme.typography.headlineMedium)
        Text(focus?.explanation ?: "跟着蓝色血滴，看看它从哪里离开。", style = PicoTheme.typography.bodyLargeMultiline)
        Text("接下来换个角度，不看名字再找一次。", style = PicoTheme.typography.bodyLargeMultiline,
            color = PicoTheme.colorScheme.labelSecondary)
        return
    }
    Text(HeartSession.pull?.prompt ?: "右心室的出口", style = PicoTheme.typography.headlineMedium)
    Text(progress.current?.clue.orEmpty(), style = PicoTheme.typography.bodyLargeMultiline)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (step in ValveJourney.steps) {
            val part = catalog.partById(step.partId) ?: continue
            ToggleButton(checked = false, onCheckedChange = {
                if (HeartSession.wallLesson && HeartSession.journey === progress) HeartSession.tapPart(part.id)
            }) { Text(part.nameZh) }
        }
    }
    Text(progress.feedback ?: "直接点模型上的瓣膜，或选上面的名字。",
        style = PicoTheme.typography.bodyLargeMultiline, color = PicoTheme.colorScheme.labelSecondary)
}

@Composable
internal fun ValveJourneyPanel(progress: ValveJourney.Progress, selectedName: String?, travel: ValveCue.Travel?, restart: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (travel != null) {
            Text("血流路径示意", style = PicoTheme.typography.headlineMedium)
            Text(travel.step.explanation, style = PicoTheme.typography.bodyLargeMultiline)
            return@Column
        }
        Text(
            if (progress.isComplete) "你带一滴血走过了心脏" else "一滴血的旅程 · ${progress.completed + 1}/4",
            style = PicoTheme.typography.headlineMedium,
        )
        Text(
            if (progress.isComplete) "右心送血去肺，左心送血去全身。已找到四道门，重试 ${progress.mistakes} 次。"
            else progress.current?.clue.orEmpty(),
            style = PicoTheme.typography.bodyLargeMultiline,
        )
        Text(
            if (progress.isComplete) "换个角度，试着不看名字找出口。"
            else if (progress.cue is ValveCue.Hint) "青点是起点，金点是终点。"
            else selectedName?.let { "你选中了：$it" } ?: "点模型上的瓣膜，或点它旁边的名字。",
            style = PicoTheme.typography.bodyLargeMultiline,
            color = PicoTheme.colorScheme.labelSecondary,
        )
        progress.feedback?.let {
            Text(it, style = PicoTheme.typography.bodyLargeMultiline)
        }
        if (progress.isComplete) {
            ToggleButton(checked = false, onCheckedChange = { restart() }) { Text("再走一遍") }
        }
    }
}
