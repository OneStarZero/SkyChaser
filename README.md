
---

# README.md

```markdown
# SkyChaser

SkyChaser 是一个面向《光遇》（Sky: Children of the Light）的纯原生 Android 视觉辅助工具，包名为 `com.sky.chaser`。

它通过 Android MediaProjection 采集屏幕画面，使用端侧 YOLOv8n 模型进行目标检测，在悬浮层绘制追踪信息，并通过无障碍服务执行自动手势。项目不读取、不修改、不注入游戏内存，不做协议破解，只使用系统公开能力完成“看屏幕 + 点屏幕”的辅助流程。

> 当前版本：`0.0.1-alpha`  
> 最低系统：Android 9（API 28）  
> 架构：`arm64-v8a`  
> 开发方式：纯原生 Android，无 Compose / Material / WebView / Flutter / React Native

---

## 项目定位

SkyChaser 主要解决以下问题：

- 在游戏画面中实时识别蜡烛、金人、花、染料蝴蝶、光之子等目标
- 在悬浮窗中显示识别框、追踪射线、名称、状态和置信度
- 支持 TFLite 与 NCNN 双推理引擎
- 支持自动点火、自动拾取、自动送火等自动化操作
- 在旧设备上尽量维持高采集帧率和可用的检测帧率
- 提供完整可持久化的悬浮窗设置和 Furry 风格自绘 UI

项目坚持以下原则：

- 不使用游戏内存读取、注入、Hook、修改数据包等方案
- 不引入 Compose、Material、WebView、Flutter、React Native 等重框架
- Activity 继承原生 `android.app.Activity`
- 主题使用 `@android:style/Theme.Material.NoActionBar`
- UI 尽量自绘，保持轻量、兼容 Android 9
- 依赖保持极简，仅使用 `org.tensorflow:tensorflow-lite:2.14.0`

---

## 重要声明

1. 本项目仅用于学习、研究和个人辅助，请遵守游戏服务条款。
2. 自动化手势存在账号风险，尤其是自动送火、自动拾取等功能，请自行评估。
3. 无翼账号请务必在首次开启手势注入或金人拾取时选择“无翼账号”，避免误点光翼。
4. 本项目不保证任何账号安全、封号风险或功能永久可用。
5. 游戏 UI 或分辨率变化可能导致坐标偏移，需要调整源码中的布局比例常量。

---

## 核心特性

### 屏幕采集

- 基于 `MediaProjection` + `VirtualDisplay` + `ImageReader` 实时采集
- 支持采集缩放，降低分辨率和性能开销
- `ImageReader` 使用 `acquireLatestImage()` 并立即 `close()`，避免缓冲堆积
- 固定 Bitmap 池，限制同时存活的 Bitmap 数量，减少 GC 与 OOM
- 支持按需取帧 `demandDriven`，检测线程忙时不再每帧拷贝像素
- 检测线程取走当前帧后立即预取下一帧，让采集和推理流水线重叠
- 处理 `MediaProjection.Callback.onStop()`，系统中断时优雅停止并提示
- 悬浮窗在采集期间可保持屏幕常亮，避免息屏导致采集中断
- FPS 浮层同时显示“采集 FPS”和“检测 FPS”

### 双推理引擎

#### TFLite

- 使用 TensorFlow Lite 2.14.0
- 支持 FP32 与 UINT8 输入
- 支持 NCHW / NHWC 输入布局
- 支持 `[1, C, N]` 和 `[1, N, C]` 两种 YOLOv8 输出布局
- 通过 `assets.open()` 流式加载模型，避免 `openFd` 打开压缩 asset 失败
- 预处理使用预分配 `FloatArray` / `FloatBuffer` 批量写入
- INT8 模型使用预分配 `ByteArray` 批量写入
- 输出解码复用候选框数组，避免每帧创建大量对象
- 支持 XNNPACK 和多线程推理
- 检测器 `detect()` / `close()` 加同步保护

#### NCNN

- 使用腾讯 NCNN C++/NDK 原生实现
- CI 构建时从源码编译 `libncnn.a`
- 使用 OpenMP 和 `libomp.so`
- 模型从 assets 同步到私有目录后加载
- `detect()` / `close()` 使用 `@Synchronized` 保护 JNI 调用
- 支持自动扫描 `.param` + `.bin` 模型

### 模型自动扫描

模型文件统一放在 `app/src/main/assets/`，命名规则：

```text
OneStar_YOLOv8n_SkyFurryChase_<类别>.tflite
OneStar_YOLOv8n_SkyFurryChase_<类别>.param
OneStar_YOLOv8n_SkyFurryChase_<类别>.bin
```

例如：

```text
OneStar_YOLOv8n_SkyFurryChase_FP32.tflite
OneStar_YOLOv8n_SkyFurryChase_FP16.tflite
OneStar_YOLOv8n_SkyFurryChase_INT8.tflite
OneStar_YOLOv8n_SkyFurryChase_FP32_NCNN.param
OneStar_YOLOv8n_SkyFurryChase_FP32_NCNN.bin
```

`ModelAssets` 会自动扫描 assets 根目录，按类别聚合 TFLite 和 NCNN 模型，并在设置页显示模型大小、当前选中状态和描述。

`noCompress` 已包含：

```kotlin
noCompress += listOf("tflite", "param", "bin")
```

### 类别识别

当前默认 7 类顺序与训练时的 `sky_data.yaml` 对应：

| classId | 原始名 | 显示名 |
|---|---|---|
| 0 | dark_child | 小黑 |
| 1 | dye_flower | 染料花 |
| 2 | normal_flower | 普通花 |
| 3 | red_candle | 红蜡烛 |
| 4 | sky_child | 光之子 |
| 5 | white_candle | 白蜡烛 |
| 6 | wing_light | 金人 |

同时兼容单类 `person` 模型：

- `ClassConfig` 从 `assets/sky_data.yaml` 的 `names` 段读取类别
- `person` / `player` 会显示为“玩家”
- 自动送火同时支持 `sky_child`、`dark_child` 和 `person` 作为人物位置来源
- 类别开关、阈值、最大目标数都可以在悬浮窗设置里调整

蜡烛状态规则：

- 红蜡烛 / 白蜡烛 / 季节蜡烛：已点燃 / 未点燃 / 已收集
- 金人：可收集
- 染料蝴蝶 / 染料花 / 普通花 / 光之子：不附加额外状态

### 目标跟踪与绘制

- `SimpleTracker` 基于 IOU 匹配 + 速度预测
- 检测线程更新轨迹，主线程使用 `Choreographer` 以约 60Hz 预测位置
- 所有目标绘制追踪线，主目标高亮，其余半透明
- 支持绘制边界框、射线、名称、状态、置信度
- 射线锚点可配置高度
- 目标标签自动避让屏幕边缘和状态栏
- 主目标增加柔和光晕圆，框体为圆角描边
- 类别颜色区分，主目标加粗

### 悬浮窗

- Furry 悬浮球：透明底 + 图片，无边框
- 主面板：采集开关、自动送火、手势注入开关、设置入口
- 设置面板：自绘 UI，支持动画、圆角卡片、渐变按钮、滑动条、动画开关
- 支持拖动球、主面板标题、设置面板标题
- 支持面板不透明度调节
- 自动送火运行期间自动隐藏主面板、悬浮球、识别层和 FPS 浮层，只保留“停止自动送火”按钮
- 自动送火结束或手动停止后恢复悬浮球
- 支持缩放淡出动画、按压回弹动画、弹窗淡入动画

### 自动手势

无障碍服务 `SkyAccessibilityService` 提供：

- 点击
- 长按
- 滑动
- 返回
- Home

`AutoGestureController` 按类别和状态执行自动操作：

- 金人：可收集时点击，无翼账号禁用
- 蜡烛：未点燃时点击
- 染料蝴蝶：自动点击
- 大花：自动点击

优先级：

```text
金人 100 > 蜡烛 80 > 染料蝴蝶 60 > 大花 50
```

其他保护：

- 同位置冷却
- 全局点击冷却
- 连续无目标一定时间后尝试右上角双击回遇境
- 自动送火运行时自动手势暂停，避免冲突
- 所有手势节奏由 `SLOW_FACTOR` 统一放慢，便于在旧设备上稳定触发

### 无翼账号保护

`OverlaySettings.winglessAccount` 用于标记无翼账号。

开启“手势注入”或“自动拾取：金人”时，会弹出高危确认：

- 选择“无翼账号”：关闭全部金人拾取并隐藏金人开关
- 选择“不是无翼账号”：允许拾取金人

设置页提供“切换了账号？关闭金人拾取并重新确认”入口。

### 自动送火（StarChartAutoLight）

自动送火由 `StarChartAutoLight` 统一实现，不再单独维护 `AutoSendFire`。

流程：

1. 用户先打开好友列表并切到第一页
2. 开启自动送火前要求：
   - 无障碍服务已开启
   - 采集已开启
3. 启动后自动隐藏悬浮窗、悬浮球、识别层和 FPS 浮层，只保留“停止自动送火”按钮
4. 按 3 列 × 5 行、列优先遍历好友格子
5. 点击好友，等待 7 秒
6. 从检测结果中查找 `sky_child` / `dark_child` / `person`
7. 根据光之子框计算点火标志位置，默认在框上方；右侧框上边缘可通过偏移常量微调
8. 点击点火标志，等待 2 秒
9. 执行返回，等待后处理下一个好友
10. 一页处理完点击右侧圆形翻页按钮
11. 未检测到光之子时判断到达好友列表末尾并停止
12. 支持最大页数保护、手动停止、自动结束回调

可调参数位于 `StarChartAutoLight.kt`：

```kotlin
private val GRID_COL_X_RATIOS = floatArrayOf(0.27f, 0.49f, 0.70f)
private val GRID_ROW_Y_RATIOS = floatArrayOf(0.302f, 0.414f, 0.527f, 0.641f, 0.755f)
private const val PAGE_NEXT_X_RATIO = 0.975f
private const val PAGE_NEXT_Y_RATIO = 0.50f
private const val FIRE_X_BIAS = 0.0f
private const val FIRE_Y_BIAS = 0.025f
```

如果实际设备分辨率或游戏版本导致位置偏移，只需要调整这些比例常量。

### Furry 风格 UI

- `FurryBackgroundView`：随机 Furry 背景图、渐变、星点、爪印、柔和光晕
- `IconView`：自绘图标，复用 Path/RectF，减少绘制分配
- `UiKit`：渐变按钮、圆角卡片、状态 pill、动画开关、渐变滑块、自绘弹窗
- `Theme`：统一配色、圆角、时长 token
- `MainActivity`：状态卡片、权限提示、引擎选择、启动入口、使用步骤
- `SettingsActivity`：权限管理、模型选择、缓存清理、更新检查、项目地址

### 日志与崩溃记录

- 全局日志：`Android/data/com.sky.chaser/files/SkyFurryChaser/app.log`
- 单文件超过 2MB 自动轮转为 `app.log.old`
- `AppLogger` 使用线程安全的日期格式化
- `SkyApp` 注册全局未捕获异常处理器
- 启动时记录机型、Android 版本、SDK、ABI
- TFLite 检测错误记录到 `detect.log`
- 设置页支持清除缓存与检测日志
- 不使用每帧日志，避免影响检测性能

### 更新检查

- 通过 GitHub Releases API 检查最新版本
- 版本号比较只比较数字段，忽略 `alpha` / `beta` 等后缀
- 有更新时跳转浏览器下载
- 并发检查保护，避免重复请求

---

## 系统架构

```text
MediaProjection
      │
      ▼
