package com.llms.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** 插件管理：安装示例、启用/停用、打开插件自带 UI、删除。 */
public class PluginsActivity extends Activity {
    private LinearLayout list;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF0F0F10);
        getWindow().setNavigationBarColor(0xFF0F0F10);
        PluginManager.ensureSample(this);
        buildUi();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0F0F10);
        root.setPadding(dp(16), dp(18), dp(16), 0);

        TextView title = new TextView(this);
        title.setText(I18n.t(this, "插件", "Plugins"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTextColor(0xFFF2F2F4);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(I18n.t(this,
                "能力插件 · 界面插件 · 目录 + plugin.json",
                "Capabilities · UI plugins · folder + plugin.json"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(0xFF8B8B90);
        sub.setPadding(0, dp(4), 0, dp(12));
        root.addView(sub);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, dp(16));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        Kernel.reload(this);
        Kernel.Context k = Kernel.get(this);
        list.removeAllViews();
        list.addView(kernelCard(k));
        List<PluginManager.Plugin> ps = PluginManager.load(this);
        if (ps.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(I18n.t(this,
                    "还没有外部插件。点下面安装一个示例界面插件。",
                    "No external plugins yet. Install the sample UI plugin below."));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.setTextColor(0xFF7E7E84);
            empty.setPadding(dp(4), dp(12), dp(4), dp(16));
            list.addView(empty);

            TextView install = button(I18n.t(this, "安装示例插件", "Install sample plugin"), true);
            install.setOnClickListener(v -> {
                PluginManager.ensureSample(this);
                Kernel.reload(this);
                refresh();
            });
            list.addView(install);
            return;
        }
        for (PluginManager.Plugin p : ps) {
            list.addView(card(p));
        }
    }

    /** 内核面板：预设、服务、页面贡献和每个插件的开关。 */
    private LinearLayout kernelCard(Kernel.Context k) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFF161617, 0xFF2A2A2D, 12));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(10);
        card.setLayoutParams(clp);

        TextView title = new TextView(this);
        title.setText(I18n.t(this, "内核", "Kernel"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTextColor(0xFFEDEDEF);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        StringBuilder meta = new StringBuilder();
        meta.append("standard".equals(k.preset())
                ? I18n.t(this, "标准预设", "Standard preset")
                : I18n.t(this, "极简预设", "Minimal preset"));
        meta.append(" · ").append(k.plugins().size())
                .append(I18n.t(this, " 个插件", " plugins"));
        meta.append(" · ").append(k.services().length)
                .append(I18n.t(this, " 个服务", " services"));
        meta.append(" · ").append(k.pages().size())
                .append(I18n.t(this, " 个页面", " pages"));
        TextView sub = new TextView(this);
        sub.setText(meta.toString());
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub.setTextColor(0xFF8B8B90);
        sub.setPadding(0, dp(3), 0, dp(8));
        card.addView(sub);

        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView std = button(I18n.t(this, "标准预设", "Standard"),
                "standard".equals(k.preset()));
        std.setOnClickListener(v -> {
            Kernel.setPreset(this, "standard");
            refresh();
        });
        presetRow.addView(std);
        TextView min = button(I18n.t(this, "极简预设", "Minimal"),
                "minimal".equals(k.preset()));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.leftMargin = dp(8);
        min.setOnClickListener(v -> {
            Kernel.setPreset(this, "minimal");
            refresh();
        });
        presetRow.addView(min, mlp);
        card.addView(presetRow);

        StringBuilder pageLine = new StringBuilder(I18n.t(this, "页面：", "Pages: "));
        for (int i = 0; i < k.pages().size(); i++) {
            if (i > 0) pageLine.append(" · ");
            pageLine.append(k.pages().get(i).title);
        }
        TextView pages = new TextView(this);
        pages.setText(pageLine.toString());
        pages.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        pages.setTextColor(0xFF8B8B90);
        pages.setPadding(0, dp(8), 0, dp(2));
        card.addView(pages);

        StringBuilder svc = new StringBuilder(I18n.t(this, "服务：", "Services: "));
        String[] names = k.services();
        for (int i = 0; i < names.length; i++) {
            if (i > 0) svc.append(" · ");
            svc.append(names[i]);
        }
        TextView services = new TextView(this);
        services.setText(svc.toString());
        services.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        services.setTextColor(0xFF8B8B90);
        services.setPadding(0, 0, 0, dp(6));
        card.addView(services);

        for (Kernel.PluginInfo info : k.plugins()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(5), 0, dp(5));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);

            TextView name = new TextView(this);
            name.setText(info.name + "  " + info.id);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            name.setTextColor(0xFFE8E8EA);
            texts.addView(name);

            StringBuilder detail = new StringBuilder();
            if (info.inject.length > 0) {
                detail.append(I18n.t(this, "依赖 ", "in "));
                for (int i = 0; i < info.inject.length; i++) {
                    if (i > 0) detail.append(", ");
                    detail.append(info.inject[i]);
                }
            }
            if (info.provides.length > 0) {
                if (detail.length() > 0) detail.append("   ");
                detail.append(I18n.t(this, "提供 ", "out "));
                for (int i = 0; i < info.provides.length; i++) {
                    if (i > 0) detail.append(", ");
                    detail.append(info.provides[i]);
                }
            }
            if (info.error != null) {
                if (detail.length() > 0) detail.append("  ");
                detail.append(info.error);
            }
            if (detail.length() > 0) {
                TextView d = new TextView(this);
                d.setText(detail.toString());
                d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                d.setTextColor(info.error != null ? 0xFFE07A7A : 0xFF7E7E84);
                texts.addView(d);
            }
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView toggle = button(info.enabled
                    ? I18n.t(this, "停用", "Disable")
                    : I18n.t(this, "启用", "Enable"), false);
            toggle.setOnClickListener(v -> {
                Kernel.setPluginEnabled(this, info.id, !info.enabled);
                refresh();
            });
            row.addView(toggle);
            card.addView(row);
        }
        return card;
    }

    private LinearLayout card(PluginManager.Plugin p) {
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
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(p.name);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        name.setTextColor(0xFFEDEDEF);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(name);
        TextView meta = new TextView(this);
        meta.setText("v" + p.version + " · "
                + I18n.t(this, p.uiEntry != null ? "含界面" : "能力插件",
                        p.uiEntry != null ? "with UI" : "capability")
                + " · " + I18n.t(this, p.enabled ? "已启用" : "已停用",
                        p.enabled ? "enabled" : "disabled"));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        meta.setTextColor(0xFF8B8B90);
        meta.setPadding(0, dp(3), 0, 0);
        titles.addView(meta);
        top.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (p.uiEntry != null && p.enabled) {
            TextView open = button(I18n.t(this, "打开界面", "Open UI"), true);
            open.setOnClickListener(v -> {
                Intent i = new Intent(this, PluginUiActivity.class);
                i.putExtra("plugin_id", p.id);
                startActivity(i);
            });
            top.addView(open);
        }
        card.addView(top);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(10), 0, 0);

        TextView toggle = button(I18n.t(this, p.enabled ? "停用" : "启用",
                p.enabled ? "Disable" : "Enable"), false);
        toggle.setOnClickListener(v -> {
            PluginManager.setEnabled(this, p.id, !p.enabled);
            Kernel.reload(this);
            refresh();
        });
        actions.addView(toggle);

        TextView del = button(I18n.t(this, "删除", "Delete"), false);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.leftMargin = dp(8);
        del.setTextColor(0xFFE07A7A);
        del.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(I18n.t(this, "删除插件", "Delete plugin"))
                .setMessage(I18n.t(this,
                        "确定删除 " + p.name + "？插件目录会从手机里移除。",
                        "Delete " + p.name + "? Its folder will be removed from the phone."))
                .setPositiveButton(I18n.t(this, "删除", "Delete"), (d, w) -> {
                    PluginManager.delete(this, p);
                    Kernel.reload(this);
                    Toast.makeText(this, I18n.t(this, "已删除", "Deleted"),
                            Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNegativeButton(I18n.t(this, "取消", "Cancel"), null)
                .show());
        actions.addView(del, dlp);
        card.addView(actions);
        return card;
    }
}
