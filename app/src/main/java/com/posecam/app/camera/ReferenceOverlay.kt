package com.posecam.app.camera

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 当前模式下应展示的参考图：
 * 原图 -> 原图；线框 -> 人像轮廓+骨架（自动优先）> 纯骨架 > 边缘线稿 > 回退原图。
 * 展示、合成、对比图共用同一套选择规则。
 */
fun resolveReferenceBitmap(
    mode: RefMode,
    original: ImageBitmap?,
    wireframe: ImageBitmap?,
    skeleton: ImageBitmap?,
    contour: ImageBitmap?
): ImageBitmap? {
    if (original == null) return null
    if (mode != RefMode.WIREFRAME) return original
    return contour ?: skeleton ?: wireframe ?: original
}

/**
 * 参考图叠加层：
 * - 单指拖拽 / 双指缩放旋转（自由变换）
 * - 单指轻点：切换 原图 <-> 线框 模式
 * - 双击：复位
 * - 长按（450ms）：临时隐藏参考图，松手恢复，便于对比构图
 * - overlay.locked = true 时不接管任何手势
 * - 透明度、显示隐藏由 OverlayState 控制
 */
@Composable
fun ReferenceOverlay(
    overlay: OverlayState,
    original: ImageBitmap,
    wireframe: ImageBitmap?,
    skeleton: ImageBitmap? = null,
    contour: ImageBitmap? = null,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bitmap = resolveReferenceBitmap(
        overlay.mode, original, wireframe, skeleton, contour
    ) ?: original

    // 参考图隐藏或锁定时不接管手势，点按取景器不会误触模式切换
    val gestureModifier = if (overlay.visible && !overlay.locked) {
        Modifier
            .pointerInput(Unit) {
                coroutineScope {
                var lastTapAt = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startTime = down.uptimeMillis
                    var moved = false
                    var multiTouch = false
                    var peeked = false
                    var endTime = startTime

                    // 长按计时：450ms 没移动/没多指 -> 临时隐藏参考图
                    val peekJob = launch {
                        delay(450)
                        if (!moved && !multiTouch) {
                            peeked = true
                            overlay.peeking = true
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            if (event.changes.size > 1) multiTouch = true

                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val rotation = event.calculateRotation()

                            if (abs(pan.x) > 3f || abs(pan.y) > 3f || zoom != 1f || rotation != 0f) {
                                moved = true
                            }
                            if (moved || multiTouch) {
                                peekJob.cancel()
                                if (peeked) {
                                    peeked = false
                                    overlay.peeking = false
                                }
                            }

                            // 长按预览期间不移动参考图
                            if (!peeked) {
                                overlay.offsetX = (overlay.offsetX + pan.x)
                                    .coerceIn(-size.width * 0.95f, size.width * 0.95f)
                                overlay.offsetY = (overlay.offsetY + pan.y)
                                    .coerceIn(-size.height * 0.95f, size.height * 0.95f)
                                overlay.scale = (overlay.scale * zoom).coerceIn(0.15f, 10f)
                                overlay.rotation += rotation
                            }

                            event.changes.forEach { change ->
                                if (change.pressed &&
                                    (change.positionChange().x != 0f || change.positionChange().y != 0f)
                                ) {
                                    change.consume()
                                }
                                if (!change.pressed) endTime = maxOf(endTime, change.uptimeMillis)
                            }

                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        peekJob.cancel()
                        if (peeked || overlay.peeking) overlay.peeking = false
                    }

                    val duration = endTime - startTime
                    if (!moved && !multiTouch && !peeked && duration in 0..350) {
                        if (down.uptimeMillis - lastTapAt < 300L) {
                            // 双击：复位（模式切换两次回到原状态）
                            onTap()
                            overlay.reset()
                        } else {
                            onTap()
                        }
                        lastTapAt = down.uptimeMillis
                    }
                }
                }
            }
    } else {
        Modifier
    }

    Box(
        modifier
            .fillMaxSize()
            .then(gestureModifier)
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = "参考图（点击切换线框）",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = overlay.offsetX
                    translationY = overlay.offsetY
                    scaleX = overlay.scale
                    scaleY = overlay.scale
                    rotationZ = overlay.rotation
                    alpha = if (overlay.visible && !overlay.peeking) overlay.alpha else 0f
                    transformOrigin = TransformOrigin.Center
                }
        )
    }
}
