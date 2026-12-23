<div align="center">

# KabeStudio

**专为动漫插画打造的安卓原生壁纸精修与本地 AI 超分工作室**

[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Release](https://img.shields.io/github/v/release/luckyyjdev/KabeStudio?color=8B7BFF&label=Download%20APK)](https://github.com/luckyyjdev/KabeStudio/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![ncnn](https://img.shields.io/badge/AI%20Upscale-ncnn%20%2B%20Vulkan-FF6B6B)](https://github.com/Tencent/ncnn)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

<br/>

**[⬇️ 前往 Releases 直接下载正式版 APK (v1.0.4)](https://github.com/luckyyjdev/KabeStudio/releases/latest)**

</div>

---

## 📸 界面预览

| 首页与壁纸项目 | 壁纸调色与模拟桌面预览 | 构图裁剪与无缝延展 | 本地 Vulkan AI 超分 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home_v3.png" width="210" alt="KabeStudio 首页与壁纸项目"/> | <img src="docs/screenshots/editor_adjust_v2.png" width="210" alt="壁纸调色与模拟桌面预览"/> | <img src="docs/screenshots/editor_crop.png" width="210" alt="构图裁剪与无缝延展"/> | <img src="docs/screenshots/editor_upscale.png" width="210" alt="本地 Vulkan AI 超分"/> |

---

## ✨ 为什么做 KabeStudio？

很多精美的动漫插画直接设为手机壁纸时，往往因为**画面过亮、色彩太花、构图比例不匹配或原图分辨率不够**，导致桌面 App 图标文字和锁屏时间难以看清。

**KabeStudio** 是一款核心功能 **100% 本地离线运行**的原生安卓壁纸精修 App（选图、壁纸化调色、模拟桌面预览、无缝延展构图、本地 Vulkan GPU 动漫超分与一键应用均完全离线，不上传任何图片；仅“关于”页手动点击检查更新时会访问 GitHub Releases API）。

---

## 🚀 核心功能

### 1. 壁纸专属视觉调整（实时 60/120fps 预览）
* **基础调色**：亮度、对比度（拉低更灰柔）、饱和度、色温（冷/暖微调）。
* **壁纸级压暗**：暗色遮罩（Dim Overlay）、**四周暗角（Vignette）**、**顶部/底部渐变压暗**（可独立调强度与高度，专门压暗状态栏/时间与 Dock 栏，保留中间人物通透）。
* **轻微高斯模糊**：微虚化背景，让桌面图标文字瞬间浮现。
* **壁纸风格预设**：内置 7 套精选预设（原图、柔和护眼、暗黑深邃、上下压暗、柔焦背景、低饱和高级、通透锁屏），支持保存与管理自定义预设。

### 2. 所见即所得的预览体验
* **模拟桌面 / 锁屏预览**：一键切换 `桌面·白字 / 桌面·黑字 / 锁屏预览 / 纯净预览`，实时检验图标文字可读性。
* **撤销 / 重做（Undo / Redo）**：顶部工具栏支持最多 40 步撤销与重做，并自动合并连续滑块与拖动手势。
* **独立按住对比原图**：顶部工具栏专属对比按钮，不与画布拖动手势冲突；全链路高清预览代理（Preview Proxy）确保超分大图依然流畅无卡顿。
* **三分法九宫格参考线**：单指拖动或双指缩放时自动淡入，松手自动淡出；双击画布一键居中复位。

### 3. 智能构图裁剪与无缝画布延展
* **自动适配本机屏幕比例**，支持 `本机屏幕`、`原图`、`9:16`、`3:4`、`4:3`、`16:9`、`1:1`、`宽屏滚动`、`旋转 90°` 与 `水平镜像`。
* **无黑边几何拖动约束**：「裁切填满」模式下严格按图片与画布的几何比例限制缩放与平移边界，彻底杜绝黑边。
* **无缝画布延展（无硬边界）**：
  * **镜像柔化**：`TileMode.MIRROR` 四向镜像延展 + 强柔焦 + 15% 宽范围透明羽化融合（`DST_IN`），彻底消除拼接硬边。
  * **氛围溶解**：采样原图四边真实原色铺底（旋转后自动对齐对应边缘色），宽羽化自然溶解进氛围渐变背景。

### 4. 本地离线 AI 动漫超分（ncnn + Vulkan GPU 加速）
* **内置二次元专用模型**（完全离线，无需联网）：
  * **Real-ESRGAN**（`realesr-animevideov3-x2` / `x4`）：锐利去噪、线条清晰。
  * **Real-CUGAN 保守**（`up2x-conservative`）：保留插画原始笔触，几乎无涂抹感。
  * **Real-CUGAN 降噪**（`up2x-denoise2x`）：强力去除压缩伪影，净线修复。
* **智能免折腾操控**：
  * 模型与倍率（`2x` / `4x`）解耦独立选择，支持切换 `Vulkan GPU` / `CPU` 并自动持久化偏好。
  * **自适应分块与自动降级**：根据设备物理与可用内存自动选择最优分块，无需手动调节；低内存或驱动异常时自动降档并无缝回退 CPU。
  * **屏幕清晰度标尺与超 8K 提醒**：自动对比本机屏幕给出 `已达本机超清 ✓` / `建议开 4x` 提示；输出长边超过 8K 时自动弹出确认提醒，并在最终成图导出时保留至多 8K 超清分辨率。
* **实时 ETA、对比与持久化**：推理中实时显示进度与 **Tile 级剩余耗时（ETA）**，支持中途一键取消；完成后自动持久化超分结果到壁纸项目库，支持画布左右滑动分屏对比，并可一键保存超分极清原画。

### 5. 壁纸项目管理 & 系统壁纸直达
* **无损项目管理库**：无损保存所有导入原图与调色缩略图（内置 LRU 内存缓存，流畅滚动），支持搜索、筛选（全部 / 已置顶 / 已调色）、重命名、置顶收藏、复制副本与随时恢复继续精修。
* **系统 Photo Picker 与分享直达**：使用免权限系统相册选择器（`PickVisualMedia`），并支持从 Pixiv、图库、浏览器直接「分享 → KabeStudio」单次流式导入。
* **系统壁纸预览并设置**：自动识别小米 / HyperOS 设备优先拉起 HyperOS 原生壁纸预览页，其他设备自动走安卓原生壁纸设置页，同时提供快捷一键设壁纸与极速高清 JPEG / 无损 PNG 相册导出。

---

## 🛠️ 技术栈

| 层级 | 技术方案 |
| :--- | :--- |
| 语言与异步 | Kotlin 2.3 + Coroutines + Flow |
| UI 框架 | Jetpack Compose + Material 3（Dark-First Studio 暗色工作室风格） |
| 图像处理 | Compose Canvas / Android Canvas + ColorMatrix + `BitmapShader(MIRROR)` + `DST_IN` 羽化 + StackBlur |
| 本地 AI 超分 | **Tencent ncnn + Vulkan**（C++17 / JNI / Android NDK r29 / CMake 3.31） |
| 数据持久化 | Jetpack DataStore + kotlinx.serialization + MediaStore / FileProvider |
| 系统要求 | Android 8.0 (API 26) ~ Android 16 (API 36) |

---

## 📦 从源码构建

### 环境要求
* JDK 17+
* Android SDK 36 & Build-Tools 36.x
* Android NDK `29.0.14206865` & CMake `3.31.6`

### 1. 克隆仓库
```bash
git clone https://github.com/luckyyjdev/KabeStudio.git
cd KabeStudio
```

### 2. 下载并放置 `ncnn` Android Vulkan 共享库
由于预编译 `.so` 动态库体积较大，未直接提交至 Git 仓库。请从 [Tencent/ncnn Releases](https://github.com/Tencent/ncnn/releases) 下载 `ncnn-*-android-vulkan-shared.zip`，解压后按以下目录结构放置：

```text
app/src/main/cpp/ncnn-android-vulkan/
├── arm64-v8a/
└── armeabi-v7a/

app/src/main/jniLibs/
├── arm64-v8a/libncnn.so
└── armeabi-v7a/libncnn.so
```

> 超分模型文件（Real-ESRGAN & Real-CUGAN `.param`/`.bin`）已直接内置在 `app/src/main/assets/models/` 中，无需额外下载。

### 3. 编译 APK
```bash
# 编译 Debug 版
./gradlew assembleDebug

# 运行单元测试
./gradlew testDebugUnitTest

# 编译 Release 优化版（启用 R8 混淆与资源压缩）
# 需先在 local.properties 或环境变量中配置 RELEASE_STORE_FILE / RELEASE_STORE_PASSWORD / RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD
./gradlew assembleRelease
```

---

## 🙏 致谢

* [Tencent/ncnn](https://github.com/Tencent/ncnn) — 卓越的移动端神经网络前向计算框架
* [xinntao/Real-ESRGAN](https://github.com/xinntao/Real-ESRGAN) — 动漫超分模型 `realesr-animevideov3`
* [nihui/realcugan-ncnn-vulkan](https://github.com/nihui/realcugan-ncnn-vulkan) — 二次元插画超分模型 `Real-CUGAN`

---

## 📄 开源协议

本项目基于 [MIT License](LICENSE) 开源。
