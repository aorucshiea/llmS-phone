package com.llms.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * llmS-phone 最小可用版：
 * 选择一个 GGUF → 用打包进 APK 的 llama-server 在本机 127.0.0.1 起服务 → 打开聊天页。
 */
public class MainActivity extends Activity {
    private static final int REQ_PICK = 42;
    private static final int REQ_DL = 43;
    private static final String PREFS = "llms";
    private static Process server;
    /** 当前服务实际使用的端口（聊天页恢复时以此为准）。 */
    public static volatile int serverPort = 0;
    private static final StringBuilder LOG = new StringBuilder();

    /** 聊天页用来判断服务是否在运行（同一进程）。 */
    public static boolean serverRunning() {
        return server != null;
    }

    /** 聊天页自动启动服务后把进程交给设置页共享。 */
    public static void adoptServer(Process p) {
        server = p;
    }

    public static void releaseServer(Process p) {
        if (server == p) {
            server = null;
            serverPort = 0;
        }
    }

    /** 切换模型时停掉当前服务。 */
    public static void stopServerNow() {
        Process p = server;
        server = null;
        serverPort = 0;
        if (p != null) {
            p.destroy();
        }
    }

    public static void addLog(String s) {
        synchronized (LOG) {
            LOG.append(s).append('\n');
            if (LOG.length() > 200_000) {
                LOG.delete(0, LOG.length() - 150_000);
            }
        }
    }

    public static String logs() {
        synchronized (LOG) {
            return LOG.toString();
        }
    }

    private EditText ctxInput;
    private EditText threadsInput;
    private CheckBox gpuToggle;
    private EditText portInput;
    private TextView modelText;
    private TextView statusText;
    private TextView logView;
    private ScrollView logScroll;
    private File modelFile;
    private String dlBase;
    private String updateApi;
    private volatile boolean updateCancelled = false;
    private volatile HttpURLConnection updateConn = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.i("llmS", "onCreate");
        buildUi();
        dlBase = getIntent().getStringExtra("dl_base");
        updateApi = getIntent().getStringExtra("update_api");
        if (updateApi == null || updateApi.isEmpty()) {
            updateApi = "https://api.github.com/repos/aorucshiea/llmS-phone/releases/latest";
        }
        restore();
        discoverModels();
        refreshModel();
        if (getIntent().getBooleanExtra("open_download", false)) {
            openDownloader();
        }
        if (server != null) {
            statusText.setText(I18n.t(this, "服务已在运行", "Service is running"));
        }
        renderLog();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void buildUi() {
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xFF101014);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("llmS-phone");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTextColor(0xFFF2F2F2);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleRow.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button checkUpdate = new Button(this);
        checkUpdate.setText(I18n.t(this, "检查更新", "Check updates"));
        checkUpdate.setAllCaps(false);
        checkUpdate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        checkUpdate.setOnClickListener(v -> checkUpdate());
        titleRow.addView(checkUpdate);
        root.addView(titleRow);

