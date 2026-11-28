package com.llms.phone;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 初始页：聊天。右上角「设置」进入模型/服务/日志/更新控制页。
 * 服务未启动时显示引导，启动后自动加载 llama-server 的内置网页。
 */
public class ChatActivity extends Activity {
    private WebView web;
    private TextView status;
    private LinearLayout placeholder;
    private int port = 8081;
    private String loadedUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        refresh();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101014);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(10), dp(10), dp(8));
        bar.setBackgroundColor(0xFF141419);

        TextView title = new TextView(this);
        title.setText("llmS-phone");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTextColor(0xFFF2F2F2);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title);

        status = new TextView(this);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        status.setTextColor(0xFF8E8E98);
        status.setPadding(dp(12), 0, 0, 0);
        bar.addView(status, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button settings = new Button(this);
        settings.setText("设置");
        settings.setAllCaps(false);
        settings.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        settings.setOnClickListener(v ->
                startActivity(new Intent(this, MainActivity.class)));
        bar.addView(settings);
        root.addView(bar);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient());

        placeholder = new LinearLayout(this);
        placeholder.setOrientation(LinearLayout.VERTICAL);
        placeholder.setGravity(Gravity.CENTER);
        TextView t1 = new TextView(this);
        t1.setText("服务未启动");
        t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        t1.setTextColor(0xFFF2F2F2);
        t1.setTypeface(Typeface.DEFAULT_BOLD);
        t1.setGravity(Gravity.CENTER);
        placeholder.addView(t1);
        TextView t2 = new TextView(this);
        t2.setText("先在设置里选择模型并启动本地服务");
        t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t2.setTextColor(0xFF8E8E98);
        t2.setGravity(Gravity.CENTER);
        t2.setPadding(0, dp(8), 0, dp(16));
        placeholder.addView(t2);
        Button go = new Button(this);
        go.setText("打开设置");
        go.setAllCaps(false);
        go.setOnClickListener(v ->
                startActivity(new Intent(this, MainActivity.class)));
        placeholder.addView(go);

        root.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(placeholder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
        try {
            port = Integer.parseInt(sp.getString("port", "8081"));
        } catch (Exception ignored) {
            port = 8081;
        }
        boolean running = MainActivity.serverRunning();
        status.setText(running ? "服务运行中 · :" + port : "服务未启动");
        web.setVisibility(running ? WebView.VISIBLE : WebView.GONE);
        placeholder.setVisibility(running ? LinearLayout.GONE : LinearLayout.VISIBLE);
        if (running) {
            String url = "http://127.0.0.1:" + port + "/";
            if (!url.equals(loadedUrl)) {
                web.loadUrl(url);
                loadedUrl = url;
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.getVisibility() == WebView.VISIBLE && web.canGoBack()) {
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
