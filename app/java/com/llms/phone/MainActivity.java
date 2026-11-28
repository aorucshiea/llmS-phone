package com.llms.phone;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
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
    private static final StringBuilder LOG = new StringBuilder();

    private EditText ctxInput;
    private EditText threadsInput;
    private EditText portInput;
    private TextView modelText;
    private TextView statusText;
    private TextView logView;
    private ScrollView logScroll;
    private File modelFile;
    private String dlBase;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.i("llmS", "onCreate");
        buildUi();
        dlBase = getIntent().getStringExtra("dl_base");
        restore();
        discoverModels();
        refreshModel();
        if (getIntent().getBooleanExtra("open_download", false)) {
            openDownloader();
        }
        if (server != null) {
            statusText.setText("服务已在运行");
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

        TextView title = new TextView(this);
        title.setText("llmS-phone");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTextColor(0xFFF2F2F2);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("本机 llama.cpp 推理 · 单文件 APK");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(0xFF8E8E98);
        sub.setPadding(0, dp(2), 0, dp(10));
        root.addView(sub);

        modelText = new TextView(this);
        modelText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        modelText.setTextColor(0xFFB9B9C0);
        modelText.setPadding(0, 0, 0, dp(8));
        root.addView(modelText);

        LinearLayout pickRow = new LinearLayout(this);
        pickRow.setOrientation(LinearLayout.HORIZONTAL);
        Button pick = new Button(this);
        pick.setText("选择本地模型");
        pick.setAllCaps(false);
        pick.setOnClickListener(v -> pickModel());
        pickRow.addView(pick, weight());
        Button download = new Button(this);
        download.setText("下载模型");
        download.setAllCaps(false);
        download.setOnClickListener(v -> openDownloader());
        pickRow.addView(download, weight());
        root.addView(pickRow);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(8), 0, dp(4));
        ctxInput = num("上下文 4096", 1);
        threadsInput = num("线程 自动", 1);
        portInput = num("端口 8081", 1);
        row.addView(ctxInput);
        row.addView(threadsInput);
        row.addView(portInput);
        root.addView(row);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button start = new Button(this);
        start.setText("启动");
        start.setAllCaps(false);
        start.setOnClickListener(v -> startServer());
        Button stop = new Button(this);
        stop.setText("停止");
        stop.setAllCaps(false);
        stop.setOnClickListener(v -> stopServer());
        Button chat = new Button(this);
        chat.setText("打开聊天");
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
        e.apply();
    }

    private void refreshModel() {
        if (modelFile == null || !modelFile.isFile()) {
            modelText.setText("模型：未选择（先点下面按钮选一个 .gguf）");
            return;
        }
        long mb = modelFile.length() / (1024 * 1024);
        modelText.setText("模型：" + modelFile.getName() + "  ·  " + mb + " MB");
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
        statusText.setText("正在复制模型：" + name);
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
                        runOnUiThread(() -> statusText.setText("正在复制… " + mb + " MB"));
                    }
                }
                runOnUiThread(() -> {
                    modelFile = out;
                    save();
                    refreshModel();
                    statusText.setText("模型已就绪：" + name);
                    append("复制完成：" + out.getAbsolutePath());
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    statusText.setText("复制失败：" + e.getMessage());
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
        File bin = new File(getApplicationInfo().nativeLibraryDir, "libllama-server.so");
        if (!bin.isFile()) {
            statusText.setText("缺少 llama-server：这个 APK 没有正确打包 native 库");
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
        if (threads > 0) {
            cmd.add("-t");
            cmd.add(String.valueOf(threads));
        }
        append("启动：" + String.join(" ", cmd));
        statusText.setText("正在启动（首次加载模型需要一些时间）…");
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
                        statusText.setText("服务已停止");
                    }
                });
            }).start();
            statusText.setText("服务启动中，端口 " + port);
        } catch (Exception e) {
            server = null;
            statusText.setText("启动失败：" + e.getMessage());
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
        p.destroy();
        statusText.setText("正在停止服务…");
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

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
