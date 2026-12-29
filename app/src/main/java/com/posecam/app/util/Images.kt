package com.posecam.app.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.posecam.app.camera.RefTransform
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

object Images {

    /** 素材库缩略图内存缓存（仅小图，避免滚动时反复解码） */
    private val thumbCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun decode(file: File, maxDim: Int = 2560, applyExif: Boolean = true): Bitmap? {
        val bitmap = decodeBytes(
            { opts -> BitmapFactory.decodeFile(file.absolutePath, opts) },
            maxDim
        ) ?: return null
        if (!applyExif) return bitmap
        return applyOrientation(bitmap, readOrientation(file))
    }

    fun decode(context: Context, uri: Uri, maxDim: Int = 2560): Bitmap? {
        val bitmap = decodeBytes(
            { opts ->
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            },
            maxDim
        ) ?: return null
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        return applyOrientation(bitmap, orientation)
    }

    fun decodeResource(context: Context, resId: Int, maxDim: Int = 1440): Bitmap? =
        decodeBytes({ opts -> BitmapFactory.decodeResource(context.resources, resId, opts) }, maxDim)

    /** 素材库缩略图：小图走内存缓存，滑回列表时不重复解码。 */
    fun decodeThumb(file: File, maxDim: Int): Bitmap? {
        val key = "${file.absolutePath}:${file.lastModified()}:$maxDim"
        thumbCache.get(key)?.let { return it }
        val bmp = decode(file, maxDim) ?: return null
        thumbCache.put(key, bmp)
        return bmp
    }

    /** 按 EXIF 方向旋转/翻转照片，保证合成与展示方向正确。 */
    fun applyExif(file: File, bitmap: Bitmap): Bitmap =
        applyOrientation(bitmap, readOrientation(file))

    private fun readOrientation(file: File): Int = try {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    } catch (e: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    /**
     * 完整支持 EXIF 的 8 种方向（含镜像翻转/转置），
     * 不只处理 90/180/270 旋转。
     */
    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: Exception) {
            bitmap
        }
    }

    /**
     * 参考图后处理：翻转 -> 顺时针旋转 90° 倍数 -> 居中裁剪到目标比例。
     * 任何一步都不需要时返回原 Bitmap 引用。
     */
    fun applyRefTransform(bitmap: Bitmap, t: RefTransform): Bitmap {
        var bmp = bitmap
        if (t.flipH || t.flipV) {
            val sx = if (t.flipH) -1f else 1f
            val sy = if (t.flipV) -1f else 1f
            val m = Matrix().apply { postScale(sx, sy) }
            bmp = try {
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            } catch (e: Exception) {
                bmp
            }
        }
        val quarters = ((t.rotationQuarters % 4) + 4) % 4
        if (quarters != 0) {
            val m = Matrix().apply { postRotate(90f * quarters) }
            bmp = try {
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            } catch (e: Exception) {
                bmp
            }
        }
        t.crop.targetAspect?.let { target ->
            bmp = cropToAspect(bmp, target)
        }
        return bmp
    }

    /** 按目标宽高比居中裁剪；比例已一致时返回原 Bitmap。 */
    fun cropToAspect(bitmap: Bitmap, targetAspect: Float): Bitmap {
        if (bitmap.width <= 0 || bitmap.height <= 0 || targetAspect <= 0f) return bitmap
        val cur = bitmap.width.toFloat() / bitmap.height.toFloat()
        if (abs(cur - targetAspect) < 0.01f) return bitmap
        val cw: Int
        val ch: Int
        if (cur > targetAspect) {
            ch = bitmap.height
            cw = (bitmap.height * targetAspect).roundToInt().coerceIn(1, bitmap.width)
        } else {
            cw = bitmap.width
            ch = (bitmap.width / targetAspect).roundToInt().coerceIn(1, bitmap.height)
        }
        val x = (bitmap.width - cw) / 2
        val y = (bitmap.height - ch) / 2
        return try {
            Bitmap.createBitmap(bitmap, x, y, cw, ch)
        } catch (e: Exception) {
            bitmap
        }
    }

    /**
     * 合成后的成片是重新编码的 JPEG，把相机原图的关键 EXIF（机型、时间、曝光参数等）复制过去；
     * 方向强制 NORMAL（像素已按 EXIF 转正）。
     */
    fun copyExifFrom(source: File, context: Context, destUri: Uri) {
        try {
            val src = ExifInterface(source.absolutePath)
            context.contentResolver.openFileDescriptor(destUri, "rw")?.use { pfd ->
                val dst = ExifInterface(pfd.fileDescriptor)
                EXIF_COPY_TAGS.forEach { tag ->
                    src.getAttribute(tag)?.let { dst.setAttribute(tag, it) }
                }
                dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                dst.setAttribute(ExifInterface.TAG_SOFTWARE, "PoseCam")
                dst.saveAttributes()
            }
        } catch (e: Exception) {
            // EXIF 复制失败不影响照片
        }
    }

    private val EXIF_COPY_TAGS = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_COLOR_SPACE,
        ExifInterface.TAG_LENS_MODEL
    )

    /** 保存到系统相册 Pictures/PoseCam，返回可分享的 content Uri。 */
    fun saveToGallery(context: Context, bitmap: Bitmap, displayName: String): Uri? {
        val resolver = context.contentResolver
        val values = galleryValues(displayName, "image/jpeg")
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val written = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } ?: false
            if (!written) throw IllegalStateException("无法写入图片")
            finishInsert(resolver, uri)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    /**
     * 把刚拍到的原始 JPEG 直接复制进相册（不重新解码/压缩/缩放）。
     * 不叠参考图时走这里，保留相机原始分辨率与 EXIF。
     */
    fun saveFileToGallery(
        context: Context,
        source: File,
        displayName: String,
        mimeType: String = "image/jpeg"
    ): Uri? {
        val resolver = context.contentResolver
        val values = galleryValues(displayName, mimeType)
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("无法写入图片")
            finishInsert(resolver, uri)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    private fun galleryValues(displayName: String, mimeType: String): ContentValues =
        ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PoseCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, legacyOutputPath(displayName))
            }
        }

    private fun finishInsert(resolver: android.content.ContentResolver, uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, values, null, null)
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyOutputPath(displayName: String): String {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "PoseCam"
        )
        if (!dir.exists()) dir.mkdirs()
        return File(dir, displayName).absolutePath
    }

    private inline fun decodeBytes(
        decoder: (BitmapFactory.Options?) -> Bitmap?,
        maxDim: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        decoder(bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return decoder(opts)
    }
}
