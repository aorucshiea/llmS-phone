package com.llms.phone;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 内核内置插件使用的服务实现。服务只做真实存在的事，
 * 手机端没有的能力（定时任务、工作区归档）不注册空壳服务。
 */
final class StorageService {
    final File root;

    StorageService(File root) {
        this.root = root;
    }

    private File resolve(String rel) {
        if (rel == null || rel.trim().isEmpty() || rel.contains("..")) return null;
        return new File(root, rel);
    }

    String read(String rel) {
        File f = resolve(rel);
        if (f == null || !f.isFile()) return null;
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    void write(String rel, String text) throws Exception {
        File f = resolve(rel);
        if (f == null) throw new IllegalArgumentException("路径非法");
        File parent = f.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IllegalStateException("mkdirs failed");
        }
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes("UTF-8"));
        }
    }

    String[] list(String rel) {
        File d = resolve(rel);
        if (d == null || !d.isDirectory()) return new String[0];
        String[] names = d.list();
        return names == null ? new String[0] : names;
    }
}

final class ModelsService {
    final File dir;

    ModelsService(File dir) {
        this.dir = dir;
    }

    String[] list() {
        String[] names = dir.list();
        if (names == null) return new String[0];
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String n : names) {
            if (n.toLowerCase().endsWith(".gguf")) out.add(n);
        }
        java.util.Collections.sort(out);
        return out.toArray(new String[0]);
    }
}

final class RuntimeService {
    final android.content.Context app;

    RuntimeService(android.content.Context app) {
        this.app = app;
    }

    boolean running() {
        return MainActivity.serverRunning();
    }

    int port() {
        return MainActivity.serverPort;
    }

    String[] logs() {
        return MainActivity.logs().split("\n");
    }
}

final class LoopService {
    int maxRounds() {
        return 8;
    }
}

final class SchedulerService {
    private final android.content.Context app;

    SchedulerService(android.content.Context app) {
        this.app = app;
    }

    java.util.List<Schedule.Task> list() {
        return Schedule.load(app);
    }

    void tick() {
        ScheduleRunner.tick(app);
    }
}

final class WorkspaceService {
    private final android.content.Context app;

    WorkspaceService(android.content.Context app) {
        this.app = app;
    }

    java.util.List<WorkspaceStore.Workspace> list() {
        return WorkspaceStore.load(app);
    }

    String current() {
        return WorkspaceStore.current(app);
    }
}

final class UiService {
    String key() {
        return "ui";
    }
}
