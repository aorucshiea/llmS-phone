package com.llms.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** 工作区：名称 + 项目目录（可选），新会话按当前工作区归档。 */
public class WorkspaceActivity extends Activity {
    private static final int REQ_TREE = 41;
    private LinearLayout list;
    private TextView subtitle;
    private String pendingName = "";
    private String pendingPath = "";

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
        buildUi();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0F0F10);
        root.setPadding(dp(16), dp(18), dp(16), 0);

        TextView title = new TextView(this);
        title.setText(I18n.t(this, "工作区", "Workspaces"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTextColor(0xFFF2F2F4);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        subtitle = new TextView(this);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subtitle.setTextColor(0xFF8B8B90);
        subtitle.setPadding(0, dp(4), 0, dp(12));
        root.addView(subtitle);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView add = button(I18n.t(this, "新建工作区", "New workspace"), true);
        add.setOnClickListener(v -> {
            pendingName = "";
            pendingPath = "";
            addDialog();
        });
        actions.addView(add);
        root.addView(actions);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, dp(20));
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
        list.removeAllViews();
        String current = WorkspaceStore.current(this);
        WorkspaceStore.Workspace cur = WorkspaceStore.find(this, current);
        subtitle.setText(cur == null
                ? I18n.t(this, "会话按工作区归档 · 当前：全部会话",
                        "Chats grouped by workspace · Current: all chats")
                : I18n.t(this, "会话按工作区归档 · 当前：", "Chats grouped by workspace · Current: ")
                        + cur.title());

        if (cur != null) {
            TextView all = button(I18n.t(this, "显示全部会话", "Show all chats"), false);
            all.setOnClickListener(v -> {
                WorkspaceStore.setCurrent(this, "");
                refresh();
                Toast.makeText(this, I18n.t(this,
                        "侧栏恢复显示全部会话", "Sidebar shows all chats again"),
                        Toast.LENGTH_SHORT).show();
            });
            LinearLayout row = new LinearLayout(this);
            row.setPadding(0, 0, 0, dp(4));
            row.addView(all);
            list.addView(row);
        }

        List<WorkspaceStore.Workspace> ws = WorkspaceStore.load(this);
        if (ws.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(I18n.t(this,
                    "还没有工作区。点「新建工作区」创建，可选一个项目目录。",
                    "No workspaces yet. Tap \"New workspace\", optionally picking a project folder."));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.setTextColor(0xFF7E7E84);
            empty.setPadding(dp(4), dp(12), dp(4), dp(16));
            list.addView(empty);
            return;
        }
        for (WorkspaceStore.Workspace w : ws) {
            list.addView(card(w, w.id.equals(current)));
        }
    }

    private LinearLayout card(WorkspaceStore.Workspace w, boolean current) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFF161617, 0xFF2A2A2D, 12));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(10);
        card.setLayoutParams(clp);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText(w.title());
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        name.setTextColor(0xFFEDEDEF);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (current) {
            TextView b = new TextView(this);
            b.setText(I18n.t(this, "当前", "Current"));
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            b.setTextColor(0xFF7ED6A0);
            b.setPadding(dp(7), dp(2), dp(7), dp(2));
            b.setBackground(round(0x227ED6A0, 0, 6));
            head.addView(b);
        }
        card.addView(head);

        TextView path = new TextView(this);
        path.setText(w.path.isEmpty()
                ? I18n.t(this, "无目录（仅归档会话）", "No folder (chat grouping only)")
                : w.path);
        path.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        path.setTextColor(0xFF7E7E84);
        path.setPadding(0, dp(4), 0, 0);
        card.addView(path);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);

        TextView use = button(current
                ? I18n.t(this, "已在使用", "In use")
                : I18n.t(this, "切换到此", "Switch here"), !current);
        use.setOnClickListener(v -> {
            if (!current) {
                WorkspaceStore.setCurrent(this, w.id);
                refresh();
                Toast.makeText(this, I18n.t(this,
                                "侧栏只显示该工作区的新会话，可用「显示全部会话」恢复",
                                "Sidebar now shows only new chats in this workspace. Use \"Show all chats\" to reset."),
                        Toast.LENGTH_LONG).show();
            }
        });
        row.addView(use);

        TextView del = button(I18n.t(this, "删除", "Delete"), false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        del.setTextColor(0xFFE07A7A);
        del.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(I18n.t(this, "删除工作区", "Delete workspace"))
                .setMessage(I18n.t(this,
                        "确定删除「" + w.title() + "」？会话本身不会被删除，只是取消归档。",
                        "Delete \"" + w.title() + "\"? Chats are kept, only the grouping is removed."))
                .setPositiveButton(I18n.t(this, "删除", "Delete"), (d, x) -> {
                    WorkspaceStore.remove(this, w.id);
                    refresh();
                })
                .setNegativeButton(I18n.t(this, "取消", "Cancel"), null)
                .show());
        row.addView(del, lp);
        card.addView(row);
        return card;
    }

    private EditText input(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        e.setTextColor(0xFFE8E8EA);
        e.setHintTextColor(0xFF6E6E73);
        e.setBackground(round(0xFF0F0F10, 0xFF2A2A2D, 8));
        e.setPadding(dp(10), dp(7), dp(10), dp(7));
        return e;
    }

    private void addDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(4));

        TextView l1 = new TextView(this);
        l1.setText(I18n.t(this, "名称", "Name"));
        l1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        l1.setTextColor(0xFF8B8B90);
        box.addView(l1);
        EditText name = input(I18n.t(this, "例如：llamaline", "e.g. llamaline"), pendingName);
        box.addView(name);

        TextView l2 = new TextView(this);
        l2.setText(I18n.t(this, "项目目录（可选）", "Project folder (optional)"));
        l2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        l2.setTextColor(0xFF8B8B90);
        l2.setPadding(0, dp(8), 0, dp(2));
        box.addView(l2);
        TextView path = new TextView(this);
        path.setText(pendingPath.isEmpty()
                ? I18n.t(this, "未选择", "Not selected") : pendingPath);
        path.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        path.setTextColor(0xFF7E7E84);
        box.addView(path);

        TextView pick = button(I18n.t(this, "选择目录…", "Choose folder…"), false);
        pick.setOnClickListener(v -> {
            pendingName = name.getText().toString();
            pendingPath = "";
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            try {
                startActivityForResult(i, REQ_TREE);
            } catch (Exception e) {
                Toast.makeText(this, I18n.t(this,
                        "系统没有目录选择器", "No system folder picker"), Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(6);
        box.addView(pick, plp);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(I18n.t(this, "新建工作区", "New workspace"))
                .setView(box)
                .setPositiveButton(I18n.t(this, "保存", "Save"), null)
                .setNegativeButton(I18n.t(this, "取消", "Cancel"), null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String n = name.getText().toString().trim();
                    WorkspaceStore.Workspace w =
                            WorkspaceStore.add(this, n, pendingPath);
                    if (w == null) {
                        Toast.makeText(this, I18n.t(this,
                                "这个目录已经是工作区", "This folder is already a workspace"),
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    pendingName = "";
                    pendingPath = "";
                    dialog.dismiss();
                    refresh();
                }));
        dialog.show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_TREE || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        pendingPath = uri.toString();
        if (pendingName.trim().isEmpty()) pendingName = nameFromUri(uri);
        pendingName = pendingName.trim();
        if (pendingName.isEmpty()) pendingName = I18n.t(this, "工作区", "Workspace");
        addDialog();
    }

    private static String nameFromUri(Uri uri) {
        try {
            String id = DocumentsContract.getTreeDocumentId(uri);
            int cut = Math.max(id.lastIndexOf(':'), id.lastIndexOf('/'));
            String s = cut >= 0 ? id.substring(cut + 1) : id;
            return s.trim();
        } catch (Exception e) {
            return "";
        }
    }
}
