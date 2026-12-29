package com.posecam.app.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.posecam.app.pose.PosePoints
import kotlin.math.abs
import kotlin.math.atan2

private val POSE_BONES = listOf(
    11 to 12, 11 to 13, 13 to 15, 12 to 14, 14 to 16,
    11 to 23, 12 to 24, 23 to 24, 23 to 25, 25 to 27, 24 to 26, 26 to 28,
    0 to 11, 0 to 12
)

private val POSE_JOINTS = listOf(0, 11, 12, 13, 14, 15, 16, 23, 24, 25, 26, 27, 28)

/**
 * 实时姿势骨架叠加层（取景器坐标系）。
 * 关键点来自 4:3 分析帧，这里按 FILL_CENTER 映射到任意宽高比的取景器容器，
 * 颜色随匹配度变化：绿(>=78) / 黄(>=50) / 红。
 */
@Composable
fun PoseAlignOverlay(points: PosePoints?, score: Int?, modifier: Modifier = Modifier) {
    if (points == null) return
    val color = when {
        score == null -> Color(0xFFFFD166)
        score >= 78 -> Color(0xFF4CD964)
        score >= 50 -> Color(0xFFFFD166)
        else -> Color(0xFFFF6B6B)
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val frameAspect = points.aspect.coerceAtLeast(0.1f)
        val scale = maxOf(w / frameAspect, h)
        val ox = (w - frameAspect * scale) / 2f
        val oy = (h - scale) / 2f
        fun x(i: Int) = ox + points.x[i] * frameAspect * scale
        fun y(i: Int) = oy + points.y[i] * scale
        fun ok(i: Int) = points.visible(i, 0.45f)

        val halo = Color.Black.copy(alpha = 0.45f)
        for ((a, b) in POSE_BONES) {
            if (!ok(a) || !ok(b)) continue
            drawLine(halo, Offset(x(a), y(a)), Offset(x(b), y(b)), strokeWidth = 9f, cap = StrokeCap.Round)
            drawLine(color, Offset(x(a), y(a)), Offset(x(b), y(b)), strokeWidth = 4.5f, cap = StrokeCap.Round)
        }
        for (i in POSE_JOINTS) {
            if (!ok(i)) continue
            drawCircle(halo, radius = 7f, center = Offset(x(i), y(i)))
            drawCircle(color, radius = 4f, center = Offset(x(i), y(i)))
        }
    }
}

/** 点击对焦的焦点圈（point 为取景器归一化坐标） */
@Composable
fun FocusRing(pointNorm: Offset?, modifier: Modifier = Modifier) {
    if (pointNorm == null) return
    Canvas(modifier) {
        val c = Offset(pointNorm.x * size.width, pointNorm.y * size.height)
        drawCircle(
            color = Color.White.copy(alpha = 0.9f),
            radius = 26.dp.toPx(),
            center = c,
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(color = Color(0xFFFFD166), radius = 4.dp.toPx(), center = c)
    }
}

/**
 * 水平仪：读加速度计计算横滚角，画一条随手机倾斜的参考线；
 * 接近水平（±1.5°）时变绿。
 */
@Composable
fun LevelOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val roll = remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val ax = event.values[0]
                val ay = event.values[1]
                if (ay != 0f || ax != 0f) {
                    roll.floatValue = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sm?.unregisterListener(listener) }
    }

    Canvas(modifier) {
        val r = roll.floatValue
        val level = abs(r) <= 1.5f
        val color = if (level) Color(0xFF4CD964) else Color.White.copy(alpha = 0.85f)
        val cx = size.width / 2f
        val cy = size.height * 0.62f
        val half = size.width * 0.22f
        rotate(-r) {
            drawLine(color, Offset(cx - half, cy), Offset(cx + half, cy), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            drawLine(color, Offset(cx, cy - 8.dp.toPx()), Offset(cx, cy + 8.dp.toPx()), strokeWidth = 2.dp.toPx())
        }
        drawCircle(color, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
    }
}

/** 构图网格：三分法 / 黄金分割（0.382 / 0.618） */
@Composable
fun GridOverlay(mode: GridMode, modifier: Modifier = Modifier) {
    if (mode == GridMode.OFF) return
    Canvas(modifier.fillMaxSize()) {
        val color = Color.White.copy(alpha = 0.35f)
        val w = size.width
        val h = size.height
        val xs: List<Float>
        val ys: List<Float>
        if (mode == GridMode.GOLDEN) {
            xs = listOf(w * 0.382f, w * 0.618f)
            ys = listOf(h * 0.382f, h * 0.618f)
        } else {
            xs = listOf(w / 3f, w * 2f / 3f)
            ys = listOf(h / 3f, h * 2f / 3f)
        }
        xs.forEach { x -> drawLine(color, Offset(x, 0f), Offset(x, h), strokeWidth = 1.5f) }
        ys.forEach { y -> drawLine(color, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f) }
    }
}
