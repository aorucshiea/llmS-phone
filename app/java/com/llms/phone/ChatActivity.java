package com.llms.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 初始页：llama.cpp 官方 Llama Chat（WebUI）。
 * 视觉层全部复用官方组件（侧栏会话行结构 / class），核心仍是 llmS-phone 自己的
 * 模型目录、进程式加载、下载与更新；不引入第二套侧栏。
 */
public class ChatActivity extends Activity {
    private WebView web;
    private int port = 8081;
    private String loadedUrl;
    private volatile boolean starting = false;
    private boolean webReady = false;
    private boolean startAttempted = false;
    private boolean pageLoaded = false;
    private int pageRetries = 0;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int startToken = 0;
    /** 自动化任务轮询：应用在前台且服务运行时每 30 秒检查一次 */
    private final Runnable schedTick = new Runnable() {
        @Override
        public void run() {
            try {
                ScheduleRunner.tick(ChatActivity.this);
            } catch (Exception e) {
                MainActivity.addLog("[自动化] " + e);
            }
            ui.postDelayed(this, 30_000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF0F0F10);
        getWindow().setNavigationBarColor(0xFF0F0F10);
        buildUi();
        PluginManager.ensureSample(this);
        // 进程还在、服务还在运行时不要重复拉起第二个 llama-server（会抢端口导致黑屏）
        if (MainActivity.serverRunning()) {
            port = MainActivity.serverPort > 0
                    ? MainActivity.serverPort
                    : parseInt(getSharedPreferences("llms", MODE_PRIVATE)
                            .getString("port", "8081"), 8081);
        } else {
            autoStart();
        }
        // 支持 am start --es page automation 直接落到某个页面（也方便外部调用）
        String page = getIntent() == null ? null : getIntent().getStringExtra("page");
        if (page != null && !page.isEmpty()) {
            getIntent().removeExtra("page");
            ui.postDelayed(() -> openPageKey(page), 400);
        }
    }

    /** 按内核页面注册表打开页面。 */
    private void openPageKey(String key) {
        Kernel.Page page = Kernel.get(this).page(key);
        if (page == null) {
            return;
        }
        if (page.activity != null) {
            startActivity(new Intent(this, page.activity));
            return;
        }
        if (page.pluginId != null) {
            Intent i = new Intent(this, PluginUiActivity.class);
            i.putExtra("plugin_id", page.pluginId);
            startActivity(i);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(page.title)
                .setMessage(I18n.t(this,
                        "手机端暂未接入" + page.title + "。桌面版已支持。",
                        page.title + " is not available on phone yet. The desktop app supports it."))
                .setPositiveButton(I18n.t(this, "知道了", "OK"), null)
                .show();
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private void openSettings() {
        startActivity(new Intent(this, MainActivity.class));
    }

    private void buildUi() {
        web = new WebView(this);
        web.setBackgroundColor(0xFF0F0F10);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "LLMS");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                webReady = false;
                pageLoaded = false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                webReady = url != null && url.contains("127.0.0.1");
                if (webReady) {
                    pageLoaded = true;
                    pageRetries = 0;
                    injectSidebar();
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    MainActivity.addLog("[页面加载失败] " + error.getDescription());
                    loadedUrl = null;
                    retryPageLoad();
                }
            }
        });
        setContentView(web);
    }

    private void autoStart() {
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        File dir = new File(getFilesDir(), "models");
        File[] fs = dir.listFiles();
        File newest = null;
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(".gguf")) {
                    if (newest == null || f.lastModified() > newest.lastModified()) {
                        newest = f;
                    }
                }
            }
        }
        String saved = sp.getString("model", "");
        File m = saved.isEmpty() ? null : new File(saved);
        if (m == null || !m.isFile()) {
            m = newest;
        }
        if (m == null) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        startServer(m);
    }

    private void startServer(File model) {
        if (MainActivity.serverRunning()) {
            port = MainActivity.serverPort > 0 ? MainActivity.serverPort : port;
            return;
        }
        final int token = ++startToken;
        startAttempted = true;
        getSharedPreferences("llms", MODE_PRIVATE).edit()
                .putString("model", model.getAbsolutePath()).apply();
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        port = parseInt(sp.getString("port", "8081"), 8081);
        int ctx = parseInt(sp.getString("ctx", "4096"), 4096);
        int threads = parseInt(sp.getString("threads", "0"), 0);
        boolean autoThreads = threads <= 0;
        if (autoThreads) threads = DeviceProfile.recommendedThreads();
        boolean gpu = sp.getBoolean("gpu", true) && DeviceProfile.supportsVulkan12(this);

        File bin = new File(getApplicationInfo().nativeLibraryDir, "libllama-server.so");
        if (!bin.isFile()) {
            toast(I18n.t(this, "APK 缺少 llama-server", "APK is missing llama-server"));
            openSettings();
            return;
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(bin.getAbsolutePath());
        cmd.add("-m");
        cmd.add(model.getAbsolutePath());
        cmd.add("--host");
        cmd.add("127.0.0.1");
        cmd.add("--port");
        cmd.add(String.valueOf(port));
        cmd.add("-c");
        cmd.add(String.valueOf(ctx));
        cmd.add("--jinja");
        // Vulkan 1.2+ 才启用 GPU 卸载；其余设备走 CPU
        cmd.add("-ngl");
        cmd.add(gpu ? "99" : "0");
        // 0 = 自动：用大核数量，并尝试把线程绑到大核（Android 上 sched_setaffinity 可用）
        cmd.add("-t");
        cmd.add(String.valueOf(threads));
        if (autoThreads) {
            String range = DeviceProfile.bigCoreRange();
            String mask = range == null ? DeviceProfile.bigCoreMaskHex() : null;
            if (range != null) {
                cmd.add("--cpu-range");
                cmd.add(range);
            } else if (mask != null) {
                cmd.add("-C");
                cmd.add(mask);
            }
        }
        MainActivity.addLog("启动：" + String.join(" ", cmd));
        starting = true;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            pb.directory(getFilesDir());
            String libDir = getApplicationInfo().nativeLibraryDir;
            Map<String, String> env = pb.environment();
            String old = env.get("LD_LIBRARY_PATH");
            env.put("LD_LIBRARY_PATH", old == null ? libDir : libDir + ":" + old);
            final Process p = pb.start();
            MainActivity.adoptServer(p);
            MainActivity.serverPort = port;
            new Thread(() -> {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        MainActivity.addLog(line);
                    }
                } catch (Exception e) {
                    MainActivity.addLog("[读取日志失败] " + e);
                }
                try {
                    int code = p.waitFor();
                    MainActivity.addLog("[进程退出] code=" + code);
                } catch (Exception ignored) {
                }
                MainActivity.releaseServer(p);
            }).start();
            pollHealth(token);
        } catch (Exception e) {
            starting = false;
            MainActivity.addLog("[错误] " + e);
            toast(I18n.t(this, "启动失败：", "Failed to start: ") + e.getMessage());
            openSettings();
        }
    }

    private void pollHealth(int token) {
        new Thread(() -> {
            for (int i = 0; i < 240; i++) {
                if (token != startToken) {
                    return;
                }
                if (!MainActivity.serverRunning()) {
                    failStart(token, I18n.t(this,
                            "服务进程已退出", "Server process exited"));
                    return;
                }
                try {
                    HttpURLConnection c = (HttpURLConnection)
                            new URL("http://127.0.0.1:" + port + "/health").openConnection();
                    c.setConnectTimeout(1000);
                    c.setReadTimeout(1500);
                    int code = c.getResponseCode();
                    c.disconnect();
                    if (code == 200) {
                        runOnUiThread(() -> {
                            if (token != startToken) {
                                return;
                            }
                            starting = false;
                            loadChat();
                        });
                        return;
                    }
                } catch (Exception ignored) {
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    return;
                }
            }
            failStart(token, I18n.t(this, "启动超时", "Start timed out"));
        }).start();
    }

    private void failStart(int token, String why) {
        runOnUiThread(() -> {
            if (token != startToken) {
                return;
            }
            starting = false;
            toast(I18n.t(this, "启动失败：", "Failed to start: ") + why);
            openSettings();
        });
    }

    private void loadChat() {
        if (!MainActivity.serverRunning()) {
            return;
        }
        String url = "http://127.0.0.1:" + port + "/";
        if (!url.equals(loadedUrl)) {
            loadedUrl = url;
            web.loadUrl(url);
            ui.postDelayed(() -> {
                if (!pageLoaded && url.equals(loadedUrl)) {
                    loadedUrl = null;
                    retryPageLoad();
                }
            }, 5000);
        }
    }

    /** 切换模型时旧服务退出、新服务未就绪会让首次加载失败，这里自动重试。 */
    private void retryPageLoad() {
        if (pageRetries >= 60) {
            toast(I18n.t(this,
                    "页面加载失败，请到设置里检查服务",
                    "Page failed to load. Check the service in Settings."));
            return;
        }
        pageRetries++;
        ui.postDelayed(() -> {
            if (!pageLoaded && MainActivity.serverRunning()) {
                loadedUrl = null;
                loadChat();
            }
        }, 1200);
    }

    private void selectModel(File f) {
        getSharedPreferences("llms", MODE_PRIVATE).edit()
                .putString("model", f.getAbsolutePath()).apply();
        restartServer(f);
    }

    /** 先停旧服务并等端口释放，再启动新模型，避免抢端口。 */
    private void restartServer(final File model) {
        final int token = ++startToken;
        starting = false;
        loadedUrl = null;
        MainActivity.stopServerNow();
        if (web != null) {
            web.loadUrl("about:blank");
        }
        new Thread(() -> {
            for (int i = 0; i < 60; i++) {
                if (token != startToken) {
                    return;
                }
                if (!portListening(port)) {
                    break;
                }
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    return;
                }
            }
            runOnUiThread(() -> {
                if (token == startToken) {
                    startServer(model);
                }
            });
        }).start();
    }

    private boolean portListening(int p) {
        java.net.Socket s = new java.net.Socket();
        try {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", p), 250);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** 官方侧栏通过这个桥读取模型列表、切换模型。 */
    public class Bridge {
        @JavascriptInterface
        public String models() {
            return modelsJson();
        }

        @JavascriptInterface
        public String current() {
            if (!MainActivity.serverRunning()) {
                return "";
            }
            return getSharedPreferences("llms", MODE_PRIVATE).getString("model", "");
        }

        @JavascriptInterface
        public String plugins() {
            return PluginManager.navJson(ChatActivity.this);
        }

        /** 侧栏页面全部来自内核的页面注册表（内置页面插件 + 外部 UI 插件）。 */
        @JavascriptInterface
        public String pages() {
            return Kernel.get(ChatActivity.this).pagesJson();
        }

        /** 当前工作区 id，空 = 全部会话。 */
        @JavascriptInterface
        public String workspace() {
            return WorkspaceStore.current(ChatActivity.this);
        }

        /** 当前界面语言：zh / en。 */
        @JavascriptInterface
        public String lang() {
            return I18n.lang(ChatActivity.this);
        }

        @JavascriptInterface
        public void loadModel(String path) {
            File dir = new File(getFilesDir(), "models");
            File f = new File(path);
            try {
                if (!f.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator)) {
                    return;
                }
            } catch (IOException e) {
                return;
            }
            if (!f.isFile()) {
                return;
            }
            String cur = getSharedPreferences("llms", MODE_PRIVATE).getString("model", "");
            if (f.getAbsolutePath().equals(cur) && MainActivity.serverRunning()) {
                return;
            }
            runOnUiThread(() -> selectModel(f));
        }

        @JavascriptInterface
        public void openSettings() {
            runOnUiThread(() -> ChatActivity.this.openSettings());
        }

        @JavascriptInterface
        public void openPage(String key) {
            runOnUiThread(() -> openPageKey(key));
        }
    }

    private String modelsJson() {
        JSONArray arr = new JSONArray();
        File dir = new File(getFilesDir(), "models");
        File[] fs = dir.listFiles();
        List<File> models = new ArrayList<>();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(".gguf")) {
                    models.add(f);
                }
            }
        }
        models.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : models) {
            JSONObject o = new JSONObject();
            try {
                o.put("name", baseName(f));
                o.put("path", f.getAbsolutePath());
                String q = quantOf(f.getName());
                o.put("meta", sizeText(f.length())
                        + (q.equals("GGUF") ? " · GGUF" : " · " + q + " · GGUF"));
            } catch (Exception ignored) {
            }
            arr.put(o);
        }
        return arr.toString();
    }

    private static String baseName(File f) {
        String n = f.getName();
        return n.toLowerCase().endsWith(".gguf") ? n.substring(0, n.length() - 5) : n;
    }

    private static String quantOf(String name) {
        Matcher m = Pattern.compile("(?i)(iq\\d[a-z0-9_]*|q\\d[a-z0-9_]*|bf16|f16|f32)")
                .matcher(name);
        return m.find() ? m.group(1).toUpperCase() : "GGUF";
    }

    private static String sizeText(long n) {
        double mb = n / 1024.0 / 1024.0;
        if (mb >= 1024) {
            return String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0);
        }
        return String.format(java.util.Locale.US, "%.0f MB", mb);
    }

    private void injectSidebar() {
        try {
            String js = readAsset("llms/sidebar.js");
            web.evaluateJavascript(js, null);
        } catch (IOException e) {
            MainActivity.addLog("[侧栏注入失败] " + e);
        }
    }

    private String readAsset(String name) throws IOException {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toString("UTF-8");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
            web.resumeTimers();
            web.invalidate();
        }
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        int prefPort = parseInt(sp.getString("port", "8081"), 8081);
        if (starting) {
            return;
        }
        if (MainActivity.serverRunning()) {
            port = MainActivity.serverPort > 0 ? MainActivity.serverPort : prefPort;
            // 插件开关可能在内核页/插件页改过，回到聊天时重建内核并刷新侧栏
            Kernel.reload(this);
            // 上次加载失败（黑屏）时，回到前台重新从零加载
            if (!pageLoaded) {
                loadedUrl = null;
                pageRetries = 0;
            }
            loadChat();
            if (web != null) {
                web.evaluateJavascript("window.llmsRefresh&&window.llmsRefresh()", null);
            }
            // 自动化：回到前台先检查一次，之后每 30 秒一次
            ui.removeCallbacks(schedTick);
            ui.post(schedTick);
        } else if (!startAttempted) {
            autoStart();
        }
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(schedTick);
        if (web != null) {
            web.onPause();
            web.pauseTimers();
        }
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (web != null) {
            ViewGroup parent = (ViewGroup) web.getParent();
            if (parent != null) {
                parent.removeView(web);
            }
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