        TextView sub = new TextView(this);
        sub.setText(I18n.t(this,
                "本机 llama.cpp 推理 · 单文件 APK",
                "On-device llama.cpp inference · single-file APK"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(0xFF8E8E98);
        sub.setPadding(0, dp(2), 0, dp(10));
        root.addView(sub);

        // 界面语言：跟随系统 / 中文 / English
        LinearLayout langRow = new LinearLayout(this);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        langRow.setPadding(0, 0, 0, dp(10));
        TextView langLabel = new TextView(this);
        langLabel.setText(I18n.t(this, "语言", "Language"));
        langLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        langLabel.setTextColor(0xFFB9B9C0);
        langRow.addView(langLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Spinner lang = new Spinner(this);
        final String[] modes = {I18n.AUTO, I18n.ZH, I18n.EN};
        String[] labels = {I18n.t(this, "跟随系统", "System"), "中文", "English"};
        ArrayAdapter<String> langAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, labels);
        lang.setAdapter(langAdapter);
        String curMode = I18n.mode(this);
        for (int i = 0; i < modes.length; i++) {
            if (modes[i].equals(curMode)) lang.setSelection(i);
        }
        lang.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, android.view.View view,
                                       int position, long id) {
                if (modes[position].equals(I18n.mode(MainActivity.this))) return;
                I18n.setMode(MainActivity.this, modes[position]);
                recreate();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        langRow.addView(lang);
        root.addView(langRow);

        modelText = new TextView(this);
        modelText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        modelText.setTextColor(0xFFB9B9C0);
        modelText.setPadding(0, 0, 0, dp(8));
        root.addView(modelText);

        LinearLayout pickRow = new LinearLayout(this);
        pickRow.setOrientation(LinearLayout.HORIZONTAL);
        Button pick = new Button(this);
        pick.setText(I18n.t(this, "选择本地模型", "Pick local model"));
        pick.setAllCaps(false);
        pick.setOnClickListener(v -> pickModel());
        pickRow.addView(pick, weight());
        Button download = new Button(this);
        download.setText(I18n.t(this, "下载模型", "Download model"));
        download.setAllCaps(false);
        download.setOnClickListener(v -> openDownloader());
        pickRow.addView(download, weight());
        root.addView(pickRow);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(8), 0, dp(4));
        ctxInput = num("上下文 4096", 1);
        threadsInput = num(I18n.t(this, "线程（0=自动大核）", "Threads (0 = auto)"), 1);
        portInput = num("端口 8081", 1);
        row.addView(ctxInput);
        row.addView(threadsInput);
        row.addView(portInput);
        root.addView(row);

        boolean vulkan = DeviceProfile.supportsVulkan12(this);
        gpuToggle = new CheckBox(this);
        gpuToggle.setText(vulkan
                ? I18n.t(this, "GPU 加速（Vulkan，实验）", "GPU acceleration (Vulkan, experimental)")
                : I18n.t(this, "GPU 加速（本机不支持 Vulkan 1.2）", "GPU acceleration (Vulkan 1.2 not supported)"));
        gpuToggle.setChecked(vulkan);
        gpuToggle.setEnabled(vulkan);
        root.addView(gpuToggle);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button start = new Button(this);
        start.setText(I18n.t(this, "启动", "Start"));
        start.setAllCaps(false);
        start.setOnClickListener(v -> startServer());
        Button stop = new Button(this);
        stop.setText(I18n.t(this, "停止", "Stop"));
        stop.setAllCaps(false);
        stop.setOnClickListener(v -> stopServer());
        Button chat = new Button(this);
        chat.setText(I18n.t(this, "打开聊天", "Open chat"));
        chat.setAllCaps(false);
        chat.setOnClickListener(v -> openChat());
        actions.addView(start, weight());
        actions.addView(stop, weight());
        actions.addView(chat, weight());
        root.addView(actions);

        statusText = new TextView(this);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusText.setTextColor(0xFF8AB4F8);
        statusText.setPadding(0, dp(6), 0, dp(6));
        root.addView(statusText);

        logView = new TextView(this);
        logView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        logView.setTextColor(0xFFD0D0D0);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setBackgroundColor(0xFF0B0B0D);
        logView.setPadding(dp(8), dp(8), dp(8), dp(8));
        logView.setTextIsSelectable(true);

        logScroll = new ScrollView(this);
        logScroll.addView(logView);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(logScroll, lp);

        setContentView(root);
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private EditText num(String hint, int weight) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        lp.setMargins(dp(2), 0, dp(2), 0);
        e.setLayoutParams(lp);
        return e;
    }

