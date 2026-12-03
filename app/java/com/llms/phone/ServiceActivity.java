package com.llms.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;

/** 服务：端点、API、已加载模型、线路（管线）与后端日志。 */
public class ServiceActivity extends Activity {
    private TextView statusText;
    private TextView endpointText;
    private TextView loadedText;
    private TextView lineStatus;
    private TextView logView;
    private ScrollView logScroll;
    private String lastLog = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            handler.postDelayed(this, 1000);
        }
    };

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
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        v.setTextColor(primary ? 0xFF101012 : 0xFFE8E8EA);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(13), dp(7), dp(13), dp(7));
        v.setBackground(primary
                ? round(0xFFE8E8EA, 0, 8)
                : round(0xFF161617, 0xFF2A2A2D, 8));
        return v;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(0xFF161617, 0xFF2A2A2D, 12));
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView heading(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setTextColor(0xFFF0F0F2);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView muted(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTextColor(0xFF8B8B90);
        t.setPadding(0, dp(6), 0, 0);
        return t;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF0F0F10);
        getWindow().setNavigationBarColor(0xFF0F0F10);
        buildUi();
    }

    private void buildUi() {
        ScrollView root = new ScrollView(this);
        root.setBackgroundColor(0xFF0F0F10);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(18), dp(16), dp(20));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(I18n.t(this, "服务", "Service"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTextColor(0xFFF2F2F4);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        statusText = new TextView(this);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusText.setPadding(dp(10), dp(4), dp(10), dp(4));
        header.addView(statusText);
        box.addView(header);

        endpointText = new TextView(this);
        endpointText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        endpointText.setTextColor(0xFF8B8B90);
        endpointText.setPadding(0, dp(4), 0, dp(14));
        box.addView(endpointText);

        // 端点与 API
        LinearLayout api = card();
        api.addView(heading(I18n.t(this, "端点 · OpenAI 兼容", "Endpoints · OpenAI compatible")));
        api.addView(muted("POST  /v1/chat/completions   "
                + I18n.t(this, "对话补全", "chat completions")));
        api.addView(muted("POST  /v1/completions   "
                + I18n.t(this, "文本补全", "text completions")));
        api.addView(muted("GET   /health   " + I18n.t(this, "健康检查", "health check")));
        api.addView(muted("GET   /lines   "
                + I18n.t(this, "线路与运行状态", "lines and runtime status")));
        api.addView(muted("GET   /   "
                + I18n.t(this, "内置 llama.cpp 网页界面", "built-in llama.cpp web UI")));
        box.addView(api);

        // 已加载模型
        LinearLayout loaded = card();
        LinearLayout lh = new LinearLayout(this);
        lh.setOrientation(LinearLayout.HORIZONTAL);
        lh.setGravity(Gravity.CENTER_VERTICAL);
        lh.addView(heading(I18n.t(this, "已加载模型", "Loaded model")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        loadedText = new TextView(this);
        loadedText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        loadedText.setTextColor(0xFF8B8B90);
        lh.addView(loadedText);
        loaded.addView(lh);

        TextView loadedName = new TextView(this);
        loadedName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        loadedName.setTextColor(0xFFEDEDEF);
        loadedName.setPadding(0, dp(10), 0, 0);
        loadedName.setTag("loaded-name");
        loaded.addView(loadedName);
        box.addView(loaded);

        // 线路 / 管线
        LinearLayout line = card();
        LinearLayout lineHead = new LinearLayout(this);
        lineHead.setOrientation(LinearLayout.HORIZONTAL);
        lineHead.setGravity(Gravity.CENTER_VERTICAL);
        lineHead.addView(heading(I18n.t(this, "线路", "Line")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView manage = button(I18n.t(this, "管理线路", "Manage line"), false);
        manage.setOnClickListener(v -> editLine());
        lineHead.addView(manage);
        line.addView(lineHead);

        LinearLayout lineRow = new LinearLayout(this);
        lineRow.setOrientation(LinearLayout.VERTICAL);
        lineRow.setPadding(0, dp(10), 0, 0);

        LinearLayout mainRow = new LinearLayout(this);
        mainRow.setOrientation(LinearLayout.HORIZONTAL);
        mainRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView dot = new TextView(this);
        dot.setText("●");
        dot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        dot.setTextColor(0xFF6E6E73);
        dot.setPadding(0, 0, dp(8), 0);
        dot.setTag("line-dot");
        mainRow.addView(dot);

        TextView lineName = new TextView(this);
        lineName.setText("main");
        lineName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        lineName.setTextColor(0xFFEDEDEF);
        mainRow.addView(lineName);

        TextView def = new TextView(this);
        def.setText(I18n.t(this, "默认", "default"));
        def.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        def.setTextColor(0xFFB9B9BE);
        def.setPadding(dp(8), dp(2), dp(8), dp(2));
        def.setBackground(round(0xFF262A3A, 0, 6));
        LinearLayout.LayoutParams defLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        defLp.leftMargin = dp(8);
        mainRow.addView(def, defLp);
        lineRow.addView(mainRow);

        lineStatus = new TextView(this);
        lineStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        lineStatus.setTextColor(0xFF8B8B90);
        lineStatus.setPadding(dp(18), dp(4), 0, 0);
        lineRow.addView(lineStatus);

        LinearLayout lineActions = new LinearLayout(this);
        lineActions.setOrientation(LinearLayout.HORIZONTAL);
        lineActions.setPadding(dp(18), dp(8), 0, 0);

        TextView openChat = button(I18n.t(this, "打开聊天", "Open chat"), true);
        openChat.setOnClickListener(v -> startActivity(new Intent(this, ChatActivity.class)));
        lineActions.addView(openChat);

        TextView stop = button(I18n.t(this, "停止", "Stop"), false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        stop.setOnClickListener(v -> {
            MainActivity.stopServerNow();
            toast(I18n.t(this, "已停止服务", "Service stopped"));
            updateStatus();
        });
        lineActions.addView(stop, slp);
        lineRow.addView(lineActions);
        line.addView(lineRow);
        box.addView(line);

        // 后端日志
        LinearLayout logs = card();
        LinearLayout lgh = new LinearLayout(this);
        lgh.setOrientation(LinearLayout.HORIZONTAL);
        lgh.setGravity(Gravity.CENTER_VERTICAL);
        lgh.addView(heading(I18n.t(this, "后端日志", "Backend log")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView refresh = button(I18n.t(this, "刷新", "Refresh"), false);
        refresh.setOnClickListener(v -> updateStatus());
        lgh.addView(refresh);
        logs.addView(lgh);

        logScroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        logView.setTextColor(0xFFC9C9CD);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setPadding(0, dp(8), 0, 0);
        logScroll.addView(logView);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(200));
        llp.topMargin = dp(6);
        logs.addView(logScroll, llp);
        box.addView(logs);

        root.addView(box);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private int port() {
        if (MainActivity.serverRunning() && MainActivity.serverPort > 0) {
            return MainActivity.serverPort;
        }
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        try {
            return Integer.parseInt(sp.getString("port", "8081").trim());
        } catch (Exception e) {
            return 8081;
        }
    }

    private void updateStatus() {
        if (statusText == null) return;
        boolean running = MainActivity.serverRunning();
        statusText.setText(running
                ? I18n.t(this, "运行中", "Running")
                : I18n.t(this, "未启动", "Stopped"));
        statusText.setTextColor(running ? 0xFF53C27C : 0xFF8B8B90);
        endpointText.setText(I18n.t(this, "OpenAI 兼容端点 · 127.0.0.1:",
                        "OpenAI endpoint · 127.0.0.1:") + port()
                + (running ? I18n.t(this, " · 正在加载模型时状态可能延迟",
                        " · status may lag while a model loads") : ""));

        String model;
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        model = sp.getString("model", "");
        String name = model.isEmpty() ? "" : new File(model).getName().replaceAll("(?i)\\.gguf$", "");
        View lv = findViewById(android.R.id.content);
        TextView loadedName = findTagged(lv, "loaded-name");
        if (loadedName != null) {
            loadedName.setText(name.isEmpty()
                    ? I18n.t(this, "当前没有加载的模型。", "No model loaded.")
                    : name);
            loadedName.setTextColor(name.isEmpty() ? 0xFF8B8B90 : 0xFFEDEDEF);
        }
        loadedText.setText(running
                ? I18n.t(this, "1 个后端", "1 backend")
                : I18n.t(this, "0 个后端", "0 backends"));

        TextView dot = findTagged(lv, "line-dot");
        if (dot != null) dot.setTextColor(running ? 0xFF53C27C : 0xFF6E6E73);
        int count = 0;
        File[] fs = new File(getFilesDir(), "models").listFiles();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".gguf")) count++;
            }
        }
        lineStatus.setText(I18n.t(this, running ? "运行中" : "空闲",
                        running ? "Running" : "Idle")
                + " · " + count + I18n.t(this, " 个模型", " models") + " · b12823");

        String logs = MainActivity.logs();
        if (!logs.equals(lastLog)) {
            lastLog = logs;
            int start = Math.max(0, logs.length() - 20000);
            logView.setText(logs.substring(start));
            logScroll.post(() -> logScroll.fullScroll(ScrollView.FOCUS_DOWN));
        }
    }

    private TextView findTagged(View root, String tag) {
        if (root.getTag() != null && root.getTag().equals(tag)) {
            return root instanceof TextView ? (TextView) root : null;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView t = findTagged(g.getChildAt(i), tag);
                if (t != null) return t;
            }
        }
        return null;
    }

    private void editLine() {
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText port = input(I18n.t(this, "端口", "Port"), sp.getString("port", "8081"));
        EditText ctx = input(I18n.t(this, "上下文长度", "Context length"), sp.getString("ctx", "4096"));
        EditText threads = input(I18n.t(this, "线程数（0=自动大核）", "Threads (0 = auto big cores)"), sp.getString("threads", "0"));
        box.addView(muted(I18n.t(this,
                "手机端为单线路（main · 本地 llama-server），以下参数对整条线路生效。",
                "Phone has a single line (main · local llama-server); these options apply to it.")));
        box.addView(port);
        box.addView(ctx);
        box.addView(threads);
        new AlertDialog.Builder(this)
                .setTitle(I18n.t(this, "管理线路 · main", "Manage line · main"))
                .setView(box)
                .setPositiveButton(I18n.t(this, "保存", "Save"), (d, w) -> {
                    sp.edit()
                            .putString("port", port.getText().toString().trim())
                            .putString("ctx", ctx.getText().toString().trim())
                            .putString("threads", threads.getText().toString().trim())
                            .apply();
                    toast(I18n.t(this, "已保存，下次启动生效",
                            "Saved. Applies on the next start"));
                    updateStatus();
                })
                .setNegativeButton(I18n.t(this, "取消", "Cancel"), null)
                .show();
    }

    private EditText input(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setHintTextColor(0xFF6E6E73);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setSingleLine(true);
        return e;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
