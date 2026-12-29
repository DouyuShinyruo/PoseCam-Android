package com.posecam.app.pose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseCompareTest {

    /** 站直（手臂自然下垂）的合成姿势；scale 以髋中心为基准缩放模拟远近，shiftX 平移 */
    private fun pose(shiftX: Float = 0f, scale: Float = 1f, leftWristUp: Boolean = false): PosePoints {
        val x = FloatArray(PosePoints.COUNT)
        val y = FloatArray(PosePoints.COUNT)
        val v = FloatArray(PosePoints.COUNT)
        fun set(i: Int, px: Float, py: Float) {
            x[i] = 0.5f + (px - 0.5f) * scale + shiftX
            y[i] = 0.55f + (py - 0.55f) * scale
            v[i] = 1f
        }
        set(0, 0.5f, 0.18f)
        set(11, 0.42f, 0.30f); set(12, 0.58f, 0.30f)
        set(13, 0.40f, 0.42f); set(14, 0.60f, 0.42f)
        set(15, 0.39f, 0.55f); set(16, 0.61f, 0.55f)
        set(23, 0.44f, 0.55f); set(24, 0.56f, 0.55f)
        set(25, 0.44f, 0.72f); set(26, 0.56f, 0.72f)
        set(27, 0.44f, 0.90f); set(28, 0.56f, 0.90f)
        if (leftWristUp) {
            set(13, 0.38f, 0.30f)
            set(15, 0.38f, 0.18f)
        }
        return PosePoints(x, y, v, 0.75f)
    }

    @Test
    fun identicalPose_scoresHundred() {
        val m = PoseCompare.score(pose(), pose())
        assertNotNull(m)
        assertEquals(100, m!!.score)
        assertTrue(m.hints.isEmpty())
        assertEquals(9, m.validJoints)
    }

    @Test
    fun raisedLeftWristOtherwiseSame_suggestsLoweringArm() {
        val m = PoseCompare.score(pose(leftWristUp = true), pose())!!
        assertTrue(m.score < 100)
        assertTrue(m.hints.any { it.contains("左臂") && it.contains("放低") })
    }

    @Test
    fun shiftedRight_suggestsMoveLeft() {
        val m = PoseCompare.score(pose(shiftX = 0.12f), pose())!!
        assertTrue(m.hints.any { it.contains("向画面左侧") })
    }

    @Test
    fun scaleChange_suggestsDistance() {
        val closer = PoseCompare.score(pose(scale = 0.7f), pose())!!
        assertTrue(closer.hints.any { it.contains("近一点") })
        val farther = PoseCompare.score(pose(scale = 1.4f), pose())!!
        assertTrue(farther.hints.any { it.contains("远一点") })
    }

    @Test
    fun mirrorX_reversesHorizontalPosition() {
        val p = pose(shiftX = 0.1f)
        val mirrored = PoseCompare.mirrorX(p)
        assertEquals(1f - p.x[0], mirrored.x[0], 0.0001f)
        val m = PoseCompare.score(mirrored, pose())!!
        assertTrue(m.hints.any { it.contains("向画面右侧") })
    }

    @Test
    fun missingLandmarks_returnsNull() {
        val tooFew = PosePoints(FloatArray(5), FloatArray(5), FloatArray(5), 0.75f)
        assertNull(PoseCompare.score(tooFew, pose()))
        val invisible = PosePoints(FloatArray(33), FloatArray(33), FloatArray(33), 0.75f)
        assertNull(PoseCompare.score(invisible, pose()))
    }
}