VirtualDisplay + ImageReader
      │  60fps 采集回调，按需转 Bitmap
      ▼
ScreenCaptureManager
      │  CaptureFrame
      ▼
SkyChaserService
      │  pendingFrame / 预取下一帧
      ▼
detectExecutor 单线程
      │
      ├── TfliteDetector
      │       └── YOLOv8n .tflite
      │
      └── NcnnDetector
              └── JNI → libncnn.a
      │
      ▼
SimpleTracker
      │  轨迹更新 + 速度预测
      ├── Choreographer 60Hz predict
      │       └── OverlayController → OverlayView
      │
      ├── AutoGestureController → SkyAccessibilityService
      │
      └── StarChartAutoLight → 点击 / 返回 / 翻页 / 点火
```

---

## 目录结构

```text
app/src/main/java/com/sky/chaser/
├── SkyApp.kt
├── capture/
│   ├── CaptureFrame.kt
│   ├── ClassConfig.kt
│   ├── DetectionResult.kt
│   ├── ModelAssets.kt
│   ├── NcnnDetector.kt
│   ├── ScreenCaptureManager.kt
│   ├── SimpleTracker.kt
│   └── TfliteDetector.kt
├── core/
│   ├── AppLogger.kt
│   ├── Engine.kt
│   ├── FpsOverlayView.kt
│   ├── FurryBackgroundView.kt
│   ├── IconView.kt
│   ├── OverlaySettings.kt
│   ├── SafeArea.kt
│   ├── Theme.kt
│   └── UiKit.kt
├── gesture/
│   ├── AutoGestureController.kt
│   ├── SkyAccessibilityService.kt
│   └── StarChartAutoLight.kt
├── nativebridge/
│   └── NcnnBridge.java
├── overlay/
│   ├── FloatMenuView.kt
│   ├── OverlayController.kt
│   └── OverlayView.kt
├── permission/
│   ├── PermissionChecker.kt
│   └── PermissionState.kt
├── service/
│   └── SkyChaserService.kt
├── ui/
│   ├── MainActivity.kt
│   └── SettingsActivity.kt
└── update/
    └── UpdateChecker.kt
