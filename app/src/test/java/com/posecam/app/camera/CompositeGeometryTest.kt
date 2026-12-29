package com.posecam.app.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class CompositeGeometryTest {

    @Test
    fun sameAspectRatio_mapsBySimpleScale() {
        // 照片 3000x4000 (3:4)，取景器 750x1000 (3:4)：cover = 0.25
        val geo = CompositeGeometry.layout(
            photoW = 3000f, photoH = 4000f,
            containerW = 750f, containerH = 1000f,
            refW = 1500f, refH = 2000f,
            offsetX = 100f, offsetY = -50f, rotation = 0f, mirror = false
        )
        assertEquals(1500f + 100f / 0.25f, geo.centerX, 0.01f)
        assertEquals(2000f + (-50f) / 0.25f, geo.centerY, 0.01f)
        // 参考图 Fit 后在取景器里 750x1000，换算到成片应为 3000x4000
        assertEquals(3000f, geo.drawW, 0.01f)
        assertEquals(4000f, geo.drawH, 0.01f)
    }

    @Test
    fun tallerContainer_usesFillCenterAndKeepsAspectRatio() {
        // 取景器容器比 3:4 更窄长时，预览 FILL_CENTER 会裁掉照片左右两侧
        val containerW = 381f
        val containerH = 590f
        val photoW = 3000f
        val photoH = 4000f
        val geo = CompositeGeometry.layout(
            photoW = photoW, photoH = photoH,
            containerW = containerW, containerH = containerH,
            refW = 1500f, refH = 2000f,
            offsetX = 100f, offsetY = 40f, rotation = 0f, mirror = false
        )
        val cover = 590f / 4000f // max(381/3000, 590/4000)
        assertEquals(photoW / 2f + 100f / cover, geo.centerX, 0.01f)
        assertEquals(photoH / 2f + 40f / cover, geo.centerY, 0.01f)
        // 参考图宽高比保持 3:4，不被横向拉伸
        assertEquals(1500f / 2000f, geo.drawW / geo.drawH, 0.0001f)
        // 容器比 3:4 更窄，参考图按宽度 Fit：381x508（容器像素），再按 1/cover 换算到成片
        assertEquals(381f, geo.drawW * cover, 0.05f)
        assertEquals(508f, geo.drawH * cover, 0.05f)
    }

    @Test
    fun mirroredFrontCamera_flipsOffsetAndRotation() {
        val normal = CompositeGeometry.layout(
            photoW = 3000f, photoH = 4000f,
            containerW = 750f, containerH = 1000f,
            refW = 1500f, refH = 2000f,
            offsetX = 120f, offsetY = 30f, rotation = 15f, mirror = false
        )
        val mirrored = CompositeGeometry.layout(
            photoW = 3000f, photoH = 4000f,
            containerW = 750f, containerH = 1000f,
            refW = 1500f, refH = 2000f,
            offsetX = 120f, offsetY = 30f, rotation = 15f, mirror = true
        )
        assertEquals(3000f - normal.centerX, mirrored.centerX, 0.01f)
        assertEquals(normal.centerY, mirrored.centerY, 0.01f)
        assertEquals(-normal.rotation, mirrored.rotation, 0.01f)
        assertEquals(normal.drawW, mirrored.drawW, 0.01f)
        assertEquals(normal.drawH, mirrored.drawH, 0.01f)
    }

    @Test
    fun landscapeReference_isFittedConsistently() {
        // 4:3 横图参考放进 3:4 竖取景器：按宽度 Fit，上下留白
        val geo = CompositeGeometry.layout(
            photoW = 3000f, photoH = 4000f,
            containerW = 750f, containerH = 1000f,
            refW = 1600f, refH = 1200f,
            offsetX = 0f, offsetY = 0f, rotation = 0f, mirror = false
        )
        assertEquals(750f / 0.25f, geo.drawW, 0.01f)       // fit = min(750/1600, 1000/1200) = 0.46875 -> 750x562.5 -> x4
        assertEquals(750f * 3f / 4f / 0.25f, geo.drawH, 0.01f)
    }
}
