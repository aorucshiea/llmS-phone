package com.llms.phone;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作区（与桌面版共用 workspaces.json 结构）：
 * 一个工作区 = 名称 + 可选项目目录；新会话按当前工作区归档。
 */
public final class WorkspaceStore {
    public static final class Workspace {
        public String id = "";
        public String name = "";
        public String path = "";

        public String title() {
            return name.trim().isEmpty() ? path : name;
        }
    }

    private WorkspaceStore() {
    }

    public static File file(Context c) {
        return new File(c.getFilesDir(), "workspaces.json");
    }

    public static List<Workspace> load(Context c) {
        List<Workspace> out = new ArrayList<>();
        File f = file(c);
        if (!f.isFile()) return out;
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            JSONObject root = new JSONObject(buf.toString("UTF-8"));
            JSONArray arr = root.optJSONArray("workspaces");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Workspace w = new Workspace();
                w.id = o.optString("id", "");
                if (w.id.isEmpty()) continue;
                w.name = o.optString("name", "");
                w.path = o.optString("path", "");
                out.add(w);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void save(Context c, List<Workspace> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Workspace w : list) {
                JSONObject o = new JSONObject();
                o.put("id", w.id);
                o.put("name", w.name);
                o.put("path", w.path);
                arr.put(o);
            }
            JSONObject root = new JSONObject();
            root.put("workspaces", arr);
            File f = file(c);
            File parent = f.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(root.toString(2).getBytes("UTF-8"));
            }
        } catch (Exception ignored) {
        }
    }

    public static Workspace add(Context c, String name, String path) {
        List<Workspace> list = load(c);
        if (!path.trim().isEmpty()) {
            for (Workspace w : list) {
                if (w.path.equalsIgnoreCase(path.trim())) return null;
            }
        }
        Workspace w = new Workspace();
        w.id = "ws-" + System.currentTimeMillis();
        w.name = name.trim();
        w.path = path.trim();
        if (w.name.isEmpty()) {
            w.name = w.path.isEmpty() ? "新工作区" : w.path;
        }
        list.add(w);
        save(c, list);
        return w;
    }

    public static void remove(Context c, String id) {
        List<Workspace> list = load(c);
        list.removeIf(w -> w.id.equals(id));
        save(c, list);
        if (current(c).equals(id)) setCurrent(c, "");
    }

    public static String current(Context c) {
        return c.getSharedPreferences("llms", Context.MODE_PRIVATE)
                .getString("workspace", "");
    }

    public static void setCurrent(Context c, String id) {
        c.getSharedPreferences("llms", Context.MODE_PRIVATE)
                .edit().putString("workspace", id).apply();
    }

    public static Workspace find(Context c, String id) {
        for (Workspace w : load(c)) {
            if (w.id.equals(id)) return w;
        }
        return null;
    }
}
