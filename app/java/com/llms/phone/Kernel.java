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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * llmS 内核（Cordis / DSH 式「一切皆插件」）。
 *
 * 内核只做三件事：
 * 1. 维护共享的服务注册表；
 * 2. 按 inject / provides 做依赖注入，按依赖顺序启动插件；
 * 3. 记录插件贡献的 UI 页面，侧栏和页面路由全部由这些贡献生成。
 *
 * 模型、运行时、循环以及每一个 UI 页面都是注册在同一个 context 上的插件。
 * 停用一个插件，它提供的服务和页面会一起消失；预设只是“启用哪几个插件”的配置。
 */
public final class Kernel {
    private Kernel() {
    }

    /** 一个 UI 页面贡献：内置页带 activity，外部插件页带 pluginId。 */
    public static final class Page {
        public final String key;
        public final String title;
        public final String icon;
        public final int order;
        public final String plugin;
        public final Class<?> activity;
        public final String pluginId;

        public Page(String key, String title, String icon, int order,
                    String plugin, Class<?> activity, String pluginId) {
            this.key = key;
            this.title = title;
            this.icon = icon;
            this.order = order;
            this.plugin = plugin;
            this.activity = activity;
            this.pluginId = pluginId;
        }

        public boolean builtin() {
            return pluginId == null;
        }
    }

    public static final class PluginInfo {
        public final String id;
        public final String name;
        public final String version;
        public final String description;
        public final String[] inject;
        public final String[] provides;
        public boolean enabled = true;
        public String error;

