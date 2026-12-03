package com.llms.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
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
import java.net.URLEncoder;

/** 类似 LM Studio 的模型搜索/下载页：Hugging Face（可走 hf-mirror 镜像）。 */
public class DownloadActivity extends Activity {
    private static final String HF = "https://huggingface.co";
    private static final String MIRROR = "https://hf-mirror.com";

    private EditText query;
    private CheckBox mirror;
    private Spinner sort;
    private LinearLayout results;
    private TextView status;
    private ProgressBar bar;
    private Button cancelBtn;

    private volatile boolean cancelled = false;
    private volatile boolean downloading = false;
    private volatile HttpURLConnection activeConn = null;
    private String baseOverride;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        baseOverride = getIntent().getStringExtra("base");
        buildUi();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void buildUi() {
        int pad = dp(14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xFF101014);

        TextView title = new TextView(this);
        title.setText(I18n.t(this, "下载模型", "Download model"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTextColor(0xFFF2F2F2);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(I18n.t(this,
                "在 Hugging Face 上搜索 GGUF，选文件直接下载",
                "Search GGUF on Hugging Face and download files directly"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(0xFF8E8E98);
        sub.setPadding(0, dp(2), 0, dp(8));
        root.addView(sub);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        query = new EditText(this);
        query.setHint(I18n.t(this, "例如 qwen2.5 7b", "e.g. qwen2.5 7b"));
        query.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        query.setSingleLine(true);
        searchRow.addView(query, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button go = new Button(this);
        go.setText(I18n.t(this, "搜索", "Search"));
        go.setAllCaps(false);
        go.setOnClickListener(v -> search());
        searchRow.addView(go);
        root.addView(searchRow);

        LinearLayout optRow = new LinearLayout(this);
        optRow.setOrientation(LinearLayout.HORIZONTAL);
        optRow.setGravity(Gravity.CENTER_VERTICAL);
        mirror = new CheckBox(this);
        mirror.setText(I18n.t(this, "镜像", "Mirror"));
        mirror.setTextColor(0xFFB9B9C0);
        mirror.setChecked(true);
        optRow.addView(mirror);
        sort = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{I18n.t(this, "最佳匹配", "Best match"),
                        I18n.t(this, "最多下载", "Most downloads"),
                        I18n.t(this, "最近更新", "Recently updated")});
        sort.setAdapter(ad);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                dp(150), ViewGroup.LayoutParams.WRAP_CONTENT);
        optRow.addView(sort, slp);
        root.addView(optRow);

        status = new TextView(this);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        status.setTextColor(0xFF8AB4F8);
        status.setPadding(0, dp(4), 0, dp(6));
        root.addView(status);

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(results);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout dlRow = new LinearLayout(this);
        dlRow.setOrientation(LinearLayout.HORIZONTAL);
        dlRow.setGravity(Gravity.CENTER_VERTICAL);
        dlRow.setVisibility(LinearLayout.GONE);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        dlRow.addView(bar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cancelBtn = new Button(this);
        cancelBtn.setText(I18n.t(this, "取消", "Cancel"));
        cancelBtn.setAllCaps(false);
        cancelBtn.setOnClickListener(v -> cancel());
        dlRow.addView(cancelBtn);
        root.addView(dlRow);
        dlRow.setTag("dlRow");

        setContentView(root);
    }

    private String base() {
        if (baseOverride != null && !baseOverride.isEmpty()) {
            return baseOverride;
        }
        return mirror.isChecked() ? MIRROR : HF;
    }

    private String sortParam() {
        switch (sort.getSelectedItemPosition()) {
            case 1:
                return "&sort=downloads&direction=-1";
            case 2:
                return "&sort=lastModified&direction=-1";
            default:
                return "";
        }
    }

    private void search() {
        String q = query.getText().toString().trim();
        if (q.isEmpty()) {
            status.setText(I18n.t(this, "先输入模型名，例如 qwen2.5 7b",
                    "Enter a model name, e.g. qwen2.5 7b"));
            return;
        }
        status.setText(I18n.t(this, "正在搜索…", "Searching…"));
        results.removeAllViews();
        final String url = base() + "/api/models?search=" + enc(q) + "&filter=gguf&limit=30" + sortParam();
        new Thread(() -> {
            try {
                JSONArray arr = new JSONArray(get(url));
                runOnUiThread(() -> renderHits(arr));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(
                        I18n.t(this, "搜索失败：", "Search failed: ") + e.getMessage()));
            }
        }).start();
    }

    private void renderHits(JSONArray arr) {
        results.removeAllViews();
        status.setText(I18n.t(this, "找到 ", "Found ") + arr.length()
                + I18n.t(this, " 个 GGUF 仓库", " GGUF repos"));
        if (arr.length() == 0) {
            addText(I18n.t(this,
                    "没有结果，换个关键词或取消「镜像」再试。",
                    "No results. Try another keyword or turn off Mirror."), 12, 0xFF8E8E98);
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String id = o.optString("id", "");
            if (id.isEmpty()) {
                continue;
            }
            long downloads = o.optLong("downloads", 0);
            String updated = o.optString("lastModified", "");
            if (updated.isEmpty()) {
                updated = o.optString("last_modified", "");
            }
            addHit(id, downloads, updated);
        }
    }

    private void addHit(String id, long downloads, String updated) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(8), dp(8), dp(8), dp(8));
        card.setBackgroundColor(0xFF1A1A20);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(id);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        name.setTextColor(0xFFEDEDED);
        left.addView(name);
        TextView meta = new TextView(this);
        meta.setText(I18n.t(this, "下载 ", "Downloads ") + downloads
                + (updated.isEmpty() ? "" : " · " + updated));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        meta.setTextColor(0xFF8E8E98);
        left.addView(meta);
        card.addView(left, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button files = new Button(this);
        files.setText(I18n.t(this, "查看文件", "View files"));
        files.setAllCaps(false);
        files.setOnClickListener(v -> loadFiles(id));
        card.addView(files);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(4));
        results.addView(card, lp);
    }

    private void loadFiles(String repo) {
        status.setText(I18n.t(this, "正在读取文件列表…", "Loading file list…"));
        final String base = base();
        final String url = base + "/api/models/" + repo + "?blobs=true";
        new Thread(() -> {
            try {
                JSONArray siblings = fetchSiblings(url);
                if (siblings == null) {
                    siblings = fetchSiblings(base + "/api/models/" + repo);
                }
                if (siblings == null) {
                    throw new IOException("仓库信息解析失败");
                }
                final JSONArray files = siblings;
                runOnUiThread(() -> showFiles(repo, base, files));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(
                        I18n.t(this, "读取失败：", "Load failed: ") + e.getMessage()));
            }
        }).start();
    }

