package com.posecam.app.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class RefMode(val label: String) {
    ORIGINAL("原图"),
    WIREFRAME("线框")
}

/** 一次拍摄开始时的叠加层状态快照（不可变，可安全带到后台线程） */
data class OverlaySnapshot(
    val offsetX: Float,
    val offsetY: Float,
    val scale: Float,
    val rotation: Float,
    val alpha: Float,
    val visible: Boolean
)

/**
 * 参考图叠加层的状态：位置 / 缩放 / 旋转 / 透明度 / 显示模式 / 锁定 / 长按临时隐藏。
 * 全部使用 Compose 快照状态，拍摄合成时先在主线程拍快照再交给后台线程，
 * 保证所见即所得且不跨线程读取快照状态。
 */
class OverlayState {
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var scale by mutableFloatStateOf(1f)
    var rotation by mutableFloatStateOf(0f)
    var alpha by mutableFloatStateOf(0.7f)
    var visible by mutableStateOf(true)
    var mode by mutableStateOf(RefMode.ORIGINAL)
    /** 锁定位置：不再响应拖拽/缩放/旋转/点按，防误触 */
    var locked by mutableStateOf(false)
    /** 长按取景器里的参考图时临时隐藏，松手恢复（仅预览用，不影响成片） */
    var peeking by mutableStateOf(false)

    fun snapshot(): OverlaySnapshot = OverlaySnapshot(
        offsetX = offsetX,
        offsetY = offsetY,
        scale = scale,
        rotation = rotation,
        alpha = alpha,
        visible = visible
    )

    fun reset() {
        offsetX = 0f
        offsetY = 0f
        scale = 1f
        rotation = 0f
        visible = true
        peeking = false
    }

    fun toggleMode() {
        mode = if (mode == RefMode.ORIGINAL) RefMode.WIREFRAME else RefMode.ORIGINAL
    }
}