```

资源：

```text
app/src/main/assets/
├── sky_data.yaml
├── OneStar_YOLOv8n_SkyFurryChase_FP32.tflite
├── OneStar_YOLOv8n_SkyFurryChase_NCNN.param
└── OneStar_YOLOv8n_SkyFurryChase_NCNN.bin

app/src/main/res/drawable-nodpi/
├── furry_bg_01.webp
├── furry_bg_02.webp
└── furry_bg_03.webp

app/src/main/res/drawable/
└── ic_floating_ball.webp
```

---

## 权限说明

| 权限 | 用途 |
|---|---|
| `INTERNET` | 检查更新、访问 GitHub Releases |
| `SYSTEM_ALERT_WINDOW` | 显示悬浮球、控制面板、识别层、FPS 浮层 |
| `FOREGROUND_SERVICE` | 保持采集和悬浮窗服务运行 |
| `POST_NOTIFICATIONS` | 前台服务通知（Android 13+ 需要） |
| 无障碍服务 | 执行点击、长按、滑动、返回、Home |
| MediaProjection 授权 | 屏幕画面采集 |

应用不申请存储、通讯录、定位、相机、麦克风等权限。

---

## 构建环境

### 本地环境

- JDK 17
- Gradle 8.7
- Android Gradle Plugin 8.5.2
- Kotlin 2.0.21
- Android NDK 26.1.10909125
- CMake 3.22.1
- `compileSdk 34`
- `minSdk 28`
- `targetSdk 28`
- ABI：`arm64-v8a`

### 本地构建

```bash
cd ~/SkyChaser
./gradlew :app:assembleRelease
```

Termux 环境也可以使用 `~/ba` 本地打包脚本。

### GitHub Actions

工作流文件：

```text
.github/workflows/release.yml
```

触发条件：

- `workflow_dispatch`
- push 到 `main`
- push `v*` tag

CI 流程：

1. 安装 JDK 17
2. 安装 NDK 26.1.10909125
3. 从源码编译 ncnn
4. 复制 `libncnn.a` 和头文件到 `app/src/main/cpp/ncnn/arm64-v8a/`
5. 打包 `libomp.so` 和 `libc++_shared.so`
6. 使用 Secrets 中的 keystore 签名
7. 执行 `assembleRelease`
8. 上传单个 universal APK artifact

需要的 Secrets：

```text
KEYSTORE_BASE64
KEYSTORE_PASSWORD
KEY_ALIAS
KEY_PASSWORD
```

---

## 使用指南

### 1. 安装

下载 Release APK 安装到 Android 9 及以上的 `arm64-v8a` 设备。

### 2. 授予权限

依次在设置页授予：

1. 悬浮窗权限
2. 通知权限
3. 屏幕捕获授权
4. 无障碍服务（手势注入 / 自动送火需要）
5. 后台保活 / 关闭电池优化（OPPO ColorOS 等系统建议开启）

### 3. 启动识别

1. 打开 SkyChaser
2. 选择识别引擎：TFLite 或 NCNN
3. 点击“启动悬浮窗与识别”
4. 授权屏幕捕获
5. 在游戏中点击悬浮球打开控制面板
6. 开启采集

### 4. 调整设置

悬浮窗设置中可调整：

- 识别引擎
- 自动点火、自动拾取、自动送火
- 绘制边界框、射线、名称、状态
- 采集缩放
- 置信度阈值
- IOU 阈值
- 射线锚点高度
- 最大目标数
- 面板不透明度
- 类别显示开关
- 无翼账号保护

### 5. 自动送火

1. 先在游戏中打开好友列表，切到第一页
2. 确认采集已开启、无障碍服务已开启
3. 点击主面板“自动送火”
4. 确认提示
5. 悬浮窗自动隐藏，只留下“停止自动送火”按钮
6. 等待自动流程完成，或点击停止按钮提前结束
7. 结束后悬浮球自动恢复

---

## 性能优化说明

当前性能优化包括：

- `ImageReader` 使用 `acquireLatestImage()`，避免排队
- 固定 Bitmap 池，避免每帧 `createBitmap`
- 按需取帧，避免检测线程忙时重复拷贝
- 检测线程预取下一帧，采集与推理流水线重叠
- 主线程使用 `Choreographer` 约 60Hz 做追踪预测
- `SimpleTracker` 复用匹配标记数组，减少检测线程分配
- `OverlayView` 缓存状态栏高度，复用 Paint，减少绘制分配
- `TfliteDetector` 预分配输入输出缓冲、候选框数组
- FP32 输入使用 `FloatArray` + `FloatBuffer` 批量写入
- INT8 输入使用 `ByteArray` 批量写入
- TFLite 使用 XNNPACK 与多线程推理
- 取消每 30 帧写检测日志的磁盘 IO
- UI 自绘控件复用 Path / RectF / Shader
- 背景图使用缓存渐变和缓存 Shader
- 悬浮层开启硬件加速
- 使用 `largeHeap` 降低大模型加载 OOM 风险
- 原生库 `useLegacyPackaging = false`，直接从 APK 加载

需要说明的是：TFLite FP32 640×640 YOLOv8n 在骁龙 660 这类设备上属于算力瓶颈，Java 层优化无法突破模型推理本身的耗时。如果需要更高检测帧率，建议导出 INT8 或更低分辨率模型。

---

## 日志与问题排查

### 日志位置

```text
/storage/emulated/0/Android/data/com.sky.chaser/files/SkyFurryChaser/app.log
/storage/emulated/0/Android/data/com.sky.chaser/files/detect.log
```

### 常见问题

**TFLite 报错 `probably compressed`**

已通过流式读取 asset 修复。如果仍出现，检查 `app/build.gradle.kts` 是否包含：

```kotlin
androidResources {
    noCompress += listOf("tflite", "param", "bin")
}
```

**NCNN 初始化失败**

- 检查 `libncnn.so` / `libomp.so` / `libc++_shared.so` 是否打包进 APK
- 检查 `.param` 和 `.bin` 是否成对存在
- 检查模型命名是否以 `OneStar_YOLOv8n_SkyFurryChase_` 开头

**采集一段时间后停止**

- 检查是否锁屏、系统截屏/录屏导致 MediaProjection 被停止
- 检查 OPPO / vivo / 小米等系统是否冻结后台服务
- 在设置页打开“后台保活”，关闭电池优化
- 自动送火运行期间屏幕保持常亮

**自动送火位置不准**

调整 `StarChartAutoLight.kt`：

- 好友列位置：`GRID_COL_X_RATIOS`
- 好友行位置：`GRID_ROW_Y_RATIOS`
- 翻页按钮：`PAGE_NEXT_X_RATIO` / `PAGE_NEXT_Y_RATIO`
- 点火标志：`FIRE_X_BIAS` / `FIRE_Y_BIAS`
- 等待时间：`OPEN_FRIEND_WAIT_MS` / `FIRE_TAP_WAIT_MS` / `EXIT_WAIT_MS`

**自动手势不触发**

- 确认采集已开启
- 确认无障碍服务已连接
- 确认识别引擎输出类别正确
- 确认设置中对应类别的自动动作已开启

**自动送火中途停止**

- 未检测到光之子会被认为到达好友列表末尾
- 检查当前模型是否识别 `sky_child` / `person`
- 检查采集是否正常运行
- 检查屏幕方向与坐标常量是否匹配

---

## 兼容性

- Android 9（API 28）及以上
- 仅支持 `arm64-v8a`
- 推荐设备：骁龙 660 及以上，6GB 内存及以上
- OPPO ColorOS 等国产系统需要手动允许后台运行、悬浮窗、后台弹出界面、电池不优化
- 如果设备仍为 Android 8.1 或更低，由于 `minSdk = 28`，无法安装

---

## 开发约定

- 不引入 Compose、Material、WebView、Flutter、React Native
- 不增加不必要的第三方依赖
- 保留原生 Activity 与原生 Notification
- 保持 Android 9 兼容，不使用高于 API 28 的非必要 API
- UI 使用 `Theme` + `UiKit` 自绘体系
- 每帧路径避免 `new` 大量临时对象
- native 检测调用必须同步保护
- 自动手势逻辑必须考虑无翼账号安全
- 自动送火与自动手势互斥
- 所有用户可见弹窗统一使用 `UiKit` 自绘 Dialog
- 新增设置必须写入 `OverlaySettings` 并支持持久化

---

## 训练仓库

模型训练与导出位于：

```text
OneStarZero/SkyChaserTrain
```

使用 YOLOv8n，导出 TFLite FP32 / INT8、NCNN、ONNX、TorchScript、OpenVINO、TF.js、CoreML 等格式。

---

## 致谢

- TensorFlow Lite
- Tencent ncnn
- Ultralytics YOLOv8
- Android MediaProjection / AccessibilityService
- 所有测试与反馈的玩家

---

## License

使用、分发或二次开发前请先确认仓库许可状态。
```

