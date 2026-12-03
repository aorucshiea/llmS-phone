package com.llms.phone;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * 自动化执行器：应用在前台、llama-server 运行时每 30 秒检查一次到点任务。
 * 触发后直接调用本机 OpenAI 兼容端点，结果写入任务历史。
 */
public final class ScheduleRunner {
    public interface Callback {
        void done(boolean ok, String note);
    }

    private ScheduleRunner() {
    }

    /** 检查并触发所有到点任务。重复调用安全。 */
    public static synchronized void tick(Context ctx) {
        if (!MainActivity.serverRunning()) return;
        List<Schedule.Task> list = Schedule.load(ctx);
        long now = System.currentTimeMillis();
        Calendar cal = Calendar.getInstance();
        List<String> due = new ArrayList<>();
        for (Schedule.Task t : list) {
            if (!t.enabled) continue;
            if (Schedule.due(t, cal, now)) {
                // 先记触发时间，避免同一分钟重复进队列
                t.lastRun = now;
                t.lastKey = Schedule.key(cal);
                due.add(t.id);
            }
        }
        if (due.isEmpty()) return;
        Schedule.save(ctx, list);
        for (String id : due) {
            execute(ctx, id, false, null);
        }
    }

    /** 手动运行一个任务（不影响定时计划）。 */
    public static void runNow(Context ctx, String id, Callback cb) {
        execute(ctx, id, true, cb);
    }

    private static void execute(final Context ctx, final String id, final boolean manual,
                                final Callback cb) {
        final Context app = ctx.getApplicationContext();
        final Schedule.Task task = find(app, id);
        if (task == null) {
            done(cb, false, "任务不存在");
            return;
        }
        new Thread(() -> {
            boolean ok;
            String note;
            try {
                String current = app.getSharedPreferences("llms", Context.MODE_PRIVATE)
                        .getString("model", "");
                if (!task.model.trim().isEmpty()
                        && !task.model.trim().equals(current)) {
                    throw new IllegalStateException(
                            "任务指定了另一个模型，请先在模型库切换到它");
                }
                String reply = chat(task.prompt);
                ok = true;
                note = reply.trim().isEmpty() ? "（空回复）" : clip(reply.trim(), 400);
            } catch (Exception e) {
                ok = false;
                note = String.valueOf(e.getMessage());
            }
            appendHistory(app, id, manual, ok, note);
            done(cb, ok, note);
        }, "llms-schedule").start();
    }

    private static Schedule.Task find(Context ctx, String id) {
        for (Schedule.Task t : Schedule.load(ctx)) {
            if (t.id.equals(id)) return t;
        }
        return null;
    }

    private static void appendHistory(Context ctx, String id, boolean manual,
                                      boolean ok, String note) {
        List<Schedule.Task> list = Schedule.load(ctx);
        for (Schedule.Task t : list) {
            if (!t.id.equals(id)) continue;
            Schedule.RunRec rec = new Schedule.RunRec();
            rec.at = System.currentTimeMillis();
            rec.ok = ok;
            rec.note = (manual ? "[手动] " : "") + note;
            t.history.add(rec);
            while (t.history.size() > 20) t.history.remove(0);
            break;
        }
        Schedule.save(ctx, list);
    }

    /** 调本机 llama-server 的 OpenAI 兼容端点。 */
    private static String chat(String prompt) throws Exception {
        int port = MainActivity.serverPort;
        if (port <= 0) throw new IllegalStateException("服务未运行");
        URL url = new URL("http://127.0.0.1:" + port + "/v1/chat/completions");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(3000);
        c.setReadTimeout(180_000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        JSONObject body = new JSONObject();
        JSONArray messages = new JSONArray();
        JSONObject msg = new JSONObject();
        msg.put("role", "user");
        msg.put("content", prompt);
        messages.put(msg);
        body.put("messages", messages);
        body.put("max_tokens", 512);
        body.put("stream", false);
        // 思考型模型默认关掉思考，让定时任务拿到可直接阅读的答复
        JSONObject kwargs = new JSONObject();
        kwargs.put("enable_thinking", false);
        body.put("chat_template_kwargs", kwargs);
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = c.getOutputStream()) {
            out.write(bytes);
        }
        int code = c.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
        }
        c.disconnect();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code + "：" + clip(sb.toString(), 200));
        }
        JSONObject res = new JSONObject(sb.toString());
        JSONArray choices = res.optJSONArray("choices");
        if (choices == null || choices.length() == 0) return "";
        JSONObject first = choices.getJSONObject(0);
        JSONObject message = first.optJSONObject("message");
        String content = message == null ? "" : message.optString("content", "");
        // 思考型模型（Qwen3 等）可能只给出 reasoning_content
        if (content.trim().isEmpty() && message != null) {
            content = message.optString("reasoning_content", "");
        }
        if (content.trim().isEmpty()) {
            content = first.optString("text", "");
        }
        return content;
    }

    private static void done(Callback cb, boolean ok, String note) {
        if (cb == null) return;
        new Handler(Looper.getMainLooper()).post(() -> cb.done(ok, note));
    }

    private static String clip(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
