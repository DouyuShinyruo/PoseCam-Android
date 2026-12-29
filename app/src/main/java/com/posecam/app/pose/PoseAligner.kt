package com.posecam.app.pose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult

/**
 * 实时姿势对齐（端侧离线）：
 * - 消费 CameraX ImageAnalysis 的 YUV 帧，转 Bitmap 并旋转到正向；
 * - MediaPipe Pose LIVE_STREAM 模式跟踪 33 个关键点（~250ms 一帧，节流以省电）；
 * - 结果回主线程：与参考图关键点对比出匹配度/提示，同时给出预览坐标系下的实时骨架点。
 *
 * 模型在第一次收到分析帧时才加载，未开启对齐时不占内存/启动时间。
 */
class PoseAligner(
    context: Context,
    private val onResult: (PoseMatch?, PosePoints?) -> Unit
) : ImageAnalysis.Analyzer {

    private val appContext = context.applicationContext

    @Volatile private var reference: PosePoints? = null
    @Volatile private var mirrorX: Boolean = false
    @Volatile private var lastAnalyzeMs = 0L
    @Volatile private var lastTimestamp = 0L
    @Volatile private var liveAspect: Float = 0.75f
    @Volatile private var landmarker: PoseLandmarker? = null
    private val main = Handler(Looper.getMainLooper())

    private fun landmarker(): PoseLandmarker =
        landmarker ?: synchronized(this) {
            landmarker ?: PoseLandmarker.createFromOptions(
                appContext,
                PoseLandmarker.PoseLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).build())
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setNumPoses(1)
                    .setMinPoseDetectionConfidence(0.5f)
                    .setMinPosePresenceConfidence(0.5f)
                    .setMinTrackingConfidence(0.5f)
                    .setResultListener { result, _ -> handleResult(result) }
                    .setErrorListener { _ -> }
                    .build()
            ).also { landmarker = it }
        }

    fun updateReference(points: PosePoints?) {
        reference = points
    }

    fun setMirror(mirror: Boolean) {
        mirrorX = mirror
    }

    override fun analyze(image: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastAnalyzeMs < ANALYZE_INTERVAL_MS) {
            image.close()
            return
        }
        lastAnalyzeMs = now
        try {
            val raw = image.toBitmap()
            val rotated = rotate(raw, image.imageInfo.rotationDegrees)
            if (rotated.height > 0) {
                liveAspect = rotated.width.toFloat() / rotated.height.toFloat()
            }
            // LIVE_STREAM 要求时间戳单调递增
            val ts = maxOf(SystemClock.uptimeMillis(), lastTimestamp + 1)
            lastTimestamp = ts
            landmarker().detectAsync(BitmapImageBuilder(rotated).build(), ts)
        } catch (e: Exception) {
            // 单帧失败不影响后续帧
        } finally {
            image.close()
        }
    }

    private fun handleResult(result: PoseLandmarkerResult) {
        val lm = result.landmarks().firstOrNull()
        if (lm.isNullOrEmpty() || lm.size < PosePoints.COUNT) {
            main.post { onResult(null, null) }
            return
        }
        val x = FloatArray(PosePoints.COUNT)
        val y = FloatArray(PosePoints.COUNT)
        val v = FloatArray(PosePoints.COUNT)
        for (i in 0 until PosePoints.COUNT) {
            val p = lm.getOrNull(i)
            x[i] = p?.x() ?: 0f
            y[i] = p?.y() ?: 0f
            v[i] = p?.visibility()?.orElse(0f) ?: 0f
        }
        var points = PosePoints(x, y, v, liveAspect)
        if (mirrorX) points = PoseCompare.mirrorX(points)
        val ref = reference
        val match = ref?.let { PoseCompare.score(points, it) }
        main.post { onResult(match, points) }
    }

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return src
        return try {
            val m = Matrix().apply { postRotate(degrees.toFloat()) }
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        } catch (e: Exception) {
            src
        }
    }

    fun close() {
        try {
            landmarker?.close()
        } catch (e: Exception) {
            // ignore
        }
        landmarker = null
        main.removeCallbacksAndMessages(null)
    }

    private companion object {
        const val MODEL = "pose_landmarker_full.task"
        const val ANALYZE_INTERVAL_MS = 250L
    }
}
