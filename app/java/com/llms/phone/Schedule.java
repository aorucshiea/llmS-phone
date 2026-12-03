package com.llms.phone;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 自动化任务（与桌面版共用 schedules.json 结构）：
 * - 支持 每 N 分钟 / 每天 / 每周 / 指定时间 / cron(5 段)；
 * - 应用在前台且 llama-server 运行时每 30 秒检查一次；
 * - 触发后调用本机 OpenAI 兼容端点执行提示词，结果写回运行历史。
 */
public final class Schedule {
    public static final String[] WEEKDAYS = {"一", "二", "三", "四", "五", "六", "日"};
    public static final String[] WEEKDAYS_EN =
            {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

    private Schedule() {
    }

    public static final class Timing {
        public String kind = "daily";
        public int minutes = 30;
        public int hour = 9;
        public int minute = 0;
        public int weekday = 0;
        public String cron = "0 9 * * *";
        public String at = "";

        String describe(boolean zh) {
            switch (kind) {
                case "every":
                    return zh ? "每 " + Math.max(1, minutes) + " 分钟"
                            : "Every " + Math.max(1, minutes) + " min";
                case "daily":
                    return String.format(Locale.US, zh ? "每天 %02d:%02d" : "Daily %02d:%02d",
                            hour, minute);
                case "weekly":
                    return String.format(Locale.US, zh ? "每周%s %02d:%02d" : "Weekly %s %02d:%02d",
                            zh ? WEEKDAYS[Math.min(6, Math.max(0, weekday))]
                                    : WEEKDAYS_EN[Math.min(6, Math.max(0, weekday))],
                            hour, minute);
                case "cron":
                    return (zh ? "cron：" : "cron: ") + cron.trim();
                case "once":
                    return (zh ? "指定时间：" : "One time: ") + at.trim();
                default:
                    return zh ? "未设置" : "Not set";
            }
        }

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("kind", kind);
            o.put("minutes", minutes);
            o.put("hour", hour);
            o.put("minute", minute);
            o.put("weekday", weekday);
            o.put("cron", cron);
            o.put("at", at);
            return o;
        }

        static Timing fromJson(JSONObject o) {
            Timing t = new Timing();
            if (o == null) return t;
            t.kind = o.optString("kind", "daily");
            t.minutes = o.optInt("minutes", 30);
            t.hour = o.optInt("hour", 9);
            t.minute = o.optInt("minute", 0);
            t.weekday = o.optInt("weekday", 0);
            t.cron = o.optString("cron", "0 9 * * *");
            t.at = o.optString("at", "");
            return t;
        }
    }

    public static final class RunRec {
        public long at;
        public boolean ok;
        public String note = "";
    }

    public static final class Task {
        public String id = "";
        public String name = "";
        public String prompt = "";
        public String model = "";
        public boolean enabled = true;
        public Timing timing = new Timing();
        public long lastRun = 0;
        public String lastKey = "";
        public List<RunRec> history = new ArrayList<>();

        public String title(boolean zh) {
            if (!name.trim().isEmpty()) return name;
            return zh ? "未命名任务" : "Untitled task";
        }
    }

    public static File file(Context c) {
        return new File(c.getFilesDir(), "schedules.json");
    }