        public PluginInfo(String id, String name, String version, String description,
                          String[] inject, String[] provides) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.description = description;
            this.inject = inject == null ? new String[0] : inject;
            this.provides = provides == null ? new String[0] : provides;
        }
    }

    /** 插件 = 元信息 + 一个 apply。apply 里注册服务、挂页面。 */
    public interface Plugin {
        PluginInfo info();

        void apply(Context ctx) throws Exception;
    }

    public static final class Context {
        private final android.content.Context app;
        private final Map<String, Object> services = new LinkedHashMap<>();
        private final List<PluginInfo> plugins = new ArrayList<>();
        private final List<Page> pages = new ArrayList<>();
        private final Map<String, Boolean> disabled = new LinkedHashMap<>();
        private String preset = "standard";

        Context(android.content.Context app) {
            this.app = app.getApplicationContext();
        }

        public android.content.Context app() {
            return app;
        }

        public void provide(String name, Object svc) {
            services.put(name, svc);
        }

        public Object require(String name) {
            return services.get(name);
        }

        public String[] services() {
            return services.keySet().toArray(new String[0]);
        }

        public void page(Page p) {
            pages.add(p);
        }

        public List<Page> pages() {
            return pages;
        }

        public Page page(String key) {
            for (Page p : pages) {
                if (p.key.equals(key)) return p;
            }
            return null;
        }

        public List<PluginInfo> plugins() {
            return plugins;
        }

        public boolean isEnabled(String id) {
            return !Boolean.TRUE.equals(disabled.get(id));
        }

        public String preset() {
            return preset;
        }

        public String pagesJson() {
            JSONArray arr = new JSONArray();
            for (Page p : pages) {
                try {
                    JSONObject o = new JSONObject();
                    o.put("key", p.key);
                    o.put("title", p.title);
                    o.put("icon", p.icon);
                    o.put("plugin", p.plugin);
                    o.put("kind", p.builtin() ? "builtin" : "ui");
                    arr.put(o);
                } catch (Exception ignored) {
                }
            }
            return arr.toString();
        }
    }

    private static Context instance;

    public static synchronized Context get(android.content.Context app) {
        if (instance == null) {
            instance = boot(app);
        }
        return instance;
    }

    public static synchronized Context reload(android.content.Context app) {
        instance = boot(app);
        return instance;
    }

    /** 从 kernel.json 读取预设和开关，重建整个内核。 */
    public static Context boot(android.content.Context app) {
        Context k = new Context(app);
        JSONObject st = readState(k.app);
        k.preset = st.optString("preset", "standard");
        if (k.preset.isEmpty()) k.preset = "standard";
        JSONObject enabled = st.optJSONObject("enabled");

        List<Plugin> defs = "minimal".equals(k.preset)
                ? CorePlugins.minimal(k.app)
                : CorePlugins.standard(k.app);
        Map<String, Plugin> byId = new LinkedHashMap<>();
        for (Plugin p : defs) {
            PluginInfo i = p.info();
            boolean on = enabled == null || enabled.optBoolean(i.id, true);
            i.enabled = on;
            if (!on) k.disabled.put(i.id, true);
            k.plugins.add(i);
            byId.put(i.id, p);
        }

        List<String> pending = new ArrayList<>();
        for (PluginInfo i : k.plugins) {
            if (i.enabled) pending.add(i.id);
        }
        int guard = 0;
        while (!pending.isEmpty() && guard++ < 64) {
            boolean progressed = false;
            int n = 0;
            while (n < pending.size()) {
                String id = pending.get(n);
                PluginInfo info = find(k.plugins, id);
                boolean ready = true;
                for (String s : info.inject) {
                    if (!k.services.containsKey(s)) {
                        ready = false;
                        break;
                    }
                }
                if (!ready) {
                    n++;
                    continue;
                }
                pending.remove(n);
                progressed = true;
                try {
                    byId.get(id).apply(k);
                    for (String s : info.provides) {
                        if (!k.services.containsKey(s) && k.page(s) == null) {
                            info.error = "声明提供 " + s + "，但 apply 没有注册";
                            break;
                        }
                    }
                } catch (Exception e) {
                    info.error = String.valueOf(e.getMessage());
                }
            }
            if (!progressed) {
                for (String id : pending) {
                    PluginInfo info = find(k.plugins, id);
                    info.error = "缺少依赖：" + join(info.inject);
                }
                pending.clear();
            }
        }

        // 外部 UI 插件和内置页面走同一套页面注册表
        int order = 100;
        for (PluginManager.Plugin ep : PluginManager.load(k.app)) {
            if (!ep.enabled || ep.uiEntry == null) continue;
            k.pages.add(new Page("plugin:" + ep.id, ep.name, "plugins", order++,
                    "plugin:" + ep.id, null, ep.id));
        }
        Collections.sort(k.pages, (a, b) ->
                a.order != b.order ? Integer.compare(a.order, b.order) : a.title.compareTo(b.title));
        return k;
    }

    public static synchronized void setPluginEnabled(android.content.Context app, String id, boolean on) {
        android.content.Context c = app.getApplicationContext();
        JSONObject st = readState(c);
        JSONObject enabled = st.optJSONObject("enabled");
        if (enabled == null) enabled = new JSONObject();
        try {
            enabled.put(id, on);
            st.put("enabled", enabled);
        } catch (Exception ignored) {
        }
        writeState(c, st);
        reload(c);
    }

    public static synchronized void setPreset(android.content.Context app, String preset) {
        android.content.Context c = app.getApplicationContext();
        JSONObject st = new JSONObject();
        try {
            st.put("preset", preset);
            st.put("enabled", new JSONObject());
        } catch (Exception ignored) {
        }
        writeState(c, st);
        reload(c);
    }

    private static PluginInfo find(List<PluginInfo> list, String id) {
        for (PluginInfo i : list) {
            if (i.id.equals(id)) return i;
        }
        throw new IllegalStateException("unknown plugin " + id);
    }

    private static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) b.append(", ");
            b.append(a[i]);
        }
        return b.toString();
    }

    private static File stateFile(android.content.Context c) {
        return new File(c.getFilesDir(), "kernel.json");
    }

    private static JSONObject readState(android.content.Context c) {
        File f = stateFile(c);
        if (!f.isFile()) return new JSONObject();
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new JSONObject(out.toString("UTF-8"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void writeState(android.content.Context c, JSONObject st) {
        try {
            File f = stateFile(c);
            File parent = f.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(st.toString(2).getBytes("UTF-8"));
            }
        } catch (Exception ignored) {
        }
    }
}