---

# GitHub Release 0.0.1 介绍

```markdown
# SkyChaser v0.0.1-alpha

SkyChaser 首个公开测试版本。

这是一个纯原生 Android 的《光遇》视觉辅助工具：通过 MediaProjection 采集屏幕画面，使用 YOLOv8n 在端侧实时检测目标，在悬浮层绘制识别结果，并通过无障碍服务执行点击、拾取、自动送火等辅助操作。

本项目不读取、不修改、不注入游戏内存，只使用 Android 系统公开能力完成“识别屏幕 + 模拟手势”。

## 新增功能

### 屏幕采集

- MediaProjection + VirtualDisplay + ImageReader 实时采集
- 支持采集缩放
- 60fps 采集回调
- 按需取帧与下一帧预取，采集和推理流水线重叠
- 固定 Bitmap 池，降低 GC 与 OOM 风险
- 系统中断采集时优雅停止并提示

### 双推理引擎

- TFLite 2.14.0 引擎
- NCNN 原生引擎（C++ / NDK / OpenMP）
- 自动扫描 `OneStar_YOLOv8n_SkyFurryChase_*` 模型
- 设置页支持切换 TFLite / NCNN 模型
- 支持 FP32、FP16、INT8 模型文件
- 支持压缩 assets 模型流式加载

### 目标识别

- 默认 7 类：小黑、染料花、普通花、红蜡烛、光之子、白蜡烛、金人
- 兼容单类 `person` 模型
- 支持置信度、IOU、最大目标数、类别开关
- 蜡烛状态：已点燃 / 未点燃 / 已收集
- 金人状态：可收集

### 追踪与绘制

- IOU 追踪 + 速度预测
- 60Hz Choreographer 平滑预测
- 所有目标绘制追踪线，主目标高亮
- 支持边界框、名称、状态、置信度
- 射线锚点高度可调
- 标签自动避让屏幕边缘与状态栏
- FPS 浮层同时显示采集 FPS 和检测 FPS

### 悬浮窗与 UI

- Furry 悬浮球
- 主控制面板
- 自绘设置面板
- 渐变按钮、圆角卡片、状态 pill、动画开关、渐变滑块
- 自定义弹窗
- Furry 随机背景
- 拖动、缩放淡出、弹窗淡入动画
- 面板不透明度调节
- 自动送火期间自动隐藏悬浮窗并保留停止按钮

### 手势注入

- 无障碍服务支持点击、长按、滑动、返回、Home
- 自动点火、自动拾取金人、自动拾取大花、自动拾取染料蝴蝶
- 优先级：金人 > 蜡烛 > 染料蝴蝶 > 大花
- 同位置冷却、全局冷却
- 连续无目标尝试右上角双击回遇境
- 所有手势节奏支持统一放慢
- 自动送火期间自动暂停普通自动手势

### 无翼账号保护

- 首次开启手势注入或金人拾取时弹出高危确认
- 无翼账号自动关闭金人拾取
- 设置页提供“切换了账号”重新确认入口

### 自动送火

- 3 列 × 5 行列优先好友列表遍历
- 点开好友等待 7 秒
- 通过模型检测光之子 / 人物位置
- 自动计算点火标志位置并点击
- 点击后等待 2 秒
- 返回并处理下一个好友
- 页面结束点击右侧按钮翻页
- 自动隐藏悬浮窗、识别层、FPS 浮层
- 保留“停止自动送火”按钮
- 结束或停止后自动恢复悬浮球
- 最大页数保护，未检测到光之子时自动结束

### 日志与更新

- 全局 `app.log` 日志，2MB 自动轮转
- 全局未捕获异常处理器
- 记录设备型号、Android 版本、SDK、ABI
- 检测错误写入 `detect.log`
- 清除缓存功能
- GitHub Releases 更新检查

## 安装

1. 下载 `SkyChaser-0.0.1-alpha.apk`
2. 安装到 Android 9 及以上的 `arm64-v8a` 设备
3. 打开应用，授予悬浮窗和通知权限
4. 授权屏幕捕获
5. 如需手势注入或自动送火，开启无障碍服务
6. 建议在 OPPO / vivo / 小米等系统上关闭电池优化并允许后台运行

## 使用自动送火

1. 打开采集
2. 打开光遇好友列表并切到第一页
3. 点击悬浮窗“自动送火”
4. 确认后悬浮窗自动隐藏，只保留“停止自动送火”
5. 自动流程结束后悬浮球恢复

如果点火位置或好友格子位置有偏差，可在 `StarChartAutoLight.kt` 中调整：

```kotlin
GRID_COL_X_RATIOS
GRID_ROW_Y_RATIOS
PAGE_NEXT_X_RATIO
PAGE_NEXT_Y_RATIO
FIRE_X_BIAS
FIRE_Y_BIAS
```

## 兼容性说明

- 最低 Android 9（API 28）
- 仅支持 `arm64-v8a`
- 推荐骁龙 660 / 6GB 内存及以上设备
- TFLite FP32 640 模型在旧设备上推理较慢，建议使用 INT8 模型提升检测帧率
- 国产系统可能后台冻结服务，请手动开启后台保活
- 系统截屏、录屏、锁屏可能导致 MediaProjection 中断，需要重新开启采集

## 已知限制

- 游戏 UI 或分辨率变化可能需要调整自动送火坐标常量
- 自动送火依赖模型稳定识别 `sky_child` 或 `person`
- 部分系统无障碍手势与悬浮窗存在兼容差异
- 自动手势存在账号风险，请谨慎使用
- 当前未开启 R8 混淆，APK 体积相对较大

## 风险提示

本项目仅用于学习、研究和个人辅助。使用自动化手势可能违反游戏服务条款并带来账号风险。无翼账号请务必开启无翼保护。开发者不承担账号安全、封号或数据损失责任。
```