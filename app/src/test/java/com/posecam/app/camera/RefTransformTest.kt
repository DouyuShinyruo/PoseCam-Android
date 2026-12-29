package com.posecam.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RefTransformTest {

    @Test
    fun identity_encodesEmptyAndDecodesBack() {
        assertEquals("", RefTransform.IDENTITY.encode())
        assertEquals(RefTransform.IDENTITY, RefTransform.decode(""))
        assertEquals(RefTransform.IDENTITY, RefTransform.decode(null))
        assertTrue(RefTransform.IDENTITY.isIdentity())
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val t = RefTransform(rotationQuarters = 3, flipH = true, crop = RefCrop.PORTRAIT_3_4)
        assertEquals("r3,fh,cportrait_3_4", t.encode())
        assertEquals(t, RefTransform.decode(t.encode()))
    }

    @Test
    fun rotatesAndCyclesCrop() {
        var t = RefTransform.IDENTITY
        repeat(5) { t = t.rotatedCw() }
        assertEquals(1, t.rotationQuarters)
        t = t.nextCrop()
        assertEquals(RefCrop.PORTRAIT_3_4, t.crop)
        t = t.toggledFlipH().toggledFlipV()
        assertTrue(t.flipH && t.flipV)
        assertFalse(t.isIdentity())
    }

    @Test
    fun decodeIgnoresGarbage() {
        assertEquals(RefTransform.IDENTITY, RefTransform.decode("rx,foo,cunknown"))
    }

    @Test
    fun templateRoundTrip() {
        val t = RefTemplate(
            name = "左半身模板",
            baseKey = "file:/data/ref.jpg",
            transformCode = "r1,fh,csquare",
            modeName = "WIREFRAME",
            alpha = 0.55f,
            offsetXNorm = -0.25f,
            offsetYNorm = 0.1f,
            scale = 0.5f,
            rotation = 12f,
            locked = true
        )
        val decoded = RefTemplate.decode(t.encode())
        assertNotNull(decoded)
        assertEquals(t, decoded)
    }

    @Test
    fun templateRejectsBadLine() {
        assertNull(RefTemplate.decode(""))
        assertNull(RefTemplate.decode("only|two"))
    }
}