    private JSONArray fetchSiblings(String url) {
        try {
            JSONObject o = new JSONObject(get(url));
            JSONArray sib = o.optJSONArray("siblings");
            if (sib == null) {
                return null;
            }
            JSONArray out = new JSONArray();
            for (int i = 0; i < sib.length(); i++) {
                JSONObject f = sib.optJSONObject(i);
                if (f == null) {
                    continue;
                }
                String name = f.optString("rfilename", "");
                if (name.toLowerCase().endsWith(".gguf")) {
                    JSONObject item = new JSONObject();
                    item.put("name", name);
                    item.put("size", f.optLong("size", 0));
                    out.put(item);
                }
            }
            // 按大小升序（小模型在前）
            JSONArray sorted = new JSONArray();
            while (out.length() > 0) {
                int best = 0;
                for (int i = 1; i < out.length(); i++) {
                    if (out.getJSONObject(i).optLong("size", 0)
                            < out.getJSONObject(best).optLong("size", 0)) {
                        best = i;
                    }
                }
                sorted.put(out.getJSONObject(best));
                out.remove(best);
            }
            return sorted;
        } catch (Exception e) {
            return null;
        }
    }

    private void showFiles(String repo, String base, JSONArray files) {
        if (files.length() == 0) {
            status.setText(I18n.t(this, "这个仓库里没有 .gguf 文件",
                    "No .gguf files in this repo"));
            return;
        }
        status.setText(files.length() + I18n.t(this, " 个 GGUF 文件", " GGUF files"));
        final String[] labels = new String[files.length()];
        final String[] names = new String[files.length()];
        final long[] sizes = new long[files.length()];
        for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.optJSONObject(i);
            names[i] = f.optString("name", "model.gguf");
            sizes[i] = f.optLong("size", 0);
            labels[i] = names[i] + (sizes[i] > 0 ? "  ·  " + mb(sizes[i]) : "");
        }
        new AlertDialog.Builder(this)
                .setTitle(repo)
                .setItems(labels, (d, which) -> startDownload(base, repo, names[which], sizes[which]))
                .show();
    }

    private void startDownload(String base, String repo, String file, long size) {
        if (downloading) {
            toast(I18n.t(this, "已有下载在进行", "A download is already running"));
            return;
        }
        File dir = new File(getFilesDir(), "models");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            toast(I18n.t(this, "无法创建模型目录", "Cannot create model folder"));
            return;
        }
        File out = unique(dir, safeName(file));
        File part = new File(dir, out.getName() + ".part");
        String url = base + "/" + repo + "/resolve/main/" + encPath(file);
        cancelled = false;
        downloading = true;
        showProgress(true);
        status.setText(I18n.t(this, "开始下载：", "Downloading: ") + out.getName());
        new Thread(() -> {
            HttpURLConnection conn = null;
            FileOutputStream fos = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                activeConn = conn;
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
                    if (cancelled) {
                        throw new InterruptedException("cancelled");
                    }
                    fos.write(buf, 0, n);
                    got += n;
                    long now = System.currentTimeMillis();
                    if (now - last > 300) {
                        last = now;
                        final long g = got;
                        final long t = total;
                        runOnUiThread(() -> updateProgress(g, t));
                    }
                }
                fos.close();
                fos = null;
                if (!part.renameTo(out)) {
                    throw new IOException("重命名失败");
                }
                final long g = got;
                runOnUiThread(() -> {
                    downloading = false;
                    showProgress(false);
                    status.setText(I18n.t(this, "下载完成：", "Downloaded: ") + out.getName()
                            + "（" + mb(g) + "）");
                    setResult(RESULT_OK, new Intent().putExtra("model", out.getAbsolutePath()));
                    toast(I18n.t(this, "已下载到 models/", "Saved to models/"));
                });
            } catch (Exception e) {
                try {
                    if (fos != null) {
                        fos.close();
                    }
                } catch (IOException ignored) {
                }
                part.delete();
                final boolean wasCancel = cancelled;
                runOnUiThread(() -> {
                    downloading = false;
                    showProgress(false);
                    status.setText(wasCancel
                            ? I18n.t(this, "已取消下载", "Download cancelled")
                            : I18n.t(this, "下载失败：", "Download failed: ") + e.getMessage());
                });
            } finally {
                activeConn = null;
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }).start();
    }

    private void cancel() {
        cancelled = true;
        HttpURLConnection c = activeConn;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Exception ignored) {
            }
        }
    }

    private void showProgress(boolean on) {
        ViewGroup vg = (ViewGroup) bar.getParent();
        vg.setVisibility(on ? LinearLayout.VISIBLE : LinearLayout.GONE);
        if (on) {
            bar.setProgress(0);
        }
    }

    private void updateProgress(long got, long total) {
        if (total > 0) {
            bar.setProgress((int) Math.min(100, got * 100 / total));
            status.setText(I18n.t(this, "下载中 ", "Downloading ") + mb(got) + " / " + mb(total));
        } else {
            status.setText(I18n.t(this, "下载中 ", "Downloading ") + mb(got));
        }
    }

    private void addText(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setPadding(dp(4), dp(8), dp(4), dp(8));
        results.addView(t);
    }

    private String get(String url) throws Exception {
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

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return s;
        }
    }

    private static String encPath(String s) {
        String[] parts = s.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(enc(parts[i]));
        }
        return sb.toString();
    }

    private static String safeName(String file) {
        String base = file;
        int i = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (i >= 0) {
            base = base.substring(i + 1);
        }
        base = base.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return base.isEmpty() ? "model.gguf" : base;
    }

    private static File unique(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) {
            return f;
        }
        String stem = name;
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            stem = name.substring(0, dot);
            ext = name.substring(dot);
        }
        for (int i = 1; i < 1000; i++) {
            File c = new File(dir, stem + "-" + i + ext);
            if (!c.exists()) {
                return c;
            }
        }
        return f;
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
