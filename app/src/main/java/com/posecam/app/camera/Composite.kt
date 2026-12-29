package com.posecam.app.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt

/**
 * 把参考图按取景器里的实时状态合成到拍摄照片上。
 *
 * 坐标换算见 [CompositeGeometry]：取景器容器与照片宽高比可能不同
 * （容器高度由剩余空间决定、相机也可能回退到 16:9），统一按 FILL_CENTER 换算是安全的。
 */
object Composite {

    fun draw(
        photo: Bitmap,
        reference: Bitmap,
        overlay: OverlaySnapshot,
        previewWidthPx: Float,
        previewHeightPx: Float,
        mirror: Boolean = false,
        watermark: String? = null
    ): Bitmap {
        val out = photo.copy(Bitmap.Config.ARGB_8888, true)
        if (!overlay.visible || overlay.alpha <= 0.02f) return out
        if (previewWidthPx <= 0f || previewHeightPx <= 0f) return out
        if (reference.width <= 0 || reference.height <= 0) return out

        val geo = CompositeGeometry.layout(
            photoW = out.width.toFloat(),
            photoH = out.height.toFloat(),
            containerW = previewWidthPx,
            containerH = previewHeightPx,
            refW = reference.width.toFloat(),
            refH = reference.height.toFloat(),
            offsetX = overlay.offsetX,
            offsetY = overlay.offsetY,
            rotation = overlay.rotation,
            mirror = mirror
        )

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.alpha = (overlay.alpha.coerceIn(0f, 1f) * 255f).roundToInt()

        val canvas = Canvas(out)
        canvas.save()
        canvas.translate(geo.centerX, geo.centerY)
        canvas.rotate(geo.rotation)
        canvas.scale(overlay.scale, overlay.scale)
        canvas.drawBitmap(
            reference,
            null,
            RectF(-geo.drawW / 2f, -geo.drawH / 2f, geo.drawW / 2f, geo.drawH / 2f),
            paint
        )
        canvas.restore()

        if (!watermark.isNullOrBlank()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCCFFFFFF.toInt()
                textSize = out.height * 0.022f
                textAlign = Paint.Align.RIGHT
                setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
            }
            val margin = out.height * 0.025f
            canvas.drawText(
                watermark,
                out.width - margin,
                out.height - margin,
                textPaint
            )
        }
        return out
    }
}
