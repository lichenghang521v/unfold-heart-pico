package com.unfold.heart.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.unfold.heart.data.HeartSession
import com.unfold.heart.data.Part

private val ChipShape = RoundedCornerShape(14.dp)
private val ChipColor = Color(0xD91C1C1E)
private val ChipSelected = Color(0xF2FFD98C)

/** 拆开后飘在零件旁边的名字标签；点它和点零件一样，选中并在讲解窗口显示讲解。 */
@Composable
fun PartLabelChip(part: Part) {
    if (HeartSession.recallActive) return
    if (HeartSession.wallLesson) {
        val focus = HeartSession.wallFocus ?: return
        if (part.id != focus.partId) return
        // 紧贴结构的短签只是展示，不抢模型射线。短练可点击答案在侧卡上。
        Text(
            text = "${focus.number}  ${part.nameZh}",
            style = PicoTheme.typography.headlineMedium,
            color = Color(0xFFDDFFF7),
            modifier = Modifier.background(Color(0xF0122831), ChipShape)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        )
        return
    }
    if (HeartSession.journeyPlaying) return
    val selected = HeartSession.highlightedPartId == part.id
    Column(
        modifier =
            Modifier.background(if (selected) ChipSelected else ChipColor, ChipShape)
                .clickable { HeartSession.tapPart(part.id) }
                .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(
            text = part.nameZh,
            style = PicoTheme.typography.headlineMedium,
            color = if (selected) Color.Black else Color.White,
        )
        Text(
            text = part.nameEn,
            style = PicoTheme.typography.bodyMedium,
            color = if (selected) Color(0xCC000000) else Color(0xB3FFFFFF),
        )
    }
}
