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
import com.unfold.heart.data.ValveRecall

@Composable
internal fun ValveRecallPanel(
    state: ValveRecall.State,
    nonValve: Boolean,
    short: Boolean,
    onHint: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (short && HeartSession.turnPending) {
            Text("转动心脏，再找一次", style = PicoTheme.typography.headlineMedium)
            Text("按住心脏下方的白色圆钮，拖到最右端再松手。", style = PicoTheme.typography.bodyLargeMultiline)
            Text("只转模型，不用转头。松手前不计分。", style = PicoTheme.typography.bodyLargeMultiline,
                color = PicoTheme.colorScheme.labelSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleButton(checked = false, onCheckedChange = { HeartSession.turnOnce(state) }) { Text("一键转向") }
                ToggleButton(checked = false, onCheckedChange = { onBack() }) { Text("回到开场") }
            }
            return@Column
        }
        Text(
            text = when {
                !state.isComplete -> "换角度自测"
                state.independentPass -> "出口瓣膜 · 独立首答正确"
                state.hintRequested -> "借助提示答对 · 误选 ${state.mistakes} 次"
                else -> "无提示答对 · 误选 ${state.mistakes} 次"
            },
            style = PicoTheme.typography.headlineMedium,
        )
        Text(
            when {
                state.isComplete -> state.target.explanation
                short -> "换个角度：点出刚学过的右心室出口。"
                else -> state.target.question
            },
            style = PicoTheme.typography.bodyLargeMultiline,
        )
        if (!state.isComplete) {
            Text(
                when {
                    short && !HeartSession.recallInputReady -> "等模型停稳后再点。"
                    nonValve -> "这是其他结构。请直接点立体模型中的一道瓣膜，不计错。"
                    state.hintRequested -> "青点是起点、金点是终点。从另一个角度找出中间的门。"
                    state.mistakes > 0 -> "误选 ${state.mistakes} 次。${state.wrongFeedback ?: "再试一次。"}"
                    short -> "名字已隐藏。请直接点立体模型上的瓣膜。"
                    else -> "直接点模型上的瓣膜。系统只判断点选，不采集语音。"
                },
                style = PicoTheme.typography.bodyLargeMultiline,
                color = PicoTheme.colorScheme.labelSecondary,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!state.isComplete && !state.hintRequested && (!short || HeartSession.recallInputReady)) {
                ToggleButton(checked = false, onCheckedChange = { onHint() }) { Text("给我提示") }
            }
            if (state.isComplete) {
                ToggleButton(checked = false, onCheckedChange = { onNext() }) { Text(if (short) "再练一次" else "换一道题") }
            }
            ToggleButton(checked = false, onCheckedChange = { onBack() }) { Text(if (short) "回到开场" else "回到课程") }
        }
    }
}
