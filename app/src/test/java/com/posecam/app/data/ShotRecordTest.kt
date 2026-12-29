package com.posecam.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShotRecordTest {

    @Test
    fun roundTrip() {
        val r = ShotRecord(
            fileName = "PoseCam_123.jpg",
            createdAt = 123L,
            referenceKey = "file:/data/user/0/com.posecam.app/files/library/ref_1.jpg",
            referenceTransform = "r1,fh",
            mode = "WIREFRAME",
            composited = true,
            rawPath = "/data/user/0/com.posecam.app/files/originals/raw_123.jpg",
            favorite = true
        )
        assertEquals(r, ShotRecord.decode(r.encode()))
    }

    @Test
    fun minimalRecordDefaults() {
        val r = ShotRecord(fileName = "PoseCam_1.jpg")
        val d = ShotRecord.decode(r.encode())!!
        assertEquals("PoseCam_1.jpg", d.fileName)
        assertNull(d.referenceKey)
        assertNull(d.rawPath)
        assertEquals("ORIGINAL", d.mode)
        assertEquals(false, d.composited)
        assertEquals(false, d.favorite)
    }

    @Test
    fun tabsAndNewlinesAreSanitized() {
        val r = ShotRecord(fileName = "PoseCam_2.jpg", referenceKey = "file:/a\tb", rawPath = "/x\ny")
        val decoded = ShotRecord.decode(r.encode())!!
        assertEquals("PoseCam_2.jpg", decoded.fileName)
        assertEquals("file:/a b", decoded.referenceKey)
        assertEquals("/x y", decoded.rawPath)
    }

    @Test
    fun rejectsBadLines() {
        assertNull(ShotRecord.decode(""))
        assertNull(ShotRecord.decode("too\tshort"))
    }
}
