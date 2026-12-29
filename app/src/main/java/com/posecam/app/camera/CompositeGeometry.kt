package com.posecam.app.camera

import kotlin.math.max
import kotlin.math.min

/**
 * 取景器叠加层坐标 -> 成片像素坐标的换算（纯数学，无 Android 依赖，可单测）。
 *
 * PreviewView 使用 FILL_CENTER：预览按 max(容器宽/照片宽, 容器高/照片高) 等比放大铺满容器，
 * 多出的部分被裁剪。因此取景器里的 1px 位移对应成片里的 1/cover px，
 * 参考图尺寸也按同一个 cover 缩放，宽高比不会被拉伸。
 */
object CompositeGeometry {

    data class Layout(
        val centerX: Float,
        val centerY: Float,
        val drawW: Float,
        val drawH: Float,
        val rotation: Float
    )

    fun layout(
        photoW: Float,
        photoH: Float,
        containerW: Float,
        containerH: Float,
        refW: Float,
        refH: Float,
        offsetX: Float,
        offsetY: Float,
        rotation: Float,
        mirror: Boolean
    ): Layout {
        // 照片像素 -> 取景器容器像素（FILL_CENTER）
        val cover = max(containerW / photoW, containerH / photoH)
        // 参考图在取景器内 ContentScale.Fit 时的基准尺寸（容器像素）
        val fit = min(containerW / refW, containerH / refH)
        // 前置摄像头预览是镜像的，成片不镜像：横向位移与旋转需要取反
        val dir = if (mirror) -1f else 1f
        return Layout(
            centerX = photoW / 2f + offsetX / cover * dir,
            centerY = photoH / 2f + offsetY / cover,
            drawW = refW * fit / cover,
            drawH = refH * fit / cover,
            rotation = rotation * dir
        )
    }
}
