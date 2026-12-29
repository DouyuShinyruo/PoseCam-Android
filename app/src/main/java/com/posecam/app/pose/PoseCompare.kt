package com.posecam.app.pose

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 归一化人体关键点（MediaPipe Pose 33 点）。
 * x/y ∈ 0..1（相对源图宽高），v 为可见度置信度；
 * aspect = 源图宽/高，用于把 x 换算到"以图像高度为单位"的等比坐标，不同比例图片才可直接对比。
 */
class PosePoints(
    val x: FloatArray,
    val y: FloatArray,
    val v: FloatArray,
    val aspect: Float = 0.75f
) {
    val size: Int get() = x.size

    fun visible(i: Int, minVisibility: Float = 0.4f): Boolean =
        i in x.indices && v[i] >= minVisibility

    companion object {
        const val COUNT = 33
        const val LEFT_SHOULDER = 11
        const val RIGHT_SHOULDER = 12
        const val LEFT_ELBOW = 13
        const val RIGHT_ELBOW = 14
        const val LEFT_WRIST = 15
        const val RIGHT_WRIST = 16
        const val LEFT_HIP = 23
        const val RIGHT_HIP = 24
        const val LEFT_KNEE = 25
        const val RIGHT_KNEE = 26
        const val LEFT_ANKLE = 27
        const val RIGHT_ANKLE = 28
    }
}

/** 一次对齐评估：score 0..100，hints 为调整建议，validJoints 为参与评分的关节数 */
data class PoseMatch(val score: Int, val hints: List<String>, val validJoints: Int)

/**
 * 实时姿势（取景器坐标系）与参考图姿势的对比评分（纯数学，无 Android 依赖，可单测）。
 *
 * 评分 = 8 个肢体关节角 + 躯干倾斜角的加权平均相似度；
 * 提示 = 身体水平位置、远近（躯干长度比）、左右手臂高低。
 */
object PoseCompare {

    private data class Joint(val a: Int, val b: Int, val c: Int, val weight: Float)

    private val JOINTS = listOf(
        Joint(PosePoints.LEFT_SHOULDER, PosePoints.LEFT_ELBOW, PosePoints.LEFT_WRIST, 1.2f),
        Joint(PosePoints.RIGHT_SHOULDER, PosePoints.RIGHT_ELBOW, PosePoints.RIGHT_WRIST, 1.2f),
        Joint(PosePoints.LEFT_HIP, PosePoints.LEFT_SHOULDER, PosePoints.LEFT_ELBOW, 1.0f),
        Joint(PosePoints.RIGHT_HIP, PosePoints.RIGHT_SHOULDER, PosePoints.RIGHT_ELBOW, 1.0f),
        Joint(PosePoints.LEFT_SHOULDER, PosePoints.LEFT_HIP, PosePoints.LEFT_KNEE, 1.0f),
        Joint(PosePoints.RIGHT_SHOULDER, PosePoints.RIGHT_HIP, PosePoints.RIGHT_KNEE, 1.0f),
        Joint(PosePoints.LEFT_HIP, PosePoints.LEFT_KNEE, PosePoints.LEFT_ANKLE, 1.2f),
        Joint(PosePoints.RIGHT_HIP, PosePoints.RIGHT_KNEE, PosePoints.RIGHT_ANKLE, 1.2f)
    )

    private const val TORSO_WEIGHT = 0.8f

    /** 以图像高度为单位的横向坐标 */
    private fun px(p: PosePoints, i: Int) = p.x[i] * p.aspect
    private fun py(p: PosePoints, i: Int) = p.y[i]

    /** 把关键点沿 x 轴镜像（前置摄像头镜像预览时，把相机帧坐标翻到预览坐标系） */
    fun mirrorX(p: PosePoints): PosePoints =
        PosePoints(FloatArray(p.size) { 1f - p.x[it] }, p.y.copyOf(), p.v.copyOf(), p.aspect)

    private fun angle(p: PosePoints, a: Int, b: Int, c: Int): Float {
        val ax = px(p, a) - px(p, b)
        val ay = py(p, a) - py(p, b)
        val cx = px(p, c) - px(p, b)
        val cy = py(p, c) - py(p, b)
        val cross = ax * cy - ay * cx
        val dot = ax * cx + ay * cy
        return abs(atan2(cross, dot)) * 180f / PI.toFloat()
    }

    private fun hasTorso(p: PosePoints, minVis: Float): Boolean =
        p.visible(PosePoints.LEFT_SHOULDER, minVis) && p.visible(PosePoints.RIGHT_SHOULDER, minVis) &&
            p.visible(PosePoints.LEFT_HIP, minVis) && p.visible(PosePoints.RIGHT_HIP, minVis)

    private fun torsoMid(p: PosePoints): Pair<Float, Float> {
        val s = PosePoints.LEFT_SHOULDER
        val r = PosePoints.RIGHT_SHOULDER
        val lh = PosePoints.LEFT_HIP
        val rh = PosePoints.RIGHT_HIP
        val x = ((px(p, s) + px(p, r)) / 2f + (px(p, lh) + px(p, rh)) / 2f) / 2f
        val y = ((py(p, s) + py(p, r)) / 2f + (py(p, lh) + py(p, rh)) / 2f) / 2f
        return x to y
    }

