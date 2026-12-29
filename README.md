# 照样相机 PoseCam（Android）

[![Release Build](https://github.com/DouyuShinyruo/PoseCam-Android/actions/workflows/release.yml/badge.svg)](https://github.com/DouyuShinyruo/PoseCam-Android/actions/workflows/release.yml)
[![CI](https://github.com/DouyuShinyruo/PoseCam-Android/actions/workflows/ci.yml/badge.svg)](https://github.com/DouyuShinyruo/PoseCam-Android/actions/workflows/ci.yml)

**照着参考图，拍出同款。** 一款"能贴参考图的相机"：把姿势/构图参考图叠在取景器上，
随手拍出同款照片。个人学习项目，灵感来自 iOS 上的同类产品。

## 功能

### 取景与拍摄
- 相机取景：前/后摄、手电筒、拍照闪光（关/自动/开）、拍摄倒计时（3s/10s）、音量键快门
- 点按取景器对焦/测光（带焦点圈）；参考图隐藏或锁定时双指缩放变焦
- 画幅切换：3:4 / 1:1 / 16:9（1:1 由 4:3 居中裁剪，取景器同比例裁切）
- 构图辅助：网格（关 / 三分 / 黄金分割）、水平仪（加速度计横滚角，水平时变绿）
- 前置镜像开关：关闭后预览/成片均不镜像（同步影响合成与对齐方向）

### 参考图叠加
- 拖拽 / 双指缩放旋转 / 透明度 / 隐藏 / 复位 / 双击复位 / 一键 居中·左半·右半 对齐
- **长按参考图临时隐藏**，松手恢复，便于对比构图
- **锁定位置**：锁定后不响应任何手势，防误触
- **参考图调整**（右上「工具」）：水平/垂直翻转、旋转 90°、居中裁剪（原比例→3:4→1:1→4:3）
- **参考图模板**：把参考图 + 调整 + 叠加层位置/缩放/旋转/透明度/模式/锁定存为模板，一键恢复

### 智能线框与实时姿势对齐
- **智能线框**（点按参考图切换 原图/线框）：自动路由——人像显示 分割轮廓+火柴人骨架，
  风景/物体显示 Canny 线稿（自动去纹理噪声）；全部端侧离线
- 线框结果按参考图缓存（LRU，32MB），反复切换素材不重复推理
- **实时姿势对齐**（工具面板开启）：CameraX ImageAnalysis + MediaPipe Pose LIVE_STREAM
  跟踪实时骨架并叠加在取景器上；与参考图关键点比较 8 个关节角度 + 躯干倾角给出 0–100 匹配度，
  给出调整建议（左右移/远近/手臂高低）；**达标自动拍**（匹配度 ≥85 保持 1.2 秒自动按快门，点评分胶囊开关）

### 素材与拍摄历史
- 内置灵感库（街拍/户外/美食/多人/自拍/室内，12 张离线模板）+ 我的素材库
- 相册选图/批量导入改用系统 Photo Picker（最多 30 张，无需存储权限）；星标收藏、「最近使用」横条
- **素材包**：一键导出素材库为 zip 到「下载/PoseCam」；从 zip 导入（防路径穿越、单文件上限 25MB）
- **拍摄历史**：浏览成片与对比图；支持 收藏 / **复用该作品用过的参考图** / **保存未合成的相机原图** / 分享 / 删除

### 链接导入
- 小红书 / 抖音 / 微博 / Instagram：复制链接切回 app 自动弹出导入提示（或素材库「粘贴链接」）
- 内置 WebView 打开页面：自动滚动 + 从 DOM 与页面初始状态 JSON 中提取图片，按图片路径归一化去重并优先高质量变体
- 勾选缩略图后显示下载进度，可随时取消；登录 Cookie 持久化（登录一次后记住）

### 成片与画质
- 「印参考图」开关：开 = 拍照时把参考图按当前变换合成进成片（可选加水印）；关 = 保存相机原始 JPEG（不重压缩、不降分辨率）
- 合成画质：标准（长边 2560）/ 高清（长边 4096）；合成后自动复制相机 EXIF（机型/时间/曝光参数等）
- 结果页：成片 / 参考图左右对比视图；一键生成「参考 vs 成片」对比分享图
- 首次启动有上手引导

## 运行

1. 用 **Android Studio** 打开本文件夹（File → Open）
2. 等待 Gradle Sync 完成
3. 连接手机（开启 USB 调试）→ Run ▶

要求：**JDK 21**（Gradle daemon toolchain 为 21），Android SDK **37.1**（`compileSdk 37` + `compileSdkMinor 1`）。
最低支持 Android 8.0（API 26）。

## 构建

```powershell
.\gradlew.bat assembleDebug        # 调试版（按 ABI 拆分 + universal）
.\gradlew.bat assembleRelease      # 签名正式版（R8 + 资源压缩 + ABI 拆分）
.\gradlew.bat testDebugUnitTest    # 单元测试（28 条）
```

输出都在 `app/build/outputs/apk/<variant>/`：

| 产物 | 大小（参考） | 说明 |
|---|---|---|
| `app-arm64-v8a-release-unsigned.apk` | ~23 MB | 现代真机（推荐） |
| `app-armeabi-v7a-release-unsigned.apk` | ~20 MB | 32 位旧设备 |
| `app-universal-release-unsigned.apk` | ~31 MB | 全 ABI 兜底 |

> Release 开启 R8（`isMinifyEnabled = true` + `isShrinkResources = true`），未使用的 Compose/material-icons 类会被裁掉；
> JNI 规则见 `app/proguard-rules.pro`（MediaPipe/JNI/Protobuf 相关类全部 keep）。
> 内置灵感图的 drawable 通过 `InspirationRepo` 的静态 `R.drawable` 引用，避免被资源压缩器误删。

签名信息在项目根目录 `keystore.properties`（已 gitignore），密钥库为 `app/pose-release.jks`。
**注意保管这两个文件：丢失后无法给同一应用身份发更新。**

## 结构

```text
app/src/main/java/com/posecam/app/
├── MainActivity.kt             入口（音量键快门、剪贴板/分享链接监听）
├── camera/
│   ├── CameraScreen.kt         相机主界面（权限/CameraX 绑定/拍摄/对齐/结果页路由）
│   ├── CameraOverlays.kt       实时骨架、对焦圈、水平仪、网格 Canvas 叠层
│   ├── CameraToolSheet.kt      工具面板（参考图调整/模板 + 相机设置）
│   ├── RefTransform.kt         CaptureAspect / GridMode / RefCrop / RefTransform / RefTemplate
│   ├── ReferenceOverlay.kt     参考图叠加层（手势、长按隐藏、锁定）+ 模式选图规则
│   ├── OverlayState.kt         叠加状态 + 拍摄用快照 OverlaySnapshot
│   ├── CompositeGeometry.kt    取景器 -> 成片坐标换算（纯函数，可单测）
│   ├── Composite.kt            拍照合成（Canvas 绘制 + 水印）
│   └── ShutterTrigger.kt       音量键快门触发器
├── pose/
│   ├── PoseCompare.kt          关节角评分 + 调整建议（纯 Kotlin，可单测）
│   └── PoseAligner.kt          MediaPipe Pose LIVE_STREAM 实时对齐（ImageAnalysis.Analyzer）
├── wireframe/
│   ├── EdgeDetector.kt         线框模式（Canny 风格流水线）
│   ├── PoseSkeleton.kt         骨架/人像轮廓 + 关键点（MediaPipe Pose IMAGE）
│   └── RefArtCache.kt          参考图分析结果 LRU 缓存
├── library/                    内置灵感库 + 我的素材库（收藏/批量导入/素材包）
├── history/HistoryScreen.kt    拍摄历史（MediaStore + ShotStore 元数据操作）
├── xhs/                        链接导入（WebView + DOM/JSON 图片提取）
├── result/ResultScreen.kt      成片预览/对比/分享
├── data/
│   ├── AppSettings.kt          设置持久化（SharedPreferences）
│   ├── ShotRecord.kt           作品元数据编解码（纯 Kotlin，可单测）
│   └── ShotStore.kt            作品元数据存储（filesDir/shots.tsv）
└── util/                       图片解码与 EXIF/后处理/相册保存/对比拼图/分享
```

## 测试

JVM 单元测试覆盖不依赖 Android 框架的纯逻辑（28 条）：

- `XhsLinkTest`：链接提取（小红书/抖音/微博/Instagram、markdown 包裹、短链、查询参数）、图片 URL 归一化去重、Referer 判定
- `PoseCompareTest`：姿势评分（相同姿势满分、抬臂/位移/远近提示、x 镜像、关键点缺失返回 null）
- `RefTransformTest`：参考图后处理与模板的编码/解码往返、非法输入兜底
- `ShotRecordTest`：作品元数据 tsv 编解码、字段清洗、非法行兜底
- `CompositeGeometryTest`：取景器与照片宽高比不一致时的 FILL_CENTER 坐标换算、前置镜像、横图参考 Fit
