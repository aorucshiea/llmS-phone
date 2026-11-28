package com.llms.phone;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 初始页：聊天。左上角抽屉是「模型列表」（像桌面版侧栏，不是会话列表），
 * 点加载直接启动服务；底部设置进入参数/日志/更新页。
 * 聊天界面是 APK 内置的 webui（assets/webui/index.html），由 WebView 拦截根路径提供，
 * 依赖 llama-server 的 /v1/chat/completions 流式接口。不再出现空白占位页或 404 JSON。
 */
public class ChatActivity extends Activity {
    private FrameLayout root;
    private WebView web;
    private TextView status;
    private LinearLayout drawer;
    private LinearLayout modelList;
    private View scrim;
    private int drawerWidth;
    private int port = 8081;
    private String loadedUrl;
    private String currentModel = "";
    private String uiState = "starting";
    private String uiStateText = "正在启动模型…";
    private boolean webReady = false;
    private volatile boolean starting = false;
    private int startToken = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF0E1116);
        getWindow().setNavigationBarColor(0xFF0E1116);
        buildUi();
        autoStart();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private GradientDrawable round(int color, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        if (stroke != 0) {
            d.setStroke(dp(1), stroke);
        }
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private TextView textButton(String label, int color, int bg, int stroke, int radiusDp) {
        TextView v = new TextView(this);
        v.setText(label);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(14), dp(6), dp(14), dp(6));
        v.setBackground(round(bg, stroke, radiusDp));
        return v;
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0E1116);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(7), dp(10), dp(7));
        bar.setBackgroundColor(0xFF0E1116);

        TextView menu = new TextView(this);
        menu.setText("☰");
        menu.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        menu.setTextColor(0xFFC9D1E3);
        menu.setGravity(Gravity.CENTER);
        menu.setOnClickListener(v -> openDrawer());
        bar.addView(menu, new LinearLayout.LayoutParams(dp(42), dp(38)));

        TextView title = new TextView(this);
        title.setText("llmS-phone");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTextColor(0xFFF2F2F2);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title);

        status = new TextView(this);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        status.setTextColor(0xFF7E879B);
        status.setPadding(dp(10), 0, dp(8), 0);
        status.setSingleLine(true);
        bar.addView(status, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView settings = textButton("设置", 0xFFC9D1E3, 0xFF161A22, 0xFF262C3A, 16);
        settings.setOnClickListener(v ->
                startActivity(new Intent(this, MainActivity.class)));
        bar.addView(settings);
        content.addView(bar);

        web = new WebView(this);
        web.setBackgroundColor(0xFF0E1116);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                String path = req.getUrl() == null ? "" : req.getUrl().getPath();
                if ("/".equals(path) || "/index.html".equals(path)) {
                    try {
                        return new WebResourceResponse("text/html", "utf-8",
                                getAssets().open("webui/index.html"));
                    } catch (IOException e) {
                        return null;
                    }
                }
                return null;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                webReady = true;
                pushUi();
            }
        });
        content.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        drawerWidth = (int) (getResources().getDisplayMetrics().widthPixels * 0.84f);

        scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        scrim.setOnClickListener(v -> closeDrawer());
        scrim.setVisibility(View.GONE);
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(0xFF10141B);
        drawer.setTranslationX(-drawerWidth);
        drawer.setVisibility(View.GONE);

        TextView ws = new TextView(this);
        ws.setText("工作区 · 全部");
        ws.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        ws.setTextColor(0xFF77777F);
        ws.setPadding(dp(18), dp(16), dp(16), dp(2));
        drawer.addView(ws);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(18), 0, dp(10), dp(8));
        TextView mt = new TextView(this);
        mt.setText("模型");
        mt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        mt.setTextColor(0xFFDADADA);
        head.addView(mt, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("×");
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        close.setTextColor(0xFFB9B9C0);
        close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v -> closeDrawer());
        head.addView(close, new LinearLayout.LayoutParams(dp(38), dp(34)));
        drawer.addView(head);

        modelList = new LinearLayout(this);
        modelList.setOrientation(LinearLayout.VERTICAL);
        modelList.setPadding(dp(10), 0, dp(10), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(modelList);
        drawer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView set = new TextView(this);
        set.setText("⚙  设置");
        set.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        set.setTextColor(0xFFD5DBE8);
        set.setGravity(Gravity.CENTER);
        set.setBackground(round(0xFF171C26, 0xFF262C3A, 12));
        set.setOnClickListener(v -> {
            closeDrawer();
            startActivity(new Intent(this, MainActivity.class));
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        slp.setMargins(dp(12), dp(6), dp(12), dp(12));
        drawer.addView(set, slp);

        root.addView(drawer, new FrameLayout.LayoutParams(
                drawerWidth, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    private void openDrawer() {
        fillModels();
        scrim.setVisibility(View.VISIBLE);
        drawer.setVisibility(View.VISIBLE);
        drawer.animate().translationX(0).setDuration(180).start();
    }

    private void closeDrawer() {
        drawer.animate().translationX(-drawerWidth).setDuration(160)
                .withEndAction(() -> drawer.setVisibility(View.GONE)).start();
        scrim.setVisibility(View.GONE);
    }

    private void fillModels() {
        modelList.removeAllViews();
        List<File> models = new ArrayList<>();
        File dir = new File(getFilesDir(), "models");
        File[] fs = dir.listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(".gguf")) {
                    models.add(f);
                }
            }
        }
        models.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        if (models.isEmpty()) {
            TextView hint = new TextView(this);
            hint.setText("还没有模型。打开「设置」选择本地 GGUF，或用「下载模型」在线获取。");
            hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            hint.setTextColor(0xFF8E8E98);
            hint.setPadding(dp(10), dp(14), dp(10), dp(14));
            modelList.addView(hint);
            return;
        }
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        String current = sp.getString("model", "");
        for (File f : models) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(10), dp(10));
            row.setBackground(round(0xFF1A1F29, 0xFF232A38, 12));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, 0, 0, dp(7));

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this);
            String n = f.getName();
            name.setText(baseName(f));
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            name.setTextColor(f.getAbsolutePath().equals(current)
                    ? 0xFF8AB4F8 : 0xFFEDEDED);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            left.addView(name);
            TextView meta = new TextView(this);
            String q = quantOf(n);
            meta.setText(sizeText(f.length())
                    + (q.equals("GGUF") ? " · GGUF" : " · " + q + " · GGUF"));
            meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            meta.setTextColor(0xFF8E8E98);
            left.addView(meta);
            row.addView(left, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            boolean loaded = f.getAbsolutePath().equals(current)
                    && MainActivity.serverRunning();
            TextView load = loaded
                    ? textButton("已加载", 0xFF8A92A6, 0xFF1A1F29, 0xFF2A3142, 10)
                    : textButton("加载", 0xFF8AB4F8, 0xFF1B2740, 0xFF2E4270, 10);
            load.setOnClickListener(v -> selectModel(f));
            row.addView(load);
            modelList.addView(row, rlp);
        }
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

    private void selectModel(File f) {
        getSharedPreferences("llms", MODE_PRIVATE).edit()
                .putString("model", f.getAbsolutePath()).apply();
        closeDrawer();
        if (webReady) {
            web.evaluateJavascript("llmsClear();", null);
        }
        currentModel = baseName(f);
        starting = false;
        MainActivity.stopServerNow();
        startServer(f);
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
            status.setText("没有模型");
            setUiState("error", "还没有模型，点左上角 ☰ 选择或下载");
            openDrawer();
            return;
        }
        startServer(m);
    }

    private void startServer(File model) {
        final int token = ++startToken;
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        port = parseInt(sp.getString("port", "8081"), 8081);
        int ctx = parseInt(sp.getString("ctx", "4096"), 4096);
        int threads = parseInt(sp.getString("threads", "0"), 0);
        currentModel = baseName(model);

        File bin = new File(getApplicationInfo().nativeLibraryDir, "libllama-server.so");
        if (!bin.isFile()) {
            status.setText("APK 缺少 llama-server");
            setUiState("error", "APK 缺少 llama-server");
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
        if (threads > 0) {
            cmd.add("-t");
            cmd.add(String.valueOf(threads));
        }
        MainActivity.addLog("启动：" + String.join(" ", cmd));
        starting = true;
        status.setText("正在启动服务…");
        setUiState("starting", "正在启动模型…");
        loadPage();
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
                runOnUiThread(() -> {
                    if (token == startToken && !starting) {
                        status.setText("服务已停止");
                        setUiState("error", "服务已停止，点左上角 ☰ 重新选择模型");
                    }
                });
            }).start();
            pollHealth(token);
        } catch (Exception e) {
            starting = false;
            MainActivity.addLog("[错误] " + e);
            status.setText("启动失败：" + e.getMessage());
            setUiState("error", "启动失败：" + e.getMessage());
        }
    }

    private void loadPage() {
        String url = "http://127.0.0.1:" + port + "/";
        if (!url.equals(loadedUrl)) {
            loadedUrl = url;
            webReady = false;
            web.loadUrl(url);
        }
    }

    private void pollHealth(int token) {
        new Thread(() -> {
            for (int i = 0; i < 240; i++) {
                if (token != startToken) {
                    return;
                }
                if (!MainActivity.serverRunning()) {
                    failStart(token, "服务进程已退出");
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
                            status.setText("服务运行中 · :" + port);
                            setUiState("ready", "");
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
            failStart(token, "启动超时");
        }).start();
    }

    private void failStart(int token, String why) {
        runOnUiThread(() -> {
            if (token != startToken) {
                return;
            }
            starting = false;
            status.setText("启动失败：" + why);
            setUiState("error", "启动失败：" + why);
            openDrawer();
        });
    }

    private void setUiState(String state, String text) {
        uiState = state;
        uiStateText = text == null ? "" : text;
        pushUi();
    }

    private void pushUi() {
        if (web == null || !webReady) {
            return;
        }
        String js = "llmsSetState(" + JSONObject.quote(uiState) + ","
                + JSONObject.quote(uiStateText) + ");"
                + "llmsSetModel(" + JSONObject.quote(currentModel) + ");";
        web.evaluateJavascript(js, null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        int prefPort = parseInt(sp.getString("port", "8081"), 8081);
        currentModel = savedModelName();
        if (starting) {
            setUiState("starting", "正在启动模型…");
            loadPage();
            return;
        }
        if (MainActivity.serverRunning()) {
            port = MainActivity.serverPort > 0 ? MainActivity.serverPort : prefPort;
            status.setText("服务运行中 · :" + port);
            setUiState("ready", "");
            loadPage();
        } else {
            if (prefPort != port) {
                port = prefPort;
                loadedUrl = null;
            }
            status.setText("服务未启动");
            setUiState("error", "服务未启动，点左上角 ☰ 选择模型");
            loadPage();
        }
    }

    private String savedModelName() {
        String saved = getSharedPreferences("llms", MODE_PRIVATE)
                .getString("model", "");
        if (saved.isEmpty()) {
            return currentModel;
        }
        return baseName(new File(saved));
    }

    @Override
    public void onBackPressed() {
        if (drawer.getVisibility() == View.VISIBLE) {
            closeDrawer();
        } else if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
