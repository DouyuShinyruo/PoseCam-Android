package com.posecam.app.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Size
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.posecam.app.data.AppSettings
import com.posecam.app.data.ShotRecord
import com.posecam.app.data.ShotStore
import com.posecam.app.history.HistoryScreen
import com.posecam.app.library.InspirationRepo
import com.posecam.app.library.LibrarySheet
import com.posecam.app.library.MyLibrary
import com.posecam.app.pose.PoseAligner
import com.posecam.app.pose.PoseMatch
import com.posecam.app.pose.PosePoints
import com.posecam.app.result.ResultScreen
import com.posecam.app.util.Images
import com.posecam.app.wireframe.EdgeDetector
import com.posecam.app.wireframe.PoseSkeleton
import com.posecam.app.wireframe.RefArt
import com.posecam.app.wireframe.RefArtCache
import com.posecam.app.xhs.XhsShareBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val DEFAULT_REF_KEY = "res:insp_street_walk"

private fun aspectStrategy(aspect: CaptureAspect): AspectRatioStrategy = when (aspect) {
    CaptureAspect.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
    // 1:1 与 3:4 都用 4:3 传感器比例：1:1 保存时居中裁剪，取景器也是居中裁切
    else -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
}

@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings = remember { AppSettings(context) }
    val shotStore = remember { ShotStore(context) }

    // ---------- 权限 ----------
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // ---------- 相机与界面状态 ----------
    var lensFront by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var compositeOn by remember { mutableStateOf(settings.compositeOnCapture) }
    var capturing by remember { mutableStateOf(false) }
    var resultUri by remember { mutableStateOf<Uri?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var showLibrary by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var countdownSec by remember { mutableIntStateOf(0) }   // 0=关 / 3 / 10
    var remaining by remember { mutableIntStateOf(0) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var alignPreset by remember { mutableIntStateOf(0) }    // 0=居中 1=左半 2=右半
    var guideShown by remember { mutableStateOf(settings.guideShown) }
    var favorites by remember { mutableStateOf(settings.favorites) }
    var showHistory by remember { mutableStateOf(false) }
    var recentFiles by remember {
        mutableStateOf(
            settings.recentRefs.mapNotNull { k ->
                if (k.startsWith("file:")) {
                    File(k.removePrefix("file:")).takeIf { it.exists() }
                } else {
                    null
                }
            }
        )
    }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    val haptics = LocalHapticFeedback.current

    // 工具设置（持久化）
    var gridMode by remember { mutableStateOf(GridMode.from(settings.gridMode)) }
    var levelOn by remember { mutableStateOf(settings.levelOn) }
    var mirrorFront by remember { mutableStateOf(settings.mirrorFront) }
    var captureAspect by remember { mutableStateOf(CaptureAspect.from(settings.captureAspect)) }
    var watermarkOn by remember { mutableStateOf(settings.watermarkOn) }
    var highQualityComposite by remember { mutableStateOf(settings.highQualityComposite) }
    var templates by remember {
        mutableStateOf(settings.referenceTemplates.mapNotNull { RefTemplate.decode(it) })
    }
    var alignOn by remember { mutableStateOf(false) }
    var alignAutoCapture by remember { mutableStateOf(false) }

    LaunchedEffect(gridMode) { settings.gridMode = gridMode.name }
    LaunchedEffect(levelOn) { settings.levelOn = levelOn }
    LaunchedEffect(mirrorFront) { settings.mirrorFront = mirrorFront }
    LaunchedEffect(captureAspect) { settings.captureAspect = captureAspect.name }
    LaunchedEffect(watermarkOn) { settings.watermarkOn = watermarkOn }
    LaunchedEffect(highQualityComposite) { settings.highQualityComposite = highQualityComposite }

    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(900)
            focusPoint = null
        }
    }

    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            toast = null
        }
    }

    // ---------- 参考图 ----------
    val overlay = remember { OverlayState() }
    var refBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val refOriginalImg = remember(refBitmap) { refBitmap?.asImageBitmap() }
    var refBaseBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var refBaseKey by remember { mutableStateOf<String?>(null) }
    var refKey by remember { mutableStateOf<String?>(null) }
    var refTransform by remember { mutableStateOf(RefTransform.IDENTITY) }
    var refWireframe by remember { mutableStateOf<ImageBitmap?>(null) }
    var refSkeleton by remember { mutableStateOf<ImageBitmap?>(null) }
    var refContour by remember { mutableStateOf<ImageBitmap?>(null) }
    var refPoints by remember { mutableStateOf<PosePoints?>(null) }
    var refAnalyzed by remember { mutableStateOf(false) }
    var pendingOverlay by remember { mutableStateOf<RefTemplate?>(null) }
    var myFiles by remember { mutableStateOf(MyLibrary.list(context)) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var transformJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        overlay.alpha = settings.defaultAlpha
    }
    LaunchedEffect(compositeOn) {
        settings.compositeOnCapture = compositeOn
    }

    // Android 9 及以下保存到公共相册需要 WRITE_EXTERNAL_STORAGE 运行时权限
    var storageGranted by remember { mutableStateOf(false) }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) storageGranted = true else toast = "需要存储权限才能保存照片"
    }

    /**
     * 应用一张参考图（base 为解码后的原图，transformed 为按 transform 处理后用于展示/合成的图）。
     * resetOverlay=true 用于切换参考图/应用模板：重置叠加层并按 pendingOverlay 恢复模板参数；
     * resetOverlay=false 用于仅修改参考图后处理（翻转/旋转/裁剪）：保留当前叠加层位置与透明度。
     */
    fun applyReference(
        base: Bitmap,
        transformed: Bitmap,
        key: String,
        transform: RefTransform,
        resetOverlay: Boolean = true
    ) {
        refBaseBitmap = base
        refBaseKey = key
        refTransform = transform
        refBitmap = transformed
        refKey = "$key|${transform.encode()}"
        if (resetOverlay) {
            overlay.reset()
            overlay.alpha = settings.defaultAlpha
            val tpl = pendingOverlay
            pendingOverlay = null
            if (tpl != null && tpl.baseKey == key) {
                overlay.mode = if (tpl.modeName == RefMode.WIREFRAME.name) {
                    RefMode.WIREFRAME
                } else {
                    RefMode.ORIGINAL
                }
                overlay.alpha = tpl.alpha
                overlay.scale = tpl.scale
                overlay.rotation = tpl.rotation
                overlay.locked = tpl.locked
                if (previewSize != IntSize.Zero) {
                    overlay.offsetX = tpl.offsetXNorm * previewSize.width
                    overlay.offsetY = tpl.offsetYNorm * previewSize.height
                }
            }
            settings.lastReference = key
            // 最近使用（最多5张，文件类参与素材库横条展示）
            val recents = (listOf(key) + settings.recentRefs).distinct().take(5)
            settings.recentRefs = recents
            recentFiles = recents.mapNotNull { k ->
                if (k.startsWith("file:")) File(k.removePrefix("file:")).takeIf { it.exists() } else null
            }
        }
        settings.lastReferenceTransform = transform.encode()
    }

    // 线稿 + 骨架/轮廓 + 关键点：参考图变化时计算一次并缓存。
    // 人像直接出轮廓+骨架，不用再跑一遍 Canny；无人物且无明显边缘时回退原图。
    LaunchedEffect(refBitmap) {
        val bitmap = refBitmap ?: return@LaunchedEffect
        val key = refKey
        refAnalyzed = false
        val cached = key?.let { RefArtCache.get(it) }
        if (cached != null) {
            refWireframe = cached.wireframe?.asImageBitmap()
            refSkeleton = cached.skeleton?.asImageBitmap()
            refContour = cached.contour?.asImageBitmap()
            refPoints = cached.points
            refAnalyzed = true
            return@LaunchedEffect
        }
        refWireframe = null
        refSkeleton = null
        refContour = null
        refPoints = null
        val art = withContext(Dispatchers.Default) {
            val pose = PoseSkeleton.detect(context, bitmap)
            val sketch = if (pose.contour == null && pose.skeleton == null) {
                EdgeDetector.toSketch(bitmap) ?: bitmap
            } else {
                null
            }
            RefArt(wireframe = sketch, skeleton = pose.skeleton, contour = pose.contour, points = pose.points)
        }
        if (key != null) RefArtCache.put(key, art)
        refWireframe = art.wireframe?.asImageBitmap()
        refSkeleton = art.skeleton?.asImageBitmap()
        refContour = art.contour?.asImageBitmap()
        refPoints = art.points
        refAnalyzed = true
    }

    // 加载参考图：新选择会取消上一次尚未完成的加载，避免慢图覆盖新图；失败时回退默认示例
    fun setReferenceFromKey(
        key: String?,
        fallbackKey: String? = null,
        transform: RefTransform = RefTransform.IDENTITY
    ) {
        if (key == null) return
        loadJob?.cancel()
        loadJob = scope.launch(Dispatchers.IO) {
            val base: Bitmap? = when {
                key.startsWith("res:") -> {
                    val resId = InspirationRepo.resId(key.removePrefix("res:"))
                    if (resId != null) Images.decodeResource(context, resId) else null
                }
                key.startsWith("file:") -> Images.decode(File(key.removePrefix("file:")))
                else -> null
            }
            val transformed = if (base != null) {
                withContext(Dispatchers.Default) { Images.applyRefTransform(base, transform) }
            } else {
                null
            }
            withContext(Dispatchers.Main) {
                if (!isActive) return@withContext
                if (base != null && transformed != null) {
                    applyReference(base, transformed, key, transform)
                } else if (fallbackKey != null && fallbackKey != key) {
                    toast = "参考图加载失败，已切回默认示例"
                    setReferenceFromKey(fallbackKey, fallbackKey)
                } else {
                    toast = "参考图加载失败"
                }
            }
        }
    }

    // 只改参考图后处理（翻转/旋转/裁剪），保留叠加层当前位置
    fun changeRefTransform(newTransform: RefTransform) {
        val base = refBaseBitmap ?: return
        val key = refBaseKey ?: return
        transformJob?.cancel()
        transformJob = scope.launch(Dispatchers.Default) {
            val transformed = Images.applyRefTransform(base, newTransform)
            withContext(Dispatchers.Main) {
                if (isActive) {
                    applyReference(base, transformed, key, newTransform, resetOverlay = false)
                }
            }
        }
    }

    fun saveTemplate(name: String) {
        val key = refBaseKey
        if (key == null) {
            toast = "还没有参考图"
            return
        }
        val t = RefTemplate(
            name = name,
            baseKey = key,
            transformCode = refTransform.encode(),
            modeName = overlay.mode.name,
            alpha = overlay.alpha,
            offsetXNorm = if (previewSize.width > 0) overlay.offsetX / previewSize.width else 0f,
            offsetYNorm = if (previewSize.height > 0) overlay.offsetY / previewSize.height else 0f,
            scale = overlay.scale,
            rotation = overlay.rotation,
            locked = overlay.locked
        )
        val list = (templates.filterNot { it.name == name } + t).takeLast(12)
        templates = list
        settings.referenceTemplates = list.map { it.encode() }
        toast = "已保存模板「$name」"
    }

    fun applyTemplate(t: RefTemplate) {
        pendingOverlay = t
        showTools = false
        setReferenceFromKey(
            t.baseKey,
            fallbackKey = DEFAULT_REF_KEY,
            transform = RefTransform.decode(t.transformCode)
        )
    }

    fun deleteTemplate(t: RefTemplate) {
        val list = templates.filterNot { it.name == t.name && it.baseKey == t.baseKey }
        templates = list
        settings.referenceTemplates = list.map { it.encode() }
    }

    // 恢复上次使用的参考图；首次启动预置一张灵感示例
    LaunchedEffect(Unit) {
        setReferenceFromKey(
            settings.lastReference ?: DEFAULT_REF_KEY,
            fallbackKey = DEFAULT_REF_KEY,
            transform = RefTransform.decode(settings.lastReferenceTransform)
        )
    }

    // 链接导入完成后：刷新素材列表 + 自动把最新导入的图设为参考图（闭环）
    LaunchedEffect(XhsShareBus.importedTick) {
        myFiles = MyLibrary.list(context)
        XhsShareBus.latestImportedPath?.let { path ->
            XhsShareBus.latestImportedPath = null
            setReferenceFromKey("file:$path", fallbackKey = DEFAULT_REF_KEY)
        }
    }

    // ---------- 相册选图（系统 Photo Picker，无需存储权限） ----------
    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val imported = MyLibrary.import(context, uri)
                withContext(Dispatchers.Main) {
                    if (imported != null) {
                        myFiles = MyLibrary.list(context)
                        setReferenceFromKey("file:${imported.absolutePath}", fallbackKey = DEFAULT_REF_KEY)
                    } else {
                        toast = "导入失败，请重试"
                    }
                }
            }
        }
    }

    // ---------- 批量导入（素材库 -> 从相册导入，多选，最多 30 张） ----------
    val pickMulti = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                var importedCount = 0
                uris.forEach { uri ->
                    if (MyLibrary.import(context, uri) != null) importedCount++
                }
                withContext(Dispatchers.Main) {
                    myFiles = MyLibrary.list(context)
                    if (importedCount > 0) {
                        myFiles.firstOrNull()?.let { newest ->
                            setReferenceFromKey("file:${newest.absolutePath}", fallbackKey = DEFAULT_REF_KEY)
                        }
                        toast = "已导入 $importedCount/${uris.size} 张，最新一张已设为参考图"
                    } else {
                        toast = "导入失败，请重试"
                    }
                }
            }
        }
    }

    // 素材包导入（zip）
    val pickPack = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val count = MyLibrary.importPack(context, uri)
                withContext(Dispatchers.Main) {
                    myFiles = MyLibrary.list(context)
                    toast = if (count > 0) "已从素材包导入 $count 张" else "素材包里没有可用图片"
                }
            }
        }
    }

    // ---------- CameraX ----------
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val captureAspectStrategy = remember(captureAspect) { aspectStrategy(captureAspect) }
    val imageCapture = remember(captureAspect) {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(captureAspectStrategy)
                    // 拍照明确取最高可用 JPEG 分辨率（叠加合成时再按需缩到 2560/4096）
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build()
            )
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .build()
    }

    val effectiveMirror = lensFront && mirrorFront

    LaunchedEffect(lensFront, hasCameraPermission, captureAspect, mirrorFront, imageCapture) {
        if (!hasCameraPermission) return@LaunchedEffect
        try {
            val provider = awaitCameraProvider(context)
            val selector = if (lensFront) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
            val preview = Preview.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(captureAspectStrategy)
                        .build()
                )
                .setMirrorMode(
                    if (mirrorFront) MirrorMode.MIRROR_MODE_ON_FRONT_ONLY else MirrorMode.MIRROR_MODE_OFF
                )
                .setTargetRotation(rotation)
                .build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }

            imageCapture.targetRotation = rotation
            imageAnalysis.targetRotation = rotation
            provider.unbindAll()
            camera = provider.bindToLifecycle(
                lifecycleOwner, selector, preview, imageCapture, imageAnalysis
            )
            if (camera?.cameraInfo?.hasFlashUnit() == false) {
                torchOn = false
                flashMode = ImageCapture.FLASH_MODE_OFF
            }
            camera?.cameraControl?.enableTorch(torchOn)
        } catch (e: Exception) {
            toast = "无法启动相机：${e.message}"
        }
    }
    LaunchedEffect(torchOn, camera) {
        camera?.cameraControl?.enableTorch(torchOn)
    }
    LaunchedEffect(flashMode, imageCapture, camera) {
        imageCapture.flashMode = if (camera?.cameraInfo?.hasFlashUnit() == true) {
            flashMode
        } else {
            ImageCapture.FLASH_MODE_OFF
        }
    }
    LaunchedEffect(lensFront) {
        zoomRatio = 1f
    }

    // 取景器实际像素尺寸，用于把叠加状态映射到照片坐标系（模板偏移也按此归一化）
    // 注意：previewSize 已在上方状态区声明

    // ---------- 实时姿势对齐 ----------
    var alignMatch by remember { mutableStateOf<PoseMatch?>(null) }
    var alignPoints by remember { mutableStateOf<PosePoints?>(null) }
    var autoShotDone by remember { mutableStateOf(false) }
    val poseAligner = remember {
        PoseAligner(context) { match, pts ->
            alignMatch = match
            alignPoints = pts
        }
    }

    LaunchedEffect(alignOn) {
        if (alignOn) {
            imageAnalysis.setAnalyzer(analysisExecutor, poseAligner)
        } else {
            imageAnalysis.clearAnalyzer()
            alignMatch = null
            alignPoints = null
            autoShotDone = false
        }
    }
    LaunchedEffect(refPoints, effectiveMirror) {
        poseAligner.updateReference(refPoints)
        poseAligner.setMirror(effectiveMirror)
    }
    LaunchedEffect(refPoints) {
        // 换参考图后旧评分失效
        alignMatch = null
    }
    DisposableEffect(Unit) {
        onDispose {
            try {
                imageAnalysis.clearAnalyzer()
            } catch (e: Exception) {
                // ignore
            }
            analysisExecutor.shutdown()
            poseAligner.close()
        }
    }

    // ---------- 拍摄 ----------
    fun takePhoto() {
        if (capturing || !hasCameraPermission) return

        // 在主线程拍下本次拍摄所需的全部状态，后台线程不再读取 Compose 快照状态
        val snapshot = overlay.snapshot()
        val mirror = effectiveMirror
        val compositeMode = compositeOn && snapshot.visible && snapshot.alpha > 0.02f
        val refForComposite = if (compositeMode) {
            resolveReferenceBitmap(
                overlay.mode, refOriginalImg, refWireframe, refSkeleton, refContour
            )?.asAndroidBitmap()
        } else {
            null
        }
        val previewW = previewSize.width.toFloat()
        val previewH = previewSize.height.toFloat()
        val canComposite = refForComposite != null && previewW > 0f && previewH > 0f
        val watermark = if (watermarkOn) "照样相机 · PoseCam" else null
        val decodeMax = if (highQualityComposite) 4096 else 2560
        val cropSquare = captureAspect.cropsSquare
        val refKeySnap = refBaseKey
        val refTransformSnap = refTransform.encode()
        val modeSnap = overlay.mode.name
        val needProcess = canComposite || cropSquare
        val now = System.currentTimeMillis()

        capturing = true
        val photoFile = File(context.cacheDir, "posecam_capture_$now.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
        val displayName = "PoseCam_$now.jpg"

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                    scope.launch(Dispatchers.IO) {
                        var rawCopyPath: String? = null
                        try {
                            val uri: Uri? = if (needProcess) {
                                val decoded = Images.decode(photoFile, maxDim = decodeMax, applyExif = false)
                                    ?: throw IllegalStateException("照片解码失败")
                                var photo = Images.applyExif(photoFile, decoded)
                                if (cropSquare) photo = Images.cropToAspect(photo, 1f)
                                if (canComposite) {
                                    // 叠参考图时在 app 私有目录保留一份相机原图，历史里可另存
                                    try {
                                        val rawDir = File(context.filesDir, "originals").apply { mkdirs() }
                                        val raw = File(rawDir, "raw_$now.jpg")
                                        photoFile.copyTo(raw, overwrite = true)
                                        rawCopyPath = raw.absolutePath
                                    } catch (e: Exception) {
                                        // 原图留存失败不影响成片
                                    }
                                    val composed = Composite.draw(
                                        photo = photo,
                                        reference = refForComposite!!,
                                        overlay = snapshot,
                                        previewWidthPx = previewW,
                                        previewHeightPx = previewH,
                                        mirror = mirror,
                                        watermark = watermark
                                    )
                                    val savedUri = Images.saveToGallery(context, composed, displayName)
                                    if (savedUri != null) {
                                        Images.copyExifFrom(photoFile, context, savedUri)
                                    }
                                    savedUri
                                } else {
                                    Images.saveToGallery(context, photo, displayName)
                                }
                            } else {
                                // 不叠参考图且无需裁剪：原图直接复制进相册，保留分辨率与 EXIF
                                Images.saveFileToGallery(context, photoFile, displayName)
                            }
                            if (uri != null) {
                                shotStore.upsert(
                                    ShotRecord(
                                        fileName = displayName,
                                        createdAt = now,
                                        referenceKey = refKeySnap,
                                        referenceTransform = refTransformSnap,
                                        mode = modeSnap,
                                        composited = canComposite,
                                        rawPath = rawCopyPath
                                    )
                                )
                            }
                            photoFile.delete()
                            withContext(Dispatchers.Main) {
                                capturing = false
                                if (uri != null) resultUri = uri else toast = "保存到相册失败"
                            }
                        } catch (e: Exception) {
                            photoFile.delete()
                            withContext(Dispatchers.Main) {
                                capturing = false
                                toast = "拍摄失败：${e.message}"
                            }
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    photoFile.delete()
                    capturing = false
                    toast = "拍摄失败：${exception.message}"
                }
            }
        )
    }

    // 旧系统（Android 9 及以下）存储权限授予后继续拍摄
    LaunchedEffect(storageGranted) {
        if (storageGranted) {
            storageGranted = false
            takePhoto()
        }
    }

    fun needsLegacyStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED

    fun shoot() {
        if (capturing) return
        if (needsLegacyStoragePermission()) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        takePhoto()
    }

    /** 快门统一入口：处理倒计时启动/取消，倒计时结束自动拍照 */
    fun handleShutterPress() {
        if (capturing) return
        if (countdownSec > 0) {
            if (remaining > 0) {
                timerJob?.cancel()
                timerJob = null
                remaining = 0
                toast = "已取消倒计时"
            } else {
                remaining = countdownSec
                timerJob = scope.launch {
                    while (remaining > 0) {
                        delay(1000)
                        remaining -= 1
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    timerJob = null
                    shoot()
                }
            }
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            shoot()
        }
    }

    // 音量键快门：只有相机页真正在前台可拍时才接管
    val canShoot = hasCameraPermission && guideShown && resultUri == null &&
        !showHistory && !showLibrary && !showTools && XhsShareBus.sharedUrl == null
    DisposableEffect(canShoot) {
        val listener: (() -> Unit)? = if (canShoot) {
            { handleShutterPress() }
        } else {
            null
        }
        ShutterTrigger.listener = listener
        onDispose { if (canShoot) ShutterTrigger.listener = null }
    }

    // 实时对齐达标自动拍：匹配度 ≥85 且连续保持 1.2 秒后自动按快门；掉到 80 以下重新武装
    val alignGood = alignOn && (alignMatch?.score ?: 0) >= 85
    val hasAlignResult = alignMatch != null || alignPoints != null
    LaunchedEffect(alignOn, alignAutoCapture, alignGood, hasAlignResult, canShoot, capturing) {
        if (!alignOn || !alignAutoCapture) {
            autoShotDone = false
            return@LaunchedEffect
        }
        val score = alignMatch?.score
        if (score != null && score in 1..79) autoShotDone = false
        if (alignGood && !autoShotDone && canShoot && !capturing) {
            delay(1200)
            if (!autoShotDone && alignOn && alignAutoCapture &&
                (alignMatch?.score ?: 0) >= 85 && canShoot && !capturing
            ) {
                autoShotDone = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                shoot()
            }
        }
    }

    BackHandler(enabled = resultUri != null) {
        resultUri = null
    }

    val viewfinderRatio = captureAspect.viewfinderRatio
    val canZoomCamera = !overlay.visible || overlay.locked

    // ---------- 布局 ----------
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        if (!hasCameraPermission) {
            PermissionPrompt(
                onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            Column(Modifier.fillMaxSize()) {
                // 顶部控制区
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Spacer(Modifier.weight(1f))
                    LabeledIcon(
                        icon = Icons.Filled.Tune,
                        label = "工具",
                        active = showTools,
                        onClick = { showTools = true }
                    )
                    LabeledIcon(
                        icon = Icons.Filled.History,
                        label = "历史",
                        active = false,
                        onClick = { showHistory = true }
                    )
                    LabeledIcon(
                        icon = if (torchOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                        label = "手电筒",
                        active = torchOn,
                        onClick = {
                            val cam = camera
                            if (cam != null && !cam.cameraInfo.hasFlashUnit()) {
                                toast = "当前摄像头没有闪光灯"
                            } else {
                                torchOn = !torchOn
                            }
                        }
                    )
                    LabeledIcon(
                        icon = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto
                            ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                            else -> Icons.Filled.FlashOff
                        },
                        label = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> "自动"
                            ImageCapture.FLASH_MODE_ON -> "补光"
                            else -> "闪光"
                        },
                        active = flashMode != ImageCapture.FLASH_MODE_OFF,
                        onClick = {
                            val cam = camera
                            if (cam != null && !cam.cameraInfo.hasFlashUnit()) {
                                toast = "当前摄像头没有闪光灯"
                            } else {
                                flashMode = when (flashMode) {
                                    ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                                    ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                    else -> ImageCapture.FLASH_MODE_OFF
                                }
                                toast = when (flashMode) {
                                    ImageCapture.FLASH_MODE_AUTO -> "拍照闪光：自动"
                                    ImageCapture.FLASH_MODE_ON -> "拍照闪光：开"
                                    else -> "拍照闪光：关"
                                }
                            }
                        }
                    )
                    LabeledIcon(
                        icon = Icons.Filled.Timer,
                        label = when (countdownSec) {
                            3 -> "3秒"
                            10 -> "10秒"
                            else -> "定时"
                        },
                        active = countdownSec > 0,
                        onClick = {
                            countdownSec = when (countdownSec) {
                                0 -> 3
                                3 -> 10
                                else -> 0
                            }
                            if (remaining > 0) {
                                timerJob?.cancel()
                                timerJob = null
                                remaining = 0
                            }
                            toast = when (countdownSec) {
                                0 -> "倒计时已关闭"
                                else -> "倒计时：${countdownSec}秒后自动拍摄"
                            }
                        }
                    )
                }

                // 参考图透明度
                if (refBitmap != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            Icons.Filled.Opacity,
                            contentDescription = "透明度",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        AlphaSlider(
                            overlay = overlay,
                            onCommit = { settings.defaultAlpha = overlay.alpha },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )
                        LabeledIcon(
                            icon = if (overlay.visible) Icons.Filled.Visibility
                            else Icons.Filled.VisibilityOff,
                            label = if (overlay.visible) "隐藏图" else "显示图",
                            active = overlay.visible,
                            onClick = { overlay.visible = !overlay.visible }
                        )
                        LabeledIcon(
                            icon = Icons.Filled.Compare,
                            label = when (alignPreset) {
                                1 -> "左半"
                                2 -> "右半"
                                else -> "居中"
                            },
                            active = false,
                            onClick = {
                                if (previewSize == IntSize.Zero) {
                                    toast = "取景器还没准备好，稍后再试"
                                } else {
                                    alignPreset = (alignPreset + 1) % 3
                                    overlay.rotation = 0f
                                    overlay.visible = true
                                    when (alignPreset) {
                                        0 -> {
                                            overlay.scale = 1f
                                            overlay.offsetX = 0f
                                            overlay.offsetY = 0f
                                        }
                                        1 -> {
                                            overlay.scale = 0.5f
                                            overlay.offsetX = -previewSize.width * 0.25f
                                            overlay.offsetY = 0f
                                        }
                                        else -> {
                                            overlay.scale = 0.5f
                                            overlay.offsetX = previewSize.width * 0.25f
                                            overlay.offsetY = 0f
                                        }
                                    }
                                }
                            }
                        )
                        LabeledIcon(
                            icon = Icons.Filled.RestartAlt,
                            label = "复位",
                            active = false,
                            onClick = { overlay.reset() }
                        )
                    }
                }

                // 取景器
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .clipToBounds()
                        .pointerInput(Unit) {
                            // 点按取景器：对焦 + 测光
                            detectTapGestures { pos ->
                                val cam = camera ?: return@detectTapGestures
                                if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                                focusPoint = Offset(pos.x / size.width, pos.y / size.height)
                                val vw = previewView.width.coerceAtLeast(1)
                                val vh = previewView.height.coerceAtLeast(1)
                                val point = previewView.meteringPointFactory.createPoint(
                                    pos.x / size.width * vw,
                                    pos.y / size.height * vh
                                )
                                val action = FocusMeteringAction.Builder(
                                    point,
                                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                                try {
                                    cam.cameraControl.startFocusAndMetering(action)
                                } catch (e: Exception) {
                                    // 不支持点按对焦的设备忽略
                                }
                            }
                        }
                        .pointerInput(canZoomCamera) {
                            // 参考图隐藏或锁定时：双指缩放相机变焦；参考图可拖时让位给参考图手势
                            if (canZoomCamera) {
                                detectTransformGestures { _, _, zoom, _ ->
                                    val cam = camera ?: return@detectTransformGestures
                                    val maxZoom = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
                                    val next = (zoomRatio * zoom).coerceIn(1f, maxZoom)
                                    zoomRatio = next
                                    try {
                                        cam.cameraControl.setZoomRatio(next)
                                    } catch (e: Exception) {
                                        // ignore
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .aspectRatio(viewfinderRatio)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black)
                            .onSizeChanged { previewSize = it }
                    ) {
                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier.fillMaxSize()
                        )

                        GridOverlay(gridMode, Modifier.fillMaxSize())
                        if (levelOn) {
                            LevelOverlay(Modifier.fillMaxSize())
                        }
                        FocusRing(focusPoint, Modifier.fillMaxSize())
                    }

                    // 参考图叠加层：同几何但不裁剪 —— 可拖到取景框外的黑色区域显示
                    Box(
                        Modifier
                            .aspectRatio(viewfinderRatio)
                            .fillMaxSize()
                    ) {
                        refOriginalImg?.let { original ->
                            ReferenceOverlay(
                                overlay = overlay,
                                original = original,
                                wireframe = refWireframe,
                                skeleton = refSkeleton,
                                contour = refContour,
                                onTap = { overlay.toggleMode() },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // 状态层（对齐骨架/模式标签/评分/倒计时），置于参考图之上
                    Box(
                        Modifier
                            .aspectRatio(viewfinderRatio)
                            .fillMaxSize()
                    ) {
                        if (alignOn) {
                            PoseAlignOverlay(
                                points = alignPoints,
                                score = alignMatch?.score,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        if (refBitmap != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xCC1A1A22),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                            ) {
                                Text(
                                    text = when {
                                        overlay.mode == RefMode.ORIGINAL ->
                                            "原图 · 点按参考图切换" +
                                                (if (overlay.locked) " · 已锁定" else "")
                                        refContour != null || refSkeleton != null ->
                                            "线框 · 人像模式"
                                        refWireframe == null -> "分析中…"
                                        else -> "线框"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // 实时对齐评分胶囊：点按切换「达标自动拍」
                        if (alignOn) {
                            val score = alignMatch?.score
                            val alignText = when {
                                !refAnalyzed -> "对齐：分析参考图中…"
                                refPoints == null -> "对齐：参考图未检测到人物"
                                alignPoints == null -> "对齐：请让参考姿势入镜"
                                score != null ->
                                    "姿势匹配 $score%" + (if (alignAutoCapture) " · 自动拍" else "")
                                else -> "对齐中…"
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (alignAutoCapture) Color(0xCC3A2F12) else Color(0xCC1A1A22),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 46.dp)
                                    .clickable {
                                        alignAutoCapture = !alignAutoCapture
                                        toast = if (alignAutoCapture) {
                                            "达标自动拍已开：匹配度≥85 保持 1.2 秒自动拍摄"
                                        } else {
                                            "达标自动拍已关"
                                        }
                                    }
                            ) {
                                Text(
                                    text = alignText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // 姿势调整建议
                        alignMatch?.let { m ->
                            if (alignOn && m.hints.isNotEmpty()) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 14.dp, start = 8.dp, end = 8.dp)
                                ) {
                                    m.hints.forEach { hint ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xCC1A1A22)
                                        ) {
                                            Text(
                                                hint,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color(0xFFFFD166),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (zoomRatio > 1.02f) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xCC1A1A22),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 10.dp, bottom = 10.dp)
                            ) {
                                Text(
                                    String.format(Locale.US, "%.1fx", zoomRatio),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (capturing) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(44.dp)
                            )
                        }

                        if (remaining > 0) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .pointerInput(Unit) {
                                        // 倒计时期间拦截点击，避免误触参考图模式切换
                                        detectTapGestures { }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "$remaining",
                                        color = Color.White,
                                        fontSize = 88.sp,
                                        style = MaterialTheme.typography.displayLarge
                                    )
                                    Text(
                                        "点快门取消",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }

                // 底部操作区
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp)
                ) {
                    LabeledIcon(
                        icon = Icons.Filled.PhotoLibrary,
                        label = "相册",
                        active = false,
                        onClick = {
                            pickMedia.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    LabeledIcon(
                        icon = Icons.Filled.Collections,
                        label = "素材库",
                        active = false,
                        onClick = { showLibrary = true }
                    )

                    // 快门
                    Box(
                        Modifier
                            .size(78.dp)
                            .border(4.dp, Color.White, CircleShape)
                            .semantics {
                                contentDescription = "快门"
                                role = Role.Button
                            }
                            .clickable(enabled = !capturing, onClickLabel = "拍照") { handleShutterPress() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(if (capturing) Color.Gray else Color.White)
                        )
                    }

                    LabeledIcon(
                        icon = Icons.Filled.Cameraswitch,
                        label = "翻转",
                        active = false,
                        onClick = {
                            lensFront = !lensFront
                            torchOn = false
                        }
                    )
                    LabeledIcon(
                        icon = Icons.Filled.Layers,
                        label = "印参考图",
                        active = compositeOn,
                        onClick = {
                            compositeOn = !compositeOn
                            toast = if (compositeOn) {
                                "印参考图开：拍照时会把参考线叠进成片"
                            } else {
                                "印参考图关：拍出干净照片，不叠加参考线"
                            }
                        }
                    )
                }
            }
        }
    }

    // 工具面板
    if (showTools) {
        CameraToolSheet(
            overlay = overlay,
            transform = refTransform,
            templates = templates,
            onTransformChange = { changeRefTransform(it) },
            onSaveTemplate = { saveTemplate(it) },
            onApplyTemplate = { applyTemplate(it) },
            onDeleteTemplate = { deleteTemplate(it) },
            alignOn = alignOn,
            onAlignOn = { on ->
                alignOn = on
                if (on) {
                    toast = "实时姿势对齐：把参考姿势放进画面即可评分"
                } else {
                    toast = "已关闭实时姿势对齐"
                }
            },
            gridMode = gridMode,
            onGridMode = { gridMode = it },
            levelOn = levelOn,
            onLevelOn = { levelOn = it },
            captureAspect = captureAspect,
            onCaptureAspect = {
                captureAspect = it
                toast = "画幅：${it.label}"
            },
            mirrorFront = mirrorFront,
            onMirrorFront = { mirrorFront = it },
            watermarkOn = watermarkOn,
            onWatermarkOn = { watermarkOn = it },
            highQuality = highQualityComposite,
            onHighQuality = { highQualityComposite = it },
            onDismiss = { showTools = false }
        )
    }

    // 素材库弹窗
    if (showLibrary) {
        LibrarySheet(
            myFiles = myFiles,
            recentFiles = recentFiles,
            favorites = favorites,
            onToggleFavorite = { file ->
                val next = favorites.toMutableSet().apply {
                    if (!add(file.absolutePath)) remove(file.absolutePath)
                }
                favorites = next
                settings.favorites = next
            },
            onUseInspiration = { resName ->
                showLibrary = false
                pendingOverlay = null
                setReferenceFromKey("res:$resName")
            },
            onUseFile = { file ->
                showLibrary = false
                pendingOverlay = null
                setReferenceFromKey("file:${file.absolutePath}")
            },
            onImport = {
                pickMulti.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPasteLink = {
                val url = XhsShareBus.readClipboardXhsUrl(context)
                if (url != null) {
                    XhsShareBus.sharedUrl = url
                } else {
                    toast = "剪贴板没有支持的分享链接：请先在笔记页「分享→复制链接」"
                }
            },
            onExportPack = {
                scope.launch(Dispatchers.IO) {
                    val location = MyLibrary.exportPack(context)
                    withContext(Dispatchers.Main) {
                        toast = if (location != null) {
                            "素材包已导出到 $location"
                        } else {
                            "导出失败：素材库为空或无法写入"
                        }
                    }
                }
            },
            onImportPack = {
                pickPack.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            },
            onDeleteFile = { file ->
                MyLibrary.delete(file)
                myFiles = MyLibrary.list(context)
                val path = file.absolutePath
                if (path in favorites) {
                    favorites = favorites - path
                    settings.favorites = favorites
                }
                val recentKeys = settings.recentRefs
                if ("file:$path" in recentKeys) {
                    settings.recentRefs = recentKeys - "file:$path"
                }
                recentFiles = recentFiles.filterNot { it.absolutePath == path }
            },
            onDismiss = { showLibrary = false }
        )
    }

    // 首次使用引导
    if (hasCameraPermission && !guideShown && resultUri == null) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .pointerInput(Unit) {
                    // 拦截底层控件点击，引导未关闭时不可误操作相机
                    detectTapGestures { }
                },
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.padding(20.dp)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        "快速上手 照样相机",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(10.dp))
                    listOf(
                        "① 拖拽 / 双指缩放参考图，滑杆调透明度；长按参考图临时隐藏对比",
                        "② 点按参考图切换 原图 / 线框；人像显示轮廓+骨架，风景显示线稿",
                        "③ 右上「工具」：翻转/裁剪参考图、锁定位置、存模板、画幅/网格/水平仪、实时姿势对齐",
                        "④ 快门拍照（支持音量键）：参考图可自动对齐评分，达标自动拍；右下「印参考图」决定成片是否叠参考线",
                        "⑤ 复制小红书/抖音/微博/Instagram 链接切回 App 自动提示导入；历史里可复用参考图"
                    ).forEach { tip ->
                        Text(
                            tip,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            settings.guideShown = true
                            guideShown = true
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text("开始使用") }
                }
            }
        }
    }

    // 拍摄结果
    val compareReference = resolveReferenceBitmap(
        overlay.mode, refOriginalImg, refWireframe, refSkeleton, refContour
    )
    resultUri?.let { uri ->
        ResultScreen(
            uri = uri,
            reference = compareReference,
            onRetake = { resultUri = null },
            onDone = { resultUri = null }
        )
    }

    // 拍摄历史：支持复用某张成片用过的参考图
    if (showHistory) {
        HistoryScreen(
            onClose = { showHistory = false },
            onReuseReference = { key, transformCode ->
                showHistory = false
                pendingOverlay = null
                setReferenceFromKey(
                    key,
                    fallbackKey = DEFAULT_REF_KEY,
                    transform = RefTransform.decode(transformCode)
                )
                toast = "已复用该作品使用的参考图"
            }
        )
    }
}

@Composable
private fun PermissionPrompt(onRequest: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(32.dp)
    ) {
        Text(
            "需要相机权限",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "照样相机需要使用相机进行取景拍摄，请在弹窗中允许权限。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRequest) { Text("去授权") }
    }
}

private suspend fun awaitCameraProvider(context: android.content.Context): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                continuation.resume(future.get())
            } catch (e: Exception) {
                continuation.resumeWithException(e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

/** 透明度滑杆单独拆出来：拖动时只重组这一小块，不重组整个相机页 */
@Composable
private fun AlphaSlider(
    overlay: OverlayState,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state = rememberSliderState(overlay.alpha, 0, 0.1f..1f)
    // 外部变化（恢复默认值 / 换参考图重置）时同步给 SliderState
    LaunchedEffect(overlay.alpha) {
        if (state.value != overlay.alpha) state.value = overlay.alpha
    }
    Slider(
        state = state,
        onValueChange = { overlay.alpha = it },
        onValueChangeFinished = onCommit,
        modifier = modifier
    )
}

/** 带文字提示的图标按钮：激活态高亮主题色 */
@Composable
private fun LabeledIcon(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val tint = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(25.dp)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1
        )
    }
}