    public static List<Task> load(Context c) {
        List<Task> out = new ArrayList<>();
        File f = file(c);
        if (!f.isFile()) return out;
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            JSONObject root = new JSONObject(buf.toString("UTF-8"));
            JSONArray arr = root.optJSONArray("schedules");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Task t = new Task();
                t.id = o.optString("id", "");
                if (t.id.isEmpty()) continue;
                t.name = o.optString("name", "");
                t.prompt = o.optString("prompt", "");
                t.model = o.optString("model", "");
                t.enabled = o.optBoolean("enabled", true);
                t.timing = Timing.fromJson(o.optJSONObject("timing"));
                t.lastRun = o.optLong("last_run", 0);
                t.lastKey = o.optString("last_key", "");
                JSONArray hist = o.optJSONArray("history");
                if (hist != null) {
                    for (int j = 0; j < hist.length(); j++) {
                        JSONObject r = hist.getJSONObject(j);
                        RunRec rec = new RunRec();
                        rec.at = r.optLong("at", 0);
                        rec.ok = r.optBoolean("ok", false);
                        rec.note = r.optString("note", "");
                        t.history.add(rec);
                    }
                }
                out.add(t);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void save(Context c, List<Task> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Task t : list) {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("name", t.name);
                o.put("prompt", t.prompt);
                o.put("model", t.model);
                o.put("enabled", t.enabled);
                o.put("timing", t.timing.toJson());
                o.put("last_run", t.lastRun);
                o.put("last_key", t.lastKey);
                JSONArray hist = new JSONArray();
                for (RunRec r : t.history) {
                    JSONObject ro = new JSONObject();
                    ro.put("at", r.at);
                    ro.put("ok", r.ok);
                    ro.put("note", r.note);
                    hist.put(ro);
                }
                o.put("history", hist);
                arr.put(o);
            }
            JSONObject root = new JSONObject();
            root.put("schedules", arr);
            File f = file(c);
            File parent = f.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(root.toString(2).getBytes("UTF-8"));
            }
        } catch (Exception ignored) {
        }
    }

    public static String key(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d %02d:%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    /** 到点判定。last_key 防止同一分钟重复触发。 */
    public static boolean due(Task t, Calendar now, long nowMs) {
        Timing tm = t.timing;
        String key = key(now);
        switch (tm.kind) {
            case "every": {
                if (t.lastRun == 0) return true;
                long every = Math.max(1, tm.minutes) * 60_000L;
                return nowMs - t.lastRun >= every;
            }
            case "daily":
                return now.get(Calendar.HOUR_OF_DAY) == tm.hour
                        && now.get(Calendar.MINUTE) == tm.minute
                        && !key.equals(t.lastKey);
            case "weekly": {
                int dow = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7; // 周一=0
                return dow == Math.min(6, Math.max(0, tm.weekday))
                        && now.get(Calendar.HOUR_OF_DAY) == tm.hour
                        && now.get(Calendar.MINUTE) == tm.minute
                        && !key.equals(t.lastKey);
            }
            case "cron":
                return cronMatch(tm.cron, now) && !key.equals(t.lastKey);
            case "once": {
                if (t.lastRun != 0) return false;
                long at = parseAt(tm.at);
                return at > 0 && nowMs >= at;
            }
            default:
                return false;
        }
    }

    /** 5 段 cron：分 时 日 月 周；支持 *、a-b、星号步长、列表。 */
    public static boolean cronMatch(String expr, Calendar c) {
        String[] f = expr.trim().split("\\s+");
        if (f.length != 5) return false;
        int cronDow = c.get(Calendar.DAY_OF_WEEK) - 1; // 周日=0
        boolean domAny = f[2].trim().equals("*");
        boolean dowAny = f[4].trim().equals("*");
        boolean minuteOk = fieldMatch(f[0], c.get(Calendar.MINUTE), 59);
        boolean hourOk = fieldMatch(f[1], c.get(Calendar.HOUR_OF_DAY), 23);
        boolean monthOk = fieldMatch(f[3], c.get(Calendar.MONTH) + 1, 12);
        boolean domOk = fieldMatch(f[2], c.get(Calendar.DAY_OF_MONTH), 31);
        boolean dowOk = fieldMatch(f[4], cronDow, 7);
        boolean dayOk = (!domAny && !dowAny) ? (domOk || dowOk) : (domOk && dowOk);
        return minuteOk && hourOk && monthOk && dayOk;
    }

    public static boolean validCron(String expr) {
        String[] f = expr.trim().split("\\s+");
        if (f.length != 5) return false;
        int[] max = {59, 23, 31, 12, 7};
        for (int i = 0; i < 5; i++) {
            for (String part : f[i].split(",")) {
                String range = part.trim();
                if (range.isEmpty()) return false;
                int slash = range.indexOf('/');
                if (slash >= 0) {
                    try {
                        Integer.parseInt(range.substring(slash + 1).trim());
                    } catch (Exception e) {
                        return false;
                    }
                    range = range.substring(0, slash).trim();
                }
                if (range.equals("*")) continue;
                int dash = range.indexOf('-');
                try {
                    if (dash > 0) {
                        int a = Integer.parseInt(range.substring(0, dash).trim());
                        int b = Integer.parseInt(range.substring(dash + 1).trim());
                        if (a > max[i] || b > max[i]) return false;
                    } else {
                        if (Integer.parseInt(range) > max[i]) return false;
                    }
                } catch (Exception e) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean fieldMatch(String field, int v, int max) {
        for (String part : field.split(",")) {
            String range = part.trim();
            if (range.isEmpty()) continue;
            int step = 1;
            int slash = range.indexOf('/');
            if (slash >= 0) {
                try {
                    step = Math.max(1, Integer.parseInt(range.substring(slash + 1).trim()));
                } catch (Exception e) {
                    continue;
                }
                range = range.substring(0, slash).trim();
            }
            if (range.equals("*")) {
                if (v % step == 0) return true;
                continue;
            }
            int lo;
            int hi;
            int dash = range.indexOf('-');
            try {
                if (dash > 0) {
                    lo = Integer.parseInt(range.substring(0, dash).trim());
                    hi = Integer.parseInt(range.substring(dash + 1).trim());
                } else {
                    lo = Integer.parseInt(range);
                    hi = lo;
                }
            } catch (Exception e) {
                continue;
            }
            if (v < lo || v > hi) continue;
            if ((v - lo) % step == 0) return true;
        }
        return false;
    }

    public static long parseAt(String s) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            f.setLenient(false);
            Date d = f.parse(s.trim());
            return d == null ? 0 : d.getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    public static String timeText(long ms) {
        if (ms <= 0) return "从未运行";
        return new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(ms));
    }
}
