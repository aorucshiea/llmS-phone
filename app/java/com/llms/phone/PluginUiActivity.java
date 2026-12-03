package com.llms.phone;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;

/** 承载插件自带 UI（plugin.json 的 ui.entry），并提供宿主信息桥。 */
public class PluginUiActivity extends Activity {
    private WebView web;
    private PluginManager.Plugin plugin;

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF0F0F10);
        getWindow().setNavigationBarColor(0xFF0F0F10);
        String id = getIntent().getStringExtra("plugin_id");
        plugin = PluginManager.find(this, id == null ? "" : id);
        if (plugin == null || !plugin.enabled || plugin.uiEntry == null) {
            Toast.makeText(this, "插件不存在或没有 UI", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        buildUi();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0F0F10);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(12), dp(6));

        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        back.setTextColor(0xFFE8E8EA);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView title = new TextView(this);
        title.setText(plugin.name);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTextColor(0xFFF2F2F4);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView ver = new TextView(this);
        ver.setText(plugin.version == null ? "" : plugin.version);
        ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        ver.setTextColor(0xFF7E7E84);
        bar.addView(ver);
        root.addView(bar);

        web = new WebView(this);
        web.setBackgroundColor(0xFF0F0F10);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        web.addJavascriptInterface(new Host(), "LLMSHost");
        try {
            web.loadUrl("file://" + plugin.uiEntry.getAbsolutePath());
        } catch (Exception e) {
            Toast.makeText(this, "插件界面加载失败", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        root.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    public class Host {
        @JavascriptInterface
        public String info() {
            JSONObject o = new JSONObject();
            try {
                SharedPreferences sp = getSharedPreferences("llms", MODE_PRIVATE);
                String path = sp.getString("model", "");
                String name = path.isEmpty() ? "" : new File(path).getName().replaceAll("(?i)\\.gguf$", "");
                int port = 8081;
                try {
                    port = Integer.parseInt(sp.getString("port", "8081").trim());
                } catch (Exception ignored) {
                }
                o.put("model", name);
                o.put("running", MainActivity.serverRunning());
                o.put("port", MainActivity.serverRunning() && MainActivity.serverPort > 0
                        ? MainActivity.serverPort : port);
                o.put("theme", "dark");
                o.put("lang", I18n.lang(PluginUiActivity.this));
            } catch (Exception ignored) {
            }
            return o.toString();
        }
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
        if (web != null) {
            ViewGroup parent = (ViewGroup) web.getParent();
            if (parent != null) parent.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
