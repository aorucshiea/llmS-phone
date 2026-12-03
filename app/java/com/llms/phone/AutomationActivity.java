package com.llms.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** 自动化：任务列表、编辑器、立即运行与运行历史。 */
public class AutomationActivity extends Activity {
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

    private TextView badge(String label, int color) {
        TextView v = new TextView(this);
        v.setText(label);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        v.setTextColor(color);
        v.setPadding(dp(7), dp(2), dp(7), dp(2));
        GradientDrawable bg = round((color & 0x00FFFFFF) | 0x22000000, 0, 6);
        v.setBackground(bg);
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
        title.setText(I18n.t(this, "自动化", "Automation"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTextColor(0xFFF2F2F4);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(I18n.t(this,
                "定时任务 · 每 30 秒检查 · 调本机 OpenAI 兼容端点执行",
                "Scheduled tasks · checked every 30s · runs via local OpenAI endpoint"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(0xFF8B8B90);
        sub.setPadding(0, dp(4), 0, dp(12));
        root.addView(sub);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView add = button(I18n.t(this, "新建任务", "New task"), true);
        add.setOnClickListener(v -> editor(null));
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
        List<Schedule.Task> tasks = Schedule.load(this);
        if (tasks.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(I18n.t(this,
                    "还没有定时任务。点「新建任务」创建一个。",
                    "No scheduled tasks yet. Tap \"New task\" to create one."));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            empty.setTextColor(0xFF7E7E84);
            empty.setPadding(dp(4), dp(8), dp(4), dp(16));
            list.addView(empty);
            return;
        }
        for (Schedule.Task t : tasks) {
            list.addView(card(t));
        }
    }

    private LinearLayout card(Schedule.Task t) {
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
        name.setText(t.title(I18n.zh(this)));
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        name.setTextColor(0xFFEDEDEF);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(badge(t.timing.describe(I18n.zh(this)), 0xFF9EB8FF));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(6);
        head.addView(badge(I18n.t(this, t.enabled ? "已启用" : "已停用",
                        t.enabled ? "enabled" : "disabled"),
                t.enabled ? 0xFF7ED6A0 : 0xFF8B8B90), blp);
        card.addView(head);

        TextView prompt = new TextView(this);
        prompt.setText(t.prompt);
        prompt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        prompt.setTextColor(0xFFB8B8BD);
        prompt.setMaxLines(3);
        prompt.setPadding(0, dp(6), 0, 0);
        card.addView(prompt);

        TextView meta = new TextView(this);
        meta.setText(I18n.t(this, "上次运行：", "Last run: ") + Schedule.timeText(t.lastRun));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        meta.setTextColor(0xFF7E7E84);
        meta.setPadding(0, dp(4), 0, 0);
        card.addView(meta);

        for (int i = t.history.size() - 1, n = 0; i >= 0 && n < 3; i--, n++) {
            Schedule.RunRec r = t.history.get(i);
            TextView h = new TextView(this);
            h.setText((r.ok ? "✓ " : "✗ ") + Schedule.timeText(r.at) + " · " + clip(r.note, 90));
            h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            h.setTextColor(r.ok ? 0xFF7E7E84 : 0xFFE07A7A);
            h.setPadding(0, dp(2), 0, 0);
            card.addView(h);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);

        TextView run = button(I18n.t(this, "运行", "Run"), true);
        run.setOnClickListener(v -> {
            run.setText(I18n.t(this, "运行中…", "Running…"));
            run.setEnabled(false);
            ScheduleRunner.runNow(this, t.id, (ok, note) -> {
                Toast.makeText(this,
                        I18n.t(this, ok ? "完成：" : "失败：", ok ? "Done: " : "Failed: ")
                                + clip(note, 80),
                        Toast.LENGTH_LONG).show();
                refresh();
            });
        });
        row.addView(run);

        TextView edit = button(I18n.t(this, "编辑", "Edit"), false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        edit.setOnClickListener(v -> editor(t));
        row.addView(edit, lp);

        TextView toggle = button(I18n.t(this, t.enabled ? "停用" : "启用",
                t.enabled ? "Disable" : "Enable"), false);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.leftMargin = dp(8);
        toggle.setOnClickListener(v -> {
            List<Schedule.Task> all = Schedule.load(this);
            for (Schedule.Task x : all) {
                if (x.id.equals(t.id)) x.enabled = !x.enabled;
            }
            Schedule.save(this, all);
            refresh();
        });
        row.addView(toggle, lp2);

        TextView del = button(I18n.t(this, "删除", "Delete"), false);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp3.leftMargin = dp(8);
        del.setTextColor(0xFFE07A7A);
        del.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(I18n.t(this, "删除任务", "Delete task"))
                .setMessage(I18n.t(this,
                        "确定删除「" + t.title(true) + "」？",
                        "Delete \"" + t.title(false) + "\"?"))
                .setPositiveButton(I18n.t(this, "删除", "Delete"), (d, w) -> {
                    List<Schedule.Task> all = Schedule.load(this);
                    all.removeIf(x -> x.id.equals(t.id));
                    Schedule.save(this, all);
                    refresh();
                })
                .setNegativeButton(I18n.t(this, "取消", "Cancel"), null)
                .show());
        row.addView(del, lp3);
        card.addView(row);
        return card;
    }

    private EditText input(String hint, String value, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        e.setTextColor(0xFFE8E8EA);
        e.setHintTextColor(0xFF6E6E73);
        e.setBackground(round(0xFF0F0F10, 0xFF2A2A2D, 8));
        e.setPadding(dp(10), dp(7), dp(10), dp(7));
        if (multiline) {
            e.setMinLines(3);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        }
        return e;
    }

    private void label(LinearLayout box, String text) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        v.setTextColor(0xFF8B8B90);
        v.setPadding(0, dp(8), 0, dp(2));
        box.addView(v);
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    /** 新建 / 编辑任务。 */
    private void editor(Schedule.Task existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(4));

        label(box, I18n.t(this, "名称", "Name"));
        EditText name = input(I18n.t(this, "例如：每日摘要", "e.g. Daily digest"),
                existing == null ? "" : existing.name, false);
        box.addView(name);

        label(box, I18n.t(this, "提示词", "Prompt"));
        EditText prompt = input(I18n.t(this, "到点后发给模型的内容", "Sent to the model when triggered"),
                existing == null ? "" : existing.prompt, true);
        box.addView(prompt);

        label(box, I18n.t(this, "模型（留空 = 当前模型）", "Model (empty = current model)"));
        EditText model = input(I18n.t(this, "模型文件路径或留空", "Model path or leave empty"),
                existing == null ? "" : existing.model, false);
        box.addView(model);

        label(box, I18n.t(this, "触发方式", "Trigger"));
        Spinner kind = new Spinner(this);
        String[] kinds = I18n.zh(this)
                ? new String[]{"每 N 分钟", "每天", "每周", "cron", "指定时间"}
                : new String[]{"Every N minutes", "Daily", "Weekly", "cron", "One time"};
        String[] values = {"every", "daily", "weekly", "cron", "once"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, kinds);
        kind.setAdapter(adapter);
        int sel = 1;
        if (existing != null) {
            for (int i = 0; i < values.length; i++) {
                if (values[i].equals(existing.timing.kind)) sel = i;
            }
        }
        kind.setSelection(sel);
        box.addView(kind);

        Schedule.Timing tm = existing == null ? new Schedule.Timing() : existing.timing;
        label(box, I18n.t(this, "间隔分钟（每 N 分钟）", "Interval minutes (every N)"));
        EditText minutes = input("30", String.valueOf(tm.minutes), false);
        minutes.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(minutes);

        label(box, I18n.t(this, "时 / 分（每天、每周、指定时间的默认时刻）",
                "Hour / minute (daily, weekly, one time)"));
        LinearLayout hm = new LinearLayout(this);
        hm.setOrientation(LinearLayout.HORIZONTAL);
        EditText hour = input("9", String.valueOf(tm.hour), false);
        hour.setInputType(InputType.TYPE_CLASS_NUMBER);
        hm.addView(hour, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        EditText minute = input("0", String.valueOf(tm.minute), false);
        minute.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = dp(8);
        hm.addView(minute, mlp);
        box.addView(hm);

        label(box, I18n.t(this, "星期（每周：0=周一 … 6=周日）",
                "Weekday (weekly: 0=Mon … 6=Sun)"));
        EditText weekday = input("0", String.valueOf(tm.weekday), false);
        weekday.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(weekday);

        label(box, I18n.t(this, "cron（分 时 日 月 周）", "cron (min hour day month weekday)"));
        EditText cron = input("0 9 * * *", tm.cron, false);
        box.addView(cron);

        label(box, I18n.t(this, "指定时间（YYYY-MM-DD HH:MM）", "One time (YYYY-MM-DD HH:MM)"));
        EditText at = input("2026-12-01 09:00", tm.at, false);
        box.addView(at);

        TextView hint = new TextView(this);
        hint.setText(I18n.t(this,
                "只有当前触发方式需要的字段会生效；其余留空即可。",
                "Only the fields used by the selected trigger apply; leave the rest empty."));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hint.setTextColor(0xFF7E7E84);
        hint.setPadding(0, dp(10), 0, 0);
        box.addView(hint);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null
                        ? I18n.t(this, "新建任务", "New task")
                        : I18n.t(this, "编辑任务", "Edit task"))
                .setView(scroll)
                .setPositiveButton(I18n.t(this, "保存", "Save"), null)
                .setNegativeButton(I18n.t(this, "取消", "Cancel"), null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (prompt.getText().toString().trim().isEmpty()) {
                        Toast.makeText(this, I18n.t(this,
                                "提示词不能为空", "Prompt cannot be empty"),
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String k = values[Math.max(0, Math.min(values.length - 1,
                            kind.getSelectedItemPosition()))];
                    if ("cron".equals(k) && !Schedule.validCron(cron.getText().toString())) {
                        Toast.makeText(this, I18n.t(this,
                                "cron 需要 5 段，且各段可解析",
                                "cron needs 5 fields and each must parse"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    if ("once".equals(k) && Schedule.parseAt(at.getText().toString()) <= 0) {
                        Toast.makeText(this, I18n.t(this,
                                "指定时间格式应为 YYYY-MM-DD HH:MM",
                                "Time format should be YYYY-MM-DD HH:MM"),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    List<Schedule.Task> all = Schedule.load(this);
                    Schedule.Task t = existing;
                    if (t == null) {
                        t = new Schedule.Task();
                        t.id = "sch-" + System.currentTimeMillis();
                        all.add(t);
                    }
                    t.name = name.getText().toString().trim();
                    t.prompt = prompt.getText().toString().trim();
                    t.model = model.getText().toString().trim();
                    t.timing = new Schedule.Timing();
                    t.timing.kind = k;
                    t.timing.minutes = Math.max(1, parseInt(minutes.getText().toString(), 30));
                    t.timing.hour = Math.max(0, Math.min(23, parseInt(hour.getText().toString(), 9)));
                    t.timing.minute = Math.max(0, Math.min(59, parseInt(minute.getText().toString(), 0)));
                    t.timing.weekday = Math.max(0, Math.min(6, parseInt(weekday.getText().toString(), 0)));
                    t.timing.cron = cron.getText().toString().trim();
                    t.timing.at = at.getText().toString().trim();
                    Schedule.save(this, all);
                    dialog.dismiss();
                    refresh();
                }));
        dialog.show();
    }

    private static String clip(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