    private fun torsoAngle(p: PosePoints): Float {
        val sx = (px(p, PosePoints.LEFT_SHOULDER) + px(p, PosePoints.RIGHT_SHOULDER)) / 2f -
            (px(p, PosePoints.LEFT_HIP) + px(p, PosePoints.RIGHT_HIP)) / 2f
        val sy = (py(p, PosePoints.LEFT_SHOULDER) + py(p, PosePoints.RIGHT_SHOULDER)) / 2f -
            (py(p, PosePoints.LEFT_HIP) + py(p, PosePoints.RIGHT_HIP)) / 2f
        return abs(atan2(sx, -sy)) * 180f / PI.toFloat()
    }

    private fun torsoLength(p: PosePoints): Float {
        val sx = (px(p, PosePoints.LEFT_SHOULDER) + px(p, PosePoints.RIGHT_SHOULDER)) / 2f
        val sy = (py(p, PosePoints.LEFT_SHOULDER) + py(p, PosePoints.RIGHT_SHOULDER)) / 2f
        val hx = (px(p, PosePoints.LEFT_HIP) + px(p, PosePoints.RIGHT_HIP)) / 2f
        val hy = (py(p, PosePoints.LEFT_HIP) + py(p, PosePoints.RIGHT_HIP)) / 2f
        return hypot(sx - hx, sy - hy)
    }

    fun score(live: PosePoints, ref: PosePoints, minVisibility: Float = 0.4f): PoseMatch? {
        if (live.size < PosePoints.COUNT || ref.size < PosePoints.COUNT) return null

        var totalW = 0f
        var sum = 0f
        var valid = 0

        for (j in JOINTS) {
            if (!live.visible(j.a, minVisibility) || !live.visible(j.b, minVisibility) ||
                !live.visible(j.c, minVisibility) ||
                !ref.visible(j.a, minVisibility) || !ref.visible(j.b, minVisibility) ||
                !ref.visible(j.c, minVisibility)
            ) continue
            val diff = abs(angle(live, j.a, j.b, j.c) - angle(ref, j.a, j.b, j.c))
            val s = (1f - diff / 60f).coerceIn(0f, 1f)
            sum += s * j.weight
            totalW += j.weight
            valid++
        }
        if (hasTorso(live, minVisibility) && hasTorso(ref, minVisibility)) {
            val diff = abs(torsoAngle(live) - torsoAngle(ref))
            sum += (1f - diff / 40f).coerceIn(0f, 1f) * TORSO_WEIGHT
            totalW += TORSO_WEIGHT
            valid++
        }
        if (totalW < 1.6f) return null

        val score = ((sum / totalW) * 100f).roundToInt().coerceIn(0, 100)
        return PoseMatch(score = score, hints = hints(live, ref, minVisibility), validJoints = valid)
    }

    private fun hints(live: PosePoints, ref: PosePoints, minVis: Float): List<String> {
        val out = ArrayList<String>(3)

        if (hasTorso(live, minVis) && hasTorso(ref, minVis)) {
            // 水平位置（单位为图像高度）
            val dx = torsoMid(live).first - torsoMid(ref).first
            if (dx > 0.07f) {
                out.add("身体向画面左侧移一点")
            } else if (dx < -0.07f) {
                out.add("身体向画面右侧移一点")
            }
            // 远近：用躯干（肩中点到髋中点）长度的比值估计
            val refLen = torsoLength(ref)
            if (refLen > 0.02f) {
                val ratio = torsoLength(live) / refLen
                if (ratio < 0.85f) {
                    out.add("离镜头近一点")
                } else if (ratio > 1.18f) {
                    out.add("离镜头远一点")
                }
            }
        }

        armHint(out, "左臂", live, ref, PosePoints.LEFT_SHOULDER, PosePoints.LEFT_WRIST, minVis)
        armHint(out, "右臂", live, ref, PosePoints.RIGHT_SHOULDER, PosePoints.RIGHT_WRIST, minVis)
        return out.take(3)
    }

    private fun armHint(
        out: MutableList<String>,
        label: String,
        live: PosePoints,
        ref: PosePoints,
        shoulder: Int,
        wrist: Int,
        minVis: Float
    ) {
        if (!live.visible(shoulder, minVis) || !live.visible(wrist, minVis) ||
            !ref.visible(shoulder, minVis) || !ref.visible(wrist, minVis)
        ) return
        val refRaised = py(ref, wrist) < py(ref, shoulder) - 0.03f
        val liveRaised = py(live, wrist) < py(live, shoulder) - 0.03f
        if (refRaised && !liveRaised) {
            out.add("${label}抬高一点")
        } else if (!refRaised && liveRaised && py(ref, wrist) > py(ref, shoulder) + 0.05f) {
            out.add("${label}放低一点")
        }
    }
}
