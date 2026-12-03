package com.llms.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 模型库：独立页面，模型数量/大小、过滤、使用、参数、删除、下载。 */
public class LibraryActivity extends Activity {
    private LinearLayout list;
    private TextView summary;
    private EditText filter;
    private final List<File> models = new ArrayList<>();

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private GradientDrawable round(int color, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        if (stroke != 0) d.setStroke(dp(1), stroke);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private TextView button(String label, boolean primary) {
        TextView v = new TextView(this);
        v.setText(label);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        v.setTextColor(primary ? 0xFF101012 : 0xFFE8E8EA);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(14), dp(8), dp(14), dp(8));
        v.setBackground(primary
                ? round(0xFFE8E8EA, 0, 9)
                : round(0xFF161617, 0xFF2A2A2D, 9));
        return v;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF0F0F10);
        getWindow().setNavigationBarColor(0xFF0F0F10);
        buildUi();
        refresh();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0F0F10);
        root.setPadding(dp(16), dp(18), dp(16), 0);

        TextView title = new TextView(this);
        title.setText(I18n.t(this, "模型库", "Model library"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTextColor(0xFFF2F2F4);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        summary = new TextView(this);
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        summary.setTextColor(0xFF8B8B90);
        summary.setPadding(0, dp(4), 0, dp(12));
        root.addView(summary);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView download = button(I18n.t(this, "下载模型", "Download model"), true);
        download.setOnClickListener(v -> startActivity(new Intent(this, DownloadActivity.class)));
        actions.addView(download, new LinearLayout.LayoutParams(0, dp(38), 1f));

        TextView refresh = button(I18n.t(this, "刷新", "Refresh"), false);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        rlp.leftMargin = dp(8);
        refresh.setOnClickListener(v -> refresh());
        actions.addView(refresh, rlp);

        TextView dir = button(I18n.t(this, "目录", "Folder"), false);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        dlp.leftMargin = dp(8);
        dir.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(I18n.t(this, "模型目录", "Model folder"))
                .setMessage(new File(getFilesDir(), "models").getAbsolutePath())
                .setPositiveButton(I18n.t(this, "知道了", "OK"), null)
                .show());
        actions.addView(dir, dlp);
        root.addView(actions);

        filter = new EditText(this);
        filter.setHint(I18n.t(this, "按名称过滤模型", "Filter models by name"));
        filter.setHintTextColor(0xFF6E6E73);
        filter.setTextColor(0xFFEDEDEF);
        filter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        filter.setSingleLine(true);
        filter.setBackground(round(0xFF161617, 0xFF2A2A2D, 10));
        filter.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        flp.topMargin = dp(12);
        root.addView(filter, flp);
        filter.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                render();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, dp(16));
        scroll.addView(list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = dp(4);
        root.addView(scroll, slp);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        models.clear();
        File dir = new File(getFilesDir(), "models");
        File[] fs = dir.listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".gguf")) {
                    models.add(f);
                }
            }
        }
        models.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        long total = 0;
        for (File f : models) total += f.length();
        summary.setText(I18n.t(this,
                models.size() + " 个模型 · " + sizeText(total) + " · 量化/参数徽章快速辨认",
                models.size() + " models · " + sizeText(total) + " · quant and size badges"));
        render();
    }

    private void render() {
        if (list == null) return;
        list.removeAllViews();
        String q = filter == null ? "" : filter.getText().toString().trim().toLowerCase(Locale.US);
        int shown = 0;
        for (File f : models) {
            if (!q.isEmpty() && !f.getName().toLowerCase(Locale.US).contains(q)) continue;
            shown++;
            list.addView(modelCard(f));
        }
        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText(models.isEmpty()
                    ? I18n.t(this,
                        "还没有模型，点「下载模型」在线下载，或从设置里选择本地 GGUF。",
                        "No models yet. Tap \"Download model\", or pick a local GGUF in Settings.")
                    : I18n.t(this, "没有匹配的模型。", "No matching models."));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.setTextColor(0xFF7E7E84);
            empty.setPadding(dp(4), dp(20), dp(4), 0);
            list.addView(empty);
        }
    }

    private LinearLayout modelCard(File f) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFF161617, 0xFF2A2A2D, 12));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(10);
        card.setLayoutParams(clp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = new TextView(this);
        name.setText(baseName(f));
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        name.setTextColor(0xFFEDEDEF);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView use = button(I18n.t(this, "使用", "Use"), true);
        use.setOnClickListener(v -> useModel(f));
        top.addView(use);

        TextView params = button(I18n.t(this, "参数", "Options"), false);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        plp.leftMargin = dp(8);
        params.setOnClickListener(v -> editParams());
        top.addView(params, plp);

        TextView del = button(I18n.t(this, "删除", "Delete"), false);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        dlp.leftMargin = dp(8);
        del.setTextColor(0xFFE07A7A);
        del.setOnClickListener(v -> confirmDelete(f));
        top.addView(del, dlp);
        card.addView(top);

        TextView meta = new TextView(this);
        String quant = quantOf(f.getName());
        meta.setText(quant + " · " + sizeText(f.length()) + " · main");
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        meta.setTextColor(0xFF8B8B90);
        meta.setPadding(0, dp(5), 0, 0);
        card.addView(meta);

        TextView path = new TextView(this);
        path.setText(f.getName());
        path.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        path.setTextColor(0xFF6E6E73);
        path.setSingleLine(true);
        path.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        path.setPadding(0, dp(2), 0, 0);
        card.addView(path);
        return card;
    }

    private void useModel(File f) {
        getSharedPreferences("llms", MODE_PRIVATE).edit()
                .putString("model", f.getAbsolutePath()).apply();
        MainActivity.stopServerNow();
        final int port;
        try {
            port = Integer.parseInt(getSharedPreferences("llms", MODE_PRIVATE)
                    .getString("port", "8081").trim());
        } catch (Exception e) {
            startChat();
            return;
        }
        // 等旧服务把端口让出来，避免新服务绑定失败
        new Thread(() -> {
            for (int i = 0; i < 60; i++) {
                if (!portListening(port)) break;
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    break;
                }
            }
            runOnUiThread(this::startChat);
        }).start();
    }

    private void startChat() {
        Intent i = new Intent(this, ChatActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    private boolean portListening(int p) {
        java.net.Socket s = new java.net.Socket();
        try {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", p), 200);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void editParams() {
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText ctx = numberInput(I18n.t(this, "上下文长度", "Context length"),
                sp.getString("ctx", "4096"));
        EditText threads = numberInput(I18n.t(this, "线程数（0=自动大核）", "Threads (0 = auto big cores)"),
                sp.getString("threads", "0"));
        EditText port = numberInput(I18n.t(this, "端口", "Port"), sp.getString("port", "8081"));
        box.addView(label(I18n.t(this, "上下文长度", "Context length")));
        box.addView(ctx);
        box.addView(label(I18n.t(this, "线程数（0=自动）", "Threads (0 = auto)")));
        box.addView(threads);
        box.addView(label(I18n.t(this, "端口（线路参数）", "Port (line option)")));
        box.addView(port);
        TextView tip = new TextView(this);
        tip.setText(I18n.t(this,
                "手机端为单线路（本地 llama-server），保存后下次加载模型生效。",
                "Phone runs a single line (local llama-server). Changes apply on the next model load."));
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tip.setTextColor(0xFF7E7E84);
        tip.setPadding(0, dp(8), 0, 0);
        box.addView(tip);
        new AlertDialog.Builder(this)
                .setTitle(I18n.t(this, "模型参数 · 管线", "Model options · line"))
                .setView(box)
                .setPositiveButton(I18n.t(this, "保存", "Save"), (d, w) -> {
                    sp.edit()
                            .putString("ctx", ctx.getText().toString().trim())
                            .putString("threads", threads.getText().toString().trim())
                            .putString("port", port.getText().toString().trim())
                            .apply();
                    toast(I18n.t(this, "已保存，下次加载模型生效",
                            "Saved. Applies on the next model load"));
                })
                .setNegativeButton(I18n.t(this, "取消", "Cancel"), null)
                .show();
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTextColor(0xFF8B8B90);
        t.setPadding(0, dp(10), 0, dp(4));
        return t;
    }

    private EditText numberInput(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setSingleLine(true);
        return e;
    }

    private void confirmDelete(File f) {
        new AlertDialog.Builder(this)
                .setTitle(I18n.t(this, "删除模型", "Delete model"))
                .setMessage(I18n.t(this,
                        "确定删除 " + baseName(f) + "？文件会从手机里移除。",
                        "Delete " + baseName(f) + "? The file will be removed from the phone."))
                .setPositiveButton(I18n.t(this, "删除", "Delete"), (d, w) -> {
                    if (f.delete()) {
                        toast(I18n.t(this, "已删除", "Deleted"));
                        refresh();
                    } else {
                        toast(I18n.t(this, "删除失败", "Delete failed"));
                    }
                })
                .setNegativeButton(I18n.t(this, "取消", "Cancel"), null)
                .show();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private static String baseName(File f) {
        String n = f.getName();
        return n.toLowerCase(Locale.US).endsWith(".gguf") ? n.substring(0, n.length() - 5) : n;
    }

    private static String quantOf(String name) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?i)(iq\\d[a-z0-9_]*|q\\d[a-z0-9_]*|bf16|f16|f32)")
                .matcher(name);
        return m.find() ? m.group(1).toUpperCase(Locale.US) : "GGUF";
    }

    private static String sizeText(long n) {
        double mb = n / 1024.0 / 1024.0;
        if (mb >= 1024) return String.format(Locale.US, "%.1f GB", mb / 1024.0);
        return String.format(Locale.US, "%.0f MB", mb);
    }
}
