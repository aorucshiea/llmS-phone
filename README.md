# llmS-phone

**English** | [中文](#中文)

A minimal **Android** companion for [llmS](https://github.com/aorucshiea/llmS): run llama.cpp **on the phone**, no PC required.

One APK = a chat-first launcher + the official llama.cpp Android arm64 binaries. Open the app and you land in **llama.cpp's official Llama Chat UI**; the left drawer is a model list (not a conversation list), so you can load a GGUF with one tap.

## Status (v0.1.6)

- **Opens straight into chat** — no placeholder page; models auto-load on launch
- **Left drawer = model list**, matching the desktop sidebar: model name, size / quant / GGUF, a load button, and settings at the bottom
- **Official chat UI**: the page is llama.cpp's embedded Llama Chat WebUI, served by the bundled `llama-server` — no custom replacement page
- Pick a `.gguf` via the system file picker (copied into app storage)
- Auto-discovers models in the app's internal `models/` directory
- **Model download**: search Hugging Face (or the hf-mirror mirror), inspect GGUF files and download with progress — LM Studio style
- **Check for updates**: queries GitHub Releases, downloads the new APK in-app and hands it to the system installer; every failure shows an explicit dialog
- Configure context / threads / port
- Start / stop a local llama-server; live log view
- **DSH-style kernel**: everything is a plugin — models, runtime, scheduler, workspace and UI pages; presets plus per-plugin toggles
- **Automation** (interval / daily / weekly / cron) and **workspaces** (SAF folder + per-workspace session filtering)
- **Language**: follow the system, or force Chinese / English in settings
- **Automatic backend**: CPU with big-core affinity (`--cpu-range`) on every phone; devices with **Vulkan 1.2+** offload layers to the GPU (`-ngl 99`, toggle in settings); Vulkan 1.1 / no Vulkan falls back to CPU

**Verified**: v0.1.5 CPU path was verified on the Android emulator (x86_64) and on a real device (iQOO Z3 / V2073A, Android 13, arm64) — install, `llama-server` startup, inference, search → download, update → system installer. v0.1.6 adds the Vulkan backend and big-core scheduling; the build passes and the APK is published, but real-device GPU verification is still pending (the emulator only exposes software Vulkan).

![Official chat UI](docs/chat_official.png)
![Model drawer](docs/drawer.png)
![Streaming reply](docs/chat_reply.png)
![Model download](docs/emu_download.png)
![Update check](docs/update_new.png)
![System installer](docs/update_install.png)

Not included yet: MNN/QNN NPU backends, background service, multi-line routing (desktop only).

## How it works

- Bundles `llama-server` (and its `lib*.so` runtime) from the official llama.cpp release `llama-bXXXXX-bin-android-arm64.tar.gz`
- The loader is packaged as `lib/arm64-v8a/libllama-server.so` so Android extracts it into `nativeLibraryDir` on install
- The app spawns it with `LD_LIBRARY_PATH` pointing at the same directory
- The chat page is llama-server's embedded Llama Chat WebUI, served from `127.0.0.1:<port>/`

## Build

Requirements: JDK 11+, Android SDK (build-tools 35, platform android-36). Gradle is **not** required.

1. Download `llama-bXXXXX-bin-android-arm64.tar.gz` from [llama.cpp releases](https://github.com/ggml-org/llama.cpp/releases) and extract into `vendor/` so that `vendor/llama-bXXXXX/llama-server` exists.
2. Run:

```powershell
pwsh -File build.ps1
```

Output: `build/llmS-phone-0.1.5-universal.apk` (signed with a local debug keystore).

### Optional: x86_64 for emulators

The official llama.cpp release has no x86_64 Android build. To test on an emulator, build it with the NDK (with the official UI embedded):

```powershell
# 1) extract the prebuilt official UI so llama-server embeds it
curl.exe -L -o vendor/llama-bXXXXX-ui.tar.gz `
  https://github.com/ggml-org/llama.cpp/releases/download/bXXXXX/llama-bXXXXX-ui.tar.gz
New-Item -ItemType Directory -Force vendor/src/ui/apps/chat/dist | Out-Null
tar -xzf vendor/llama-bXXXXX-ui.tar.gz -C vendor/src/ui/apps/chat/dist --strip-components=1

# 2) build the server
cmake -S vendor/src -B vendor/build-x86_64 -G Ninja `
  -DCMAKE_TOOLCHAIN_FILE="$env:ANDROID_HOME\ndk\27.2.12479018\build\cmake\android.toolchain.cmake" `
  -DANDROID_ABI=x86_64 -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release `
  -DBUILD_SHARED_LIBS=OFF -DLLAMA_CURL=OFF -DGGML_OPENMP=OFF `
  -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_SERVER=ON `
  -DLLAMA_BUILD_UI=ON
cmake --build vendor/build-x86_64 --target llama-server -j 24
```

Copy the result to `vendor/x86_64/llama-server` (strip it to shrink), then rerun `build.ps1`; the APK becomes universal (`arm64-v8a` + `x86_64`).

## Install

```text
adb install -r build/llmS-phone-0.1.5-universal.apk
```

Or copy the APK to the phone and open it (allow install from unknown sources).

## Notes

- Default APK is `arm64-v8a`; build the x86_64 flavor for emulator testing.
- Models live in the app's internal storage (`/data/data/com.llms.phone/files/models`) and are removed on uninstall.
- The downloader uses `hf-mirror.com` by default (better reachability in China); uncheck "镜像" to use huggingface.co.
- Large models need enough RAM; start with small 4B–8B quantized GGUFs.
- The chat page is llama-server's built-in Llama Chat UI; the app only adds the native top bar and the model drawer.
- The server stops when the app process is killed. A foreground service is planned.

## License

[MIT](LICENSE)

---

## 中文

llmS 的 **Android 最小实现**：不依赖电脑，直接在手机上跑 llama.cpp。

一个 APK = 聊天首屏 + llama.cpp 官方 Android arm64 预编译产物。打开就是 **llama.cpp 官方 Llama Chat 界面**；左侧抽屉是模型列表（不是会话列表），点一下「加载」即可。

## 当前能力（v0.1.6）

- **打开即聊天**：没有空白占位页，启动时自动加载上次使用的模型
- **左侧抽屉 = 模型列表**，对齐桌面版侧栏：模型名、大小 / 量化 / GGUF、加载按钮，底部「设置」
- **官方聊天界面**：页面就是 `llama-server` 内置的 Llama Chat WebUI，不是自定义替代页
- 系统文件选择器选 `.gguf`（复制进应用目录）
- 自动发现应用内部 `models/` 目录里的模型
- **模型下载**：搜索 Hugging Face（或 hf-mirror 镜像）、查看仓库里的 GGUF、带进度下载，类似 LM Studio
- **检查更新**：查询 GitHub Releases，应用内下载新 APK 并拉起系统安装器；网络/解析/下载失败都有明确弹窗
- 设置上下文 / 线程 / 端口
- 启动 / 停止本地 llama-server，实时日志
- **DSH 式内核**：一切皆插件——模型、运行时、调度、工作区、UI 页面都可插拔，支持预设与单插件开关
- **自动化**（间隔 / 每天 / 每周 / cron）与**工作区**（SAF 目录 + 按工作区过滤会话）
- **语言**：跟随系统，或在设置里强制中文 / English
- **自动后端**：所有手机走 CPU 并自动绑大核（`--cpu-range`）；**Vulkan 1.2+** 设备自动 `-ngl 99` 卸载到 GPU（设置里可关）；Vulkan 1.1 或不支持则回退 CPU

**已验证**：v0.1.5 的 CPU 路径在 Android 模拟器（x86_64）和真机 iQOO Z3（V2073A，Android 13，arm64）上验证了安装、`llama-server` 启动、推理、搜索下载，以及「检查更新 → 下载 → 系统安装器」全链路。v0.1.6 增加 Vulkan 后端和大核调度，构建通过并发布 APK，但真机 GPU 效果仍待验证（模拟器只有软件 Vulkan）。

![官方聊天界面](docs/chat_official.png)
![模型抽屉](docs/drawer.png)
![流式回复](docs/chat_reply.png)
![模型下载](docs/emu_download.png)
![检查更新](docs/update_new.png)
![系统安装器](docs/update_install.png)

暂未包含：MNN/QNN NPU 后端、后台服务、多线路（桌面版专属）。

## 原理

- 打包 llama.cpp 官方 `llama-bXXXXX-bin-android-arm64.tar.gz` 里的 `llama-server` 与 `lib*.so`
- 加载器以 `lib/arm64-v8a/libllama-server.so` 形式打包，安装时被解压到 `nativeLibraryDir`
- 启动时把 `LD_LIBRARY_PATH` 指向同一目录
- 聊天页就是 `llama-server` 内置的 Llama Chat WebUI，从 `127.0.0.1:<端口>/` 加载

## 构建

需要 JDK 11+、Android SDK（build-tools 35、platform android-36），**不需要 Gradle**。

1. 从 [llama.cpp releases](https://github.com/ggml-org/llama.cpp/releases) 下载 `llama-bXXXXX-bin-android-arm64.tar.gz`，解压到 `vendor/`，确保存在 `vendor/llama-bXXXXX/llama-server`。
2. 执行：

```powershell
pwsh -File build.ps1
```

产物：`build/llmS-phone-0.1.5-universal.apk`（使用本地 debug keystore 签名）。

### 可选：给模拟器编 x86_64

llama.cpp 官方不提供 Android x86_64 包，需要用 NDK 自己编（并嵌入官方 UI）：

```powershell
# 1) 解压官方 UI，编译时嵌入 llama-server
curl.exe -L -o vendor/llama-bXXXXX-ui.tar.gz `
  https://github.com/ggml-org/llama.cpp/releases/download/bXXXXX/llama-bXXXXX-ui.tar.gz
New-Item -ItemType Directory -Force vendor/src/ui/apps/chat/dist | Out-Null
tar -xzf vendor/llama-bXXXXX-ui.tar.gz -C vendor/src/ui/apps/chat/dist --strip-components=1

# 2) 编译服务端
cmake -S vendor/src -B vendor/build-x86_64 -G Ninja `
  -DCMAKE_TOOLCHAIN_FILE="$env:ANDROID_HOME\ndk\27.2.12479018\build\cmake\android.toolchain.cmake" `
  -DANDROID_ABI=x86_64 -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release `
  -DBUILD_SHARED_LIBS=OFF -DLLAMA_CURL=OFF -DGGML_OPENMP=OFF `
  -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_SERVER=ON `
  -DLLAMA_BUILD_UI=ON
cmake --build vendor/build-x86_64 --target llama-server -j 24
```

把产物放到 `vendor/x86_64/llama-server`（建议 strip 瘦身），再跑 `build.ps1`，APK 会同时包含 `arm64-v8a` 与 `x86_64`。

## 安装

```text
adb install -r build/llmS-phone-0.1.5-universal.apk
```

或把 APK 传到手机直接打开安装（允许未知来源）。

## 说明

- 默认 APK 是 `arm64-v8a`；模拟器需要额外编 x86_64
- 模型存放在应用内部存储（`/data/data/com.llms.phone/files/models`），卸载会删除
- 下载器默认走 `hf-mirror.com`（国内可达性更好），取消勾选「镜像」则用 huggingface.co
- 检查更新访问 GitHub API；首次安装更新需要允许「安装未知应用」
- 大模型需要足够内存，建议先用 4B–8B 的量化 GGUF
- 聊天页是 `llama-server` 自带的 Llama Chat 界面，App 只增加了原生顶栏和模型抽屉
- 应用进程被系统杀掉后服务停止；前台服务在计划中

## 许可

[MIT](LICENSE)
