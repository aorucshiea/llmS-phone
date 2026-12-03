package com.llms.phone;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 插件注册表：目录 + plugin.json。
 * 支持能力插件（capabilities）与 UI 插件（ui.entry），手机和桌面共用同一份清单格式。
 */
public class PluginManager {
    public static class Plugin {
        public String id = "";
        public String name = "";
        public String version = "";
        public File dir;
        public File uiEntry;
        public JSONArray capabilities = new JSONArray();
        public boolean enabled = true;
    }

    public static File pluginsDir(Context c) {
        return new File(c.getFilesDir(), "plugins");
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("llms", Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context c, String id) {
        return prefs(c).getBoolean("plugin_on_" + id, true);
    }

    public static void setEnabled(Context c, String id, boolean on) {
        prefs(c).edit().putBoolean("plugin_on_" + id, on).apply();
    }

    public static List<Plugin> load(Context c) {
        List<Plugin> out = new ArrayList<>();
        File root = pluginsDir(c);
        File[] dirs = root.listFiles();
        if (dirs == null) return out;
        for (File d : dirs) {
            if (!d.isDirectory()) continue;
            File manifest = new File(d, "plugin.json");
            if (!manifest.isFile()) continue;
            Plugin p = parse(c, d, manifest);
            if (p != null) out.add(p);
        }
        out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    private static Plugin parse(Context c, File dir, File manifest) {
        try {
            String s = readText(manifest);
            JSONObject o = new JSONObject(s);
            Plugin p = new Plugin();
            p.dir = dir;
            p.id = o.optString("id", "").trim();
            if (p.id.isEmpty()) return null;
            p.name = o.optString("name", p.id);
            p.version = o.optString("version", "");
            p.capabilities = o.optJSONArray("capabilities");
            if (p.capabilities == null) p.capabilities = new JSONArray();
            JSONObject ui = o.optJSONObject("ui");
            if (ui != null) {
                String entry = ui.optString("entry", "").trim();
                if (!entry.isEmpty()) {
                    File f = new File(dir, entry);
                    if (f.isFile() && f.getCanonicalPath()
                            .startsWith(dir.getCanonicalPath() + File.separator)) {
                        p.uiEntry = f;
                    }
                }
            }
            p.enabled = isEnabled(c, p.id);
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    public static Plugin find(Context c, String id) {
        for (Plugin p : load(c)) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    /** 侧栏导航用的插件列表（只返回已启用且带 UI 的）。 */
    public static String navJson(Context c) {
        JSONArray arr = new JSONArray();
        for (Plugin p : load(c)) {
            if (!p.enabled || p.uiEntry == null) continue;
            try {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        return arr.toString();
    }

    /** 首次启动安装一个示例 UI 插件，验证插件链路。 */
    public static void ensureSample(Context c) {
        File dest = new File(pluginsDir(c), "hello");
        // 示例插件随版本更新（只覆盖示例自己的两个文件）
        try {
            copyAsset(c, "plugins/hello/plugin.json", new File(dest, "plugin.json"));
            copyAsset(c, "plugins/hello/ui/index.html", new File(dest, "ui/index.html"));
        } catch (IOException ignored) {
        }
    }

    public static void delete(Context c, Plugin p) {
        deleteRec(p.dir);
        prefs(c).edit().remove("plugin_on_" + p.id).apply();
    }

    private static void deleteRec(File f) {
        if (f == null) return;
        File[] fs = f.listFiles();
        if (fs != null) {
            for (File x : fs) deleteRec(x);
        }
        f.delete();
    }

    private static void copyAsset(Context c, String asset, File dest) throws IOException {
        File parent = dest.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("mkdirs failed");
        }
        try (InputStream in = c.getAssets().open(asset);
             FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }

    private static String readText(File f) throws IOException {
        try (InputStream in = new java.io.FileInputStream(f)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }
}