    private void restore() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String p = sp.getString("model", "");
        if (!p.isEmpty()) {
            File f = new File(p);
            if (f.isFile()) {
                modelFile = f;
            }
        }
        ctxInput.setText(sp.getString("ctx", "4096"));
        threadsInput.setText(sp.getString("threads", "0"));
        portInput.setText(sp.getString("port", "8081"));
        if (gpuToggle != null) {
            gpuToggle.setChecked(gpuToggle.isEnabled() && sp.getBoolean("gpu", true));
        }
        // adb / 自动化测试：允许 --es model <绝对路径> 直接指定模型
        Intent it = getIntent();
        String extra = it == null ? null : it.getStringExtra("model");
        if (extra != null && !extra.isEmpty()) {
            File f = new File(extra);
            if (f.isFile()) {
                modelFile = f;
            }
        }
    }

    /** 自动发现模型：优先应用内部目录，其次外部目录（adb push 用）。 */
    private void discoverModels() {
        if (modelFile != null && modelFile.isFile()) {
            return;
        }
        File chosen = newestGguf(new File(getFilesDir(), "models"));
        if (chosen == null) {
            File ext = getExternalFilesDir(null);
            if (ext == null) {
                Log.w("llmS", "discoverModels: getExternalFilesDir(null) == null");
            } else {
                chosen = newestGguf(new File(ext, "models"));
            }
        }
        if (chosen != null) {
            modelFile = chosen;
            save();
            append("自动发现模型：" + chosen.getAbsolutePath());
        }
    }

    private File newestGguf(File dir) {
        File[] fs = dir.listFiles();
        Log.i("llmS", "scan " + dir + " exists=" + dir.isDirectory()
                + " files=" + (fs == null ? -1 : fs.length));
        if (fs == null) {
            return null;
        }
        File best = null;
        for (File f : fs) {
            if (f.isFile() && f.getName().toLowerCase().endsWith(".gguf")) {
                if (best == null || f.lastModified() > best.lastModified()) {
                    best = f;
                }
            }
        }
        return best;
    }

    private void openDownloader() {
        Intent i = new Intent(this, DownloadActivity.class);
        if (dlBase != null && !dlBase.isEmpty()) {
            i.putExtra("base", dlBase);
        }
        startActivityForResult(i, REQ_DL);
    }

    private void save() {
        SharedPreferences.Editor e = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        e.putString("model", modelFile == null ? "" : modelFile.getAbsolutePath());
        e.putString("ctx", ctxInput.getText().toString());
        e.putString("threads", threadsInput.getText().toString());
        e.putString("port", portInput.getText().toString());
        if (gpuToggle != null) {
            e.putBoolean("gpu", gpuToggle.isChecked());
        }
        e.apply();
    }

    private void refreshModel() {
        if (modelFile == null || !modelFile.isFile()) {
            modelText.setText(I18n.t(this,
                "模型：未选择（先点下面按钮选一个 .gguf）",
                "Model: none selected (pick a .gguf below)"));
            return;
        }
        long mb = modelFile.length() / (1024 * 1024);
        modelText.setText(I18n.t(this, "模型：", "Model: ")
                + modelFile.getName() + "  ·  " + mb + " MB");
    }

    private void pickModel() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_PICK);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (modelFile == null || !modelFile.isFile()) {
            modelFile = null;
            discoverModels();
            refreshModel();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DL && resultCode == RESULT_OK && data != null) {
            String path = data.getStringExtra("model");
            if (path != null && !path.isEmpty()) {
                File f = new File(path);
                if (f.isFile()) {
                    modelFile = f;
                    save();
                    refreshModel();
                    toast("已选择下载的模型");
                }
            }
            return;
        }
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null) {
            return;
        }
        Uri uri = data.getData();
        if (uri == null) {
            return;
        }
        String name = displayName(uri);
        File dir = new File(getFilesDir(), "models");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            toast("无法创建模型目录");
            return;
        }
        File out = new File(dir, name);
        statusText.setText(I18n.t(this, "正在复制模型：", "Copying model: ") + name);
        append("开始复制 " + name + " → " + out.getAbsolutePath());
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream fos = new FileOutputStream(out)) {
                if (in == null) {
                    throw new IllegalStateException("打不开所选文件");
                }
                byte[] buf = new byte[1024 * 1024];
                long total = 0;
                long mark = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    fos.write(buf, 0, n);
                    total += n;
                    if (total - mark >= 64L * 1024 * 1024) {
                        mark = total;
                        long mb = total / (1024 * 1024);
                        runOnUiThread(() -> statusText.setText(
                I18n.t(MainActivity.this, "正在复制… ", "Copying… ") + mb + " MB"));
                    }
                }
                runOnUiThread(() -> {
                    modelFile = out;
                    save();
                    refreshModel();
                    statusText.setText(I18n.t(this, "模型已就绪：", "Model ready: ") + name);
                    append("复制完成：" + out.getAbsolutePath());
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    statusText.setText(I18n.t(this, "复制失败：", "Copy failed: ") + e.getMessage());
                    append("[错误] " + e);
                });
            }
        }).start();
    }

    private String displayName(Uri uri) {
        String name = "model.gguf";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    if (n != null && !n.trim().isEmpty()) {
                        name = n;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return name.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private void startServer() {
        if (server != null) {
            toast("服务已经在运行");
            return;
        }
        if (modelFile == null || !modelFile.isFile()) {
            toast("请先选择模型");
            return;
        }
        int port = parseInt(portInput, 8081);
        int ctx = parseInt(ctxInput, 4096);
        int threads = parseInt(threadsInput, 0);
        boolean autoThreads = threads <= 0;
        if (autoThreads) threads = DeviceProfile.recommendedThreads();
        boolean gpu = gpuToggle != null && gpuToggle.isChecked()
                && DeviceProfile.supportsVulkan12(this);
        File bin = new File(getApplicationInfo().nativeLibraryDir, "libllama-server.so");
        if (!bin.isFile()) {
            statusText.setText(I18n.t(this,
                "缺少 llama-server：这个 APK 没有正确打包 native 库",
                "Missing llama-server: native library not packaged properly"));
            return;
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(bin.getAbsolutePath());
        cmd.add("-m");
        cmd.add(modelFile.getAbsolutePath());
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
        // 0 = 自动：用大核数量，并尝试把线程绑到大核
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
        append("启动：" + String.join(" ", cmd));
        statusText.setText(I18n.t(this,
                "正在启动（首次加载模型需要一些时间）…",
                "Starting (first load may take a while)…"));
        save();
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            pb.directory(getFilesDir());
            String libDir = getApplicationInfo().nativeLibraryDir;
            Map<String, String> env = pb.environment();
            String old = env.get("LD_LIBRARY_PATH");
            env.put("LD_LIBRARY_PATH", old == null ? libDir : libDir + ":" + old);
            Process p = pb.start();
            server = p;
            serverPort = port;
            new Thread(() -> {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        append(line);
                    }
                } catch (Exception e) {
                    append("[读取日志失败] " + e);
                }
                try {
                    int code = p.waitFor();
                    append("[进程退出] code=" + code);
                } catch (Exception ignored) {
                }
                runOnUiThread(() -> {
                    if (server == p) {
                        server = null;
                        serverPort = 0;
                        statusText.setText(I18n.t(this, "服务已停止", "Service stopped"));
                    }
                });
            }).start();
            statusText.setText(I18n.t(this, "服务启动中，端口 ", "Service starting on port ") + port);
        } catch (Exception e) {
            server = null;
            statusText.setText(I18n.t(this, "启动失败：", "Start failed: ") + e.getMessage());
            append("[错误] " + e);
        }
    }

    private void stopServer() {
        Process p = server;
        if (p == null) {
            toast("服务没有在运行");
            return;
        }
        server = null;
        serverPort = 0;
        p.destroy();
        statusText.setText(I18n.t(this, "正在停止服务…", "Stopping service…"));
        append("已请求停止服务");
        new Thread(() -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException ignored) {
            }
            if (p.isAlive()) {
                p.destroyForcibly();
            }
        }).start();
    }

    private void openChat() {
        if (server == null) {
            toast("先启动服务");
            return;
        }
        int port = parseInt(portInput, 8081);
        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra("port", port);
        startActivity(i);
    }

    private int parseInt(EditText e, int def) {
        try {
            String s = e.getText().toString().trim();
            return s.isEmpty() ? def : Integer.parseInt(s);
        } catch (Exception ignored) {
            return def;
        }
    }

    private void append(String line) {
        synchronized (LOG) {
            LOG.append(line).append('\n');
            if (LOG.length() > 200_000) {
                LOG.delete(0, LOG.length() - 150_000);
            }
        }
        runOnUiThread(MainActivity.this::renderLog);
    }

    private void renderLog() {
        synchronized (LOG) {
            logView.setText(LOG.toString());
        }
        logScroll.post(() -> logScroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    private String currentVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    private static List<Long> verParts(String v) {
        List<Long> out = new ArrayList<>();
        String s = v.trim();
        if (!s.isEmpty() && (s.charAt(0) == 'v' || s.charAt(0) == 'V')) {
            s = s.substring(1);
        }
        StringBuilder num = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (Character.isDigit(c)) {
                num.append(c);
            } else if (c == '.') {
                out.add(num.length() == 0 ? 0L : Long.parseLong(num.toString()));
                num.setLength(0);
            } else {
                break;
            }
        }
        out.add(num.length() == 0 ? 0L : Long.parseLong(num.toString()));
        return out;
    }

    private static boolean versionNewer(String current, String tag) {
        List<Long> a = verParts(current);
        List<Long> b = verParts(tag);
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            long x = i < a.size() ? a.get(i) : 0;
            long y = i < b.size() ? b.get(i) : 0;
            if (y > x) {
                return true;
            }
            if (y < x) {
                return false;
            }
        }
        return false;
    }

    private void checkUpdate() {
        statusText.setText(I18n.t(this, "正在检查更新…", "Checking updates…"));
        new Thread(() -> {
            try {
                JSONObject o = new JSONObject(httpGet(updateApi));
                String tag = o.optString("tag_name", "");
                String notes = o.optString("body", "");
                if (tag.isEmpty()) {
                    throw new IOException("更新信息缺少版本号");
                }
                String apkUrl = "";
                String apkName = "";
                long apkSize = 0;
                JSONArray assets = o.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) {
                            continue;
                        }
                        String n = a.optString("name", "");
                        if (n.toLowerCase().endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "");
                            apkName = n;
                            apkSize = a.optLong("size", 0);
                            break;
                        }
                    }
                }
                final String ft = tag;
                final String fu = apkUrl;
                final String fname = apkName;
                final long fsize = apkSize;
                final String msg = notes;
                runOnUiThread(() -> {
                    String cur = currentVersion();
                    statusText.setText(I18n.t(this, "当前 v", "Current v") + cur
                + I18n.t(this, " · 最新 ", " · latest ") + ft);
                    if (!versionNewer(cur, ft)) {
                        new AlertDialog.Builder(this)
                                .setTitle("已是最新版本")
                                .setMessage("当前版本 v" + cur)
                                .setPositiveButton("好", null)
                                .show();
                        return;
                    }
                    if (fu.isEmpty()) {
                        showError("检查更新", "新版本 " + ft
                                + " 没有 APK 资产，请到 GitHub Releases 手动下载。");
                        return;
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("发现新版本 " + ft)
                            .setMessage(truncate(msg.isEmpty() ? "（无更新说明）" : msg, 1500)
                                    + "\n\n当前版本 v" + cur)
                            .setPositiveButton("下载并安装",
                                    (d, w) -> downloadUpdate(fu, fname, fsize))
                            .setNegativeButton("取消", null)
                            .show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    statusText.setText(I18n.t(this, "检查更新失败", "Update check failed"));
                    showError("检查更新失败", e.getMessage()
                            + "\n\n请检查网络连接，或稍后重试。");
                });
            }
        }).start();
    }

    private void downloadUpdate(String url, String name, long size) {
        File dir = new File(getCacheDir(), "updates");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            showError("下载更新失败", "无法创建更新缓存目录");
            return;
        }
        final File out = new File(dir, "update.apk");
        final File part = new File(dir, "update.apk.part");
        updateCancelled = false;

        ProgressBar bar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        TextView tv = new TextView(this);
        tv.setText(I18n.t(this, "准备下载…", "Preparing download…"));
        tv.setTextColor(0xFFDDDDDD);
        tv.setPadding(dp(20), dp(12), dp(20), dp(4));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(6), dp(10), 0);
        box.addView(tv);
        box.addView(bar);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("下载更新")
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("取消", (d, w) -> {
                    updateCancelled = true;
                    HttpURLConnection c = updateConn;
                    if (c != null) {
                        try {
                            c.disconnect();
                        } catch (Exception ignored) {
                        }
                    }
                })
                .create();
        dlg.show();

        new Thread(() -> {
            HttpURLConnection conn = null;
            FileOutputStream fos = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                updateConn = conn;
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("User-Agent", "llmS-phone");
                int code = conn.getResponseCode();
                if (code / 100 != 2) {
                    throw new IOException("HTTP " + code);
                }
                long total = conn.getContentLengthLong();
                if (total <= 0) {
                    total = size;
                }
                InputStream in = conn.getInputStream();
                fos = new FileOutputStream(part);
                byte[] buf = new byte[256 * 1024];
                long got = 0;
                long last = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (updateCancelled) {
                        throw new IOException("已取消");
                    }
                    fos.write(buf, 0, n);
                    got += n;
                    long now = System.currentTimeMillis();
                    if (now - last > 300) {
                        last = now;
                        final long g = got;
                        final long t = total;
                        runOnUiThread(() -> {
                            if (t > 0) {
                                bar.setProgress((int) Math.min(100, g * 100 / t));
                            }
                            tv.setText(I18n.t(this, "下载中 ", "Downloading ") + mb(g) + (t > 0 ? " / " + mb(t) : ""));
                        });
                    }
                }
                fos.close();
                fos = null;
                if (!part.renameTo(out)) {
                    throw new IOException("重命名失败");
                }
                runOnUiThread(() -> {
                    dlg.dismiss();
                    statusText.setText(I18n.t(this, "更新已下载", "Update downloaded"));
                    installApk(out);
                });
            } catch (Exception e) {
                part.delete();
                runOnUiThread(() -> {
                    dlg.dismiss();
                    if (updateCancelled) {
                        statusText.setText(I18n.t(this, "已取消更新下载", "Update download cancelled"));
                    } else {
                        statusText.setText(I18n.t(this, "下载更新失败", "Update download failed"));
                        showError("下载更新失败", e.getMessage());
                    }
                });
            } finally {
                updateConn = null;
                if (fos != null) {
                    try {
                        fos.close();
                    } catch (IOException ignored) {
                    }
                }
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }).start();
    }

    private void installApk(File apk) {
        if (Build.VERSION.SDK_INT >= 26
                && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle("需要安装权限")
                    .setMessage("请允许 llmS-phone 安装未知应用，返回后再次点击「检查更新」即可安装。")
                    .setPositiveButton("去设置", (d, w) -> {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            showError("打开设置失败", e.getMessage());
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ApkProvider.uriFor(apk),
                "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            showError("安装失败", "系统没有找到安装器：" + e.getMessage());
        }
    }

    private String httpGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "llmS-phone");
        try {
            int code = c.getResponseCode();
            if (code / 100 != 2) {
                throw new IOException("HTTP " + code);
            }
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) {
                    sb.append(line);
                }
                return sb.toString();
            }
        } finally {
            c.disconnect();
        }
    }

    private void showError(String title, String msg) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg == null ? "未知错误" : msg)
                .setPositiveButton("好", null)
                .show();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static String mb(long n) {
        if (n <= 0) {
            return "0 MB";
        }
        double gb = n / 1024.0 / 1024.0 / 1024.0;
        if (gb >= 1.0) {
            return String.format(java.util.Locale.US, "%.2f GB", gb);
        }
        return String.format(java.util.Locale.US, "%.0f MB", n / 1024.0 / 1024.0);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
