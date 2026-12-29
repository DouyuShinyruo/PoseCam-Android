package com.posecam.app.wireframe

import android.graphics.Bitmap
import android.util.LruCache
import com.posecam.app.pose.PosePoints

/**
 * 一张参考图的分析产物：边缘线稿 / 火柴人骨架 / 人像轮廓 / 关键点（姿势对齐用）。
 * 位图项都可能为 null（例如线稿无边缘时回退原图，由调用方处理）。
 */
data class RefArt(
    val wireframe: Bitmap?,
    val skeleton: Bitmap?,
    val contour: Bitmap?,
    val points: PosePoints? = null
)

/**
 * 参考图分析结果的内存 LRU 缓存。
 * 从素材库反复切换参考图时不必重跑 Canny / MediaPipe 推理；
 * 按位图字节数计量，上限 32MB，超出时自动淘汰最久未用的条目。
 */
object RefArtCache {

    private val cache = object : LruCache<String, RefArt>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: RefArt): Int {
            var bytes = 0
            value.wireframe?.let { bytes += it.byteCount }
            value.skeleton?.let { bytes += it.byteCount }
            value.contour?.let { bytes += it.byteCount }
            return bytes.coerceAtLeast(1)
        }
    }

    fun get(key: String): RefArt? = cache.get(key)

    fun put(key: String, art: RefArt) {
        cache.put(key, art)
    }
}
