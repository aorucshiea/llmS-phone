# llmS-phone

**English** | [中文](#中文)

A minimal **Android** companion for [llmS](https://github.com/aorucshiea/llmS): run llama.cpp **on the phone**, no PC required.

One APK = a tiny launcher UI + the official llama.cpp Android arm64 binaries. Pick a GGUF, start a local `llama-server`, and chat through its built-in web UI.

## Status (v0.1.3)

- **Chat is the launch screen**; the "设置" button opens the control page (model / server / logs / updates)
- Pick a `.gguf` via the system file picker (copied into app storage)
- Auto-discovers models in the app's internal `models/` directory
- **Model download**: search Hugging Face (or the hf-mirror mirror), inspect GGUF files and download with progress — LM Studio style
- **Check for updates**: queries GitHub Releases, downloads the new APK in-app and hands it to the system installer; every failure shows an explicit dialog
- Configure context / threads / port
- Start / stop a local llama-server; live log view
- Open the built-in chat UI served at `127.0.0.1:<port>`
- Single server, CPU backend, foreground only

**Verified** on a real device (iQOO Z3 / V2073A, Android 13, arm64) and on the Android emulator (x86_64): install, bundled `llama-server` startup, model load, completion inference, web chat UI, search → download, and check update → download → system installer.

![llmS-phone](docs/emu_main.png)
![Model download](docs/emu_download.png)
![Update check](docs/update_new.png)
![System installer](docs/update_install.png)

Not included yet: plugins, MCP, multi-line routing, workspaces, background service, GPU backends.

## How it works

- Bundles `llama-server` (and its `lib*.so` runtime) from the official llama.cpp release `llama-bXXXXX-bin-android-arm64.tar.gz`
- The loader is packaged as `lib/arm64-v8a/libllama-server.so` so Android extracts it into `nativeLibraryDir` on install
- The app spawns it with `LD_LIBRARY_PATH` pointing at the same directory
- `llama-server` serves its own web UI, shown in a WebView

## Build

Requirements: JDK 11+, Android SDK (build-tools 35, platform android-36). Gradle is **not** required.

1. Download `llama-bXXXXX-bin-android-arm64.tar.gz` from [llama.cpp releases](https://github.com/ggml-org/llama.cpp/releases) and extract into `vendor/` so that `vendor/llama-bXXXXX/llama-server` exists.
2. Run:

```powershell
pwsh -File build.ps1
```

Output: `build/llmS-phone-0.1.3-universal.apk` (signed with a local debug keystore).

### Optional: x86_64 for emulators

The official llama.cpp release has no x86_64 Android build. To test on an emulator, build it with the NDK:

```powershell
cmake -S vendor/src -B vendor/build-x86_64 -G Ninja `
  -DCMAKE_TOOLCHAIN_FILE="$env:ANDROID_HOME\ndk\27.2.12479018\build\cmake\android.toolchain.cmake" `
  -DANDROID_ABI=x86_64 -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release `
  -DBUILD_SHARED_LIBS=OFF -DLLAMA_CURL=OFF -DGGML_OPENMP=OFF `
  -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_SERVER=ON
cmake --build vendor/build-x86_64 --target llama-server -j 24
```

Copy the result to `vendor/x86_64/llama-server` (strip it to shrink), then rerun `build.ps1`; the APK becomes universal (`arm64-v8a` + `x86_64`).

## Install

```text
adb install -r build/llmS-phone-0.1.3-universal.apk
```

Or copy the APK to the phone and open it (allow install from unknown sources).

## Notes

- Default APK is `arm64-v8a`; build the x86_64 flavor for emulator testing.
- Models live in the app's internal storage (`/data/data/com.llms.phone/files/models`) and are removed on uninstall.
- The downloader uses `hf-mirror.com` by default (better reachability in China); uncheck "镜像" to use huggingface.co.
- Large models need enough RAM; start with small 4B–8B quantized GGUFs.
- Chat needs a model with a chat template; a completion-only GGUF (e.g. stories15M) can still be verified via `/completion`.
- The server stops when the app process is killed. A foreground service is planned.

## License

[MIT](LICENSE)

---

## 中文

llmS 的 **Android 最小实现**：不依赖电脑，直接在手机上跑 llama.cpp。

一个 APK = 一个简单的启动界面 + llama.cpp 官方 Android arm64 预编译产物。选一个 GGUF，启动本地 `llama-server`，用它的内置网页聊天。

## 当前能力（v0.1.3）

- **聊天作为初始页**；右上角「设置」进入控制页（模型 / 服务 / 日志 / 更新）
- 系统文件选择器选 `.gguf`（复制进应用目录）
- 自动发现应用内部 `models/` 目录里的模型
- **模型下载**：搜索 Hugging Face（或 hf-mirror 镜像）、查看仓库里的 GGUF、带进度下载，类似 LM Studio
- **检查更新**：查询 GitHub Releases，应用内下载新 APK 并拉起系统安装器；网络/解析/下载失败都有明确弹窗
- 设置上下文 / 线程 / 端口
- 启动 / 停止本地 llama-server，实时日志
- 打开 `127.0.0.1:<端口>` 的内置聊天页面
- 单服务、CPU 后端、仅前台运行

**已验证**：真机 iQOO Z3（V2073A，Android 13，arm64）与 Android 模拟器（x86_64）——安装、内置 `llama-server` 启动、模型加载、补全推理、网页聊天、搜索下载，以及「检查更新 → 下载 → 系统安装器」全链路。

![llmS-phone](docs/emu_main.png)
![模型下载](docs/emu_download.png)
![检查更新](docs/update_new.png)
![系统安装器](docs/update_install.png)

暂未包含：插件、MCP、多线路、工作区、后台服务、GPU 后端。

## 原理

- 打包 llama.cpp 官方 `llama-bXXXXX-bin-android-arm64.tar.gz` 里的 `llama-server` 与 `lib*.so`
- 加载器以 `lib/arm64-v8a/libllama-server.so` 形式打包，安装时被解压到 `nativeLibraryDir`
- 启动时把 `LD_LIBRARY_PATH` 指向同一目录
- `llama-server` 自带网页 UI，用 WebView 展示

## 构建

需要 JDK 11+、Android SDK（build-tools 35、platform android-36），**不需要 Gradle**。

1. 从 [llama.cpp releases](https://github.com/ggml-org/llama.cpp/releases) 下载 `llama-bXXXXX-bin-android-arm64.tar.gz`，解压到 `vendor/`，确保存在 `vendor/llama-bXXXXX/llama-server`。
2. 执行：

```powershell
pwsh -File build.ps1
```

产物：`build/llmS-phone-0.1.3-universal.apk`（使用本地 debug keystore 签名）。

### 可选：给模拟器编 x86_64

llama.cpp 官方不提供 Android x86_64 包，需要用 NDK 自己编：

```powershell
cmake -S vendor/src -B vendor/build-x86_64 -G Ninja `
  -DCMAKE_TOOLCHAIN_FILE="$env:ANDROID_HOME\ndk\27.2.12479018\build\cmake\android.toolchain.cmake" `
  -DANDROID_ABI=x86_64 -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release `
  -DBUILD_SHARED_LIBS=OFF -DLLAMA_CURL=OFF -DGGML_OPENMP=OFF `
  -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_SERVER=ON
cmake --build vendor/build-x86_64 --target llama-server -j 24
```

把产物放到 `vendor/x86_64/llama-server`（建议 strip 瘦身），再跑 `build.ps1`，APK 会同时包含 `arm64-v8a` 与 `x86_64`。

## 安装

```text
adb install -r build/llmS-phone-0.1.3-universal.apk
```

或把 APK 传到手机直接打开安装（允许未知来源）。

## 说明

- 默认 APK 是 `arm64-v8a`；模拟器需要额外编 x86_64
- 模型存放在应用内部存储（`/data/data/com.llms.phone/files/models`），卸载会删除
- 下载器默认走 `hf-mirror.com`（国内可达性更好），取消勾选「镜像」则用 huggingface.co
- 检查更新访问 GitHub API；首次安装更新需要允许「安装未知应用」
- 大模型需要足够内存，建议先用 4B–8B 的量化 GGUF
- 聊天需要模型自带 chat template；只有补全能力的 GGUF（如 stories15M）可用 `/completion` 验证
- 应用进程被系统杀掉后服务停止；前台服务在计划中

## 许可

[MIT](LICENSE)
