# llmS-phone

**English** | [中文](#中文)

A minimal **Android** companion for [llmS](https://github.com/aorucshiea/llmS): run llama.cpp **on the phone**, no PC required.

One APK = a tiny launcher UI + the official llama.cpp Android arm64 binaries. Pick a GGUF, start a local `llama-server`, and chat through its built-in web UI.

## Status (v0.1.0)

- Pick a `.gguf` via the system file picker (copied into app storage)
- Auto-discovers models in `Android/data/com.llms.phone/files/models/` (easy `adb push`)
- Configure context / threads / port
- Start / stop a local llama-server; live log view
- Open the built-in chat UI served at `127.0.0.1:<port>`
- Single server, CPU backend, foreground only

**Verified on a real device**: iQOO Z3 (V2073A, Android 13, arm64) — install, bundled `llama-server` startup, model load, completion inference, and the web chat UI all work.

![llmS-phone](docs/phone_main.png)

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

Output: `build/llmS-phone-0.1.0-arm64.apk` (signed with a generated debug keystore).

## Install

```text
adb install -r build/llmS-phone-0.1.0-arm64.apk
```

Or copy the APK to the phone and open it (allow install from unknown sources).

## Notes

- Only `arm64-v8a` is packaged.
- Large models need enough RAM; start with small 4B–8B quantized GGUFs.
- Chat needs a model with a chat template; a completion-only GGUF (e.g. stories15M) can still be verified via `/completion`.
- The server stops when the app process is killed. A foreground service is planned.

## License

[MIT](LICENSE)

---

## 中文

llmS 的 **Android 最小实现**：不依赖电脑，直接在手机上跑 llama.cpp。

一个 APK = 一个简单的启动界面 + llama.cpp 官方 Android arm64 预编译产物。选一个 GGUF，启动本地 `llama-server`，用它的内置网页聊天。

## 当前能力（v0.1.0）

- 系统文件选择器选 `.gguf`（复制进应用目录）
- 自动发现 `Android/data/com.llms.phone/files/models/` 里的模型（方便 `adb push`）
- 设置上下文 / 线程 / 端口
- 启动 / 停止本地 llama-server，实时日志
- 打开 `127.0.0.1:<端口>` 的内置聊天页面
- 单服务、CPU 后端、仅前台运行

**已在真机验证**：iQOO Z3（V2073A，Android 13，arm64）——安装、内置 `llama-server` 启动、模型加载、补全推理、网页聊天界面均正常。

![llmS-phone](docs/phone_main.png)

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

产物：`build/llmS-phone-0.1.0-arm64.apk`（使用自动生成的 debug keystore 签名）。

## 安装

```text
adb install -r build/llmS-phone-0.1.0-arm64.apk
```

或把 APK 传到手机直接打开安装（允许未知来源）。

## 说明

- 仅打包 `arm64-v8a`
- 大模型需要足够内存，建议先用 4B–8B 的量化 GGUF
- 聊天需要模型自带 chat template；只有补全能力的 GGUF（如 stories15M）可用 `/completion` 验证
- 应用进程被系统杀掉后服务停止；前台服务在计划中

## 许可

[MIT](LICENSE)
