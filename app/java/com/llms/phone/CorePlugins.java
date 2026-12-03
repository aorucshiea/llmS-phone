package com.llms.phone;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 内置插件集合：能力（存储 / 模型 / 运行时 / 循环 / 自动化 / 工作区）
 * 和每个 UI 页面都是同一套 Kernel.Plugin，名称跟随界面语言。
 */
final class CorePlugins {
    private CorePlugins() {
    }

    private interface Body {
        void apply(Kernel.Context ctx) throws Exception;
    }

    private static String L(boolean zh, String cn, String en) {
        return zh ? cn : en;
    }

    private static Kernel.Plugin plugin(String id, String name, String desc,
                                        String[] inject, String[] provides, Body body) {
        final Kernel.PluginInfo info =
                new Kernel.PluginInfo(id, name, "1.0.0", desc, inject, provides);
        return new Kernel.Plugin() {
            @Override
            public Kernel.PluginInfo info() {
                return info;
            }

            @Override
            public void apply(Kernel.Context ctx) throws Exception {
                body.apply(ctx);
            }
        };
    }

    private static Kernel.Plugin pagePlugin(String id, String title, String key, String icon,
                                            int order, Class<?> activity, boolean zh) {
        return plugin(id, title,
                L(zh, "内置 UI 页面插件：注册到 ui 服务后出现在侧栏",
                        "Built-in UI page plugin registered through the ui service"),
                new String[]{"ui"}, new String[]{key}, ctx ->
                        ctx.page(new Kernel.Page(key, title, icon, order, id, activity, null)));
    }

    static List<Kernel.Plugin> standard(android.content.Context app) {
        final boolean zh = I18n.zh(app);
        List<Kernel.Plugin> v = new ArrayList<>();
        v.add(plugin("core.storage",
                L(zh, "存储", "Storage"),
                L(zh, "插件与内核共用的文件存储", "Shared file storage for plugins and kernel"),
                new String[]{}, new String[]{"storage"},
                ctx -> ctx.provide("storage", new StorageService(ctx.app().getFilesDir()))));
        v.add(plugin("core.models",
                L(zh, "模型", "Models"),
                L(zh, "扫描模型目录里的 GGUF", "Scan model directory for GGUF files"),
                new String[]{"storage"}, new String[]{"models"},
                ctx -> ctx.provide("models",
                        new ModelsService(new File(ctx.app().getFilesDir(), "models")))));
        v.add(plugin("core.runtime",
                L(zh, "运行时", "Runtime"),
                L(zh, "llama-server 进程、端口与日志",
                        "llama-server process, port and logs"),
                new String[]{"storage"}, new String[]{"runtime"},
                ctx -> ctx.provide("runtime", new RuntimeService(ctx.app()))));
        v.add(plugin("core.loop",
                L(zh, "Agent 循环", "Agent loop"),
                L(zh, "对话主循环与工具轮次上限",
                        "Chat loop and tool round limit"),
                new String[]{"models", "runtime"}, new String[]{"loop"},
                ctx -> ctx.provide("loop", new LoopService())));
        v.add(plugin("core.scheduler",
                L(zh, "自动化", "Automation"),
                L(zh, "定时任务与运行历史", "Scheduled tasks and run history"),
                new String[]{"storage"}, new String[]{"scheduler"},
                ctx -> ctx.provide("scheduler", new SchedulerService(ctx.app()))));
        v.add(plugin("core.workspace",
                L(zh, "工作区", "Workspaces"),
                L(zh, "工作区与会话归档", "Workspaces and conversation grouping"),
                new String[]{"storage"}, new String[]{"workspace"},
                ctx -> ctx.provide("workspace", new WorkspaceService(ctx.app()))));
        v.add(plugin("ui.shell",
                L(zh, "UI 外壳", "UI shell"),
                L(zh, "侧栏与页面路由；页面来自 ui.* 插件",
                        "Sidebar and routing; pages come from ui.* plugins"),
                new String[]{}, new String[]{"ui"},
                ctx -> ctx.provide("ui", new UiService())));
        v.add(pagePlugin("ui.chat", L(zh, "聊天", "Chat"),
                "chat", "chat", 0, ChatActivity.class, zh));
        v.add(pagePlugin("ui.library", L(zh, "模型库", "Model library"),
                "library", "library", 10, LibraryActivity.class, zh));
        v.add(pagePlugin("ui.service", L(zh, "服务", "Service"),
                "service", "service", 20, ServiceActivity.class, zh));
        v.add(pagePlugin("ui.plugins", L(zh, "插件", "Plugins"),
                "plugins", "plugins", 30, PluginsActivity.class, zh));
        v.add(pagePlugin("ui.automation", L(zh, "自动化", "Automation"),
                "automation", "automation", 40, AutomationActivity.class, zh));
        v.add(pagePlugin("ui.workspace", L(zh, "工作区", "Workspaces"),
                "workspace", "workspace", 50, WorkspaceActivity.class, zh));
        return v;
    }

    static List<Kernel.Plugin> minimal(android.content.Context app) {
        List<String> keep = Arrays.asList(
                "core.storage", "core.models", "core.runtime", "core.loop",
                "ui.shell", "ui.chat", "ui.plugins");
        List<Kernel.Plugin> out = new ArrayList<>();
        for (Kernel.Plugin p : standard(app)) {
            if (keep.contains(p.info().id)) out.add(p);
        }
        return out;
    }
}
