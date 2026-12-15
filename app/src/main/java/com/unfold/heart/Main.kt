package com.unfold.heart

import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Placement
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import com.unfold.heart.ui.GUIDE_HEIGHT
import com.unfold.heart.stage.HeartVolume
import com.unfold.heart.ui.NarrationWindow

/** 心脏主窗口的 id，和 AndroidManifest.xml 里的 pico.spatial.windowcontainer.id 一致 */
const val HEART_WINDOW_ID = "HeartVolume"

/** 讲解窗口（平面） */
const val NARRATION_WINDOW_ID = "Narration"

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // 主窗口：立体窗口，属性在 AndroidManifest.xml 里声明（0.8 m 立方体、固定世界尺度）
        DefaultWindowContainer { PicoTheme { HeartVolume() } }

        // 讲解窗口：平面窗口，打开时放在心脏左侧
        WindowContainer(
            id = NARRATION_WINDOW_ID,
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 640.dp, height = GUIDE_HEIGHT),
            resizeType = ContainerResizeType.ContentSize,
            placement = {
                containers.firstOrNull { it.id == HEART_WINDOW_ID }?.let { Placement.left(it) }
                    ?: Placement.none()
            },
        ) {
            PicoTheme { NarrationWindow() }
        }
    }
