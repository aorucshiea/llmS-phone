package com.llms.phone;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

/**
 * CPU 拓扑探测：找出大核，供 llama.cpp 的 -t / --cpu-range 使用。
 * llama.cpp 在 Android 上用 sched_setaffinity 绑定线程，--cpu-range 可用。
 */
final class DeviceProfile {
    private DeviceProfile() {}

    static final class Core {
        final int id;
        final long maxFreq;
        Core(int id, long maxFreq) {
            this.id = id;
            this.maxFreq = maxFreq;
        }
    }

    /** 读取每个 CPU 的最高频率（kHz）；读不到时返回空列表。 */
    static List<Core> cores() {
        List<Core> out = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            File f = new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
            if (!f.isFile()) continue;
            long khz = 0;
            try (BufferedReader r = new BufferedReader(new FileReader(f))) {
                khz = Long.parseLong(r.readLine().trim());
            } catch (Exception ignored) {
            }
            if (khz > 0) out.add(new Core(i, khz));
        }
        return out;
    }

    private static long maxFreq(List<Core> cs) {
        long max = 0;
        for (Core c : cs) max = Math.max(max, c.maxFreq);
        return max;
    }

    private static boolean isBig(Core c, long max) {
        return c.maxFreq * 5 >= max * 4; // 不低于最高频率的 80%
    }

    /** 大核数量；同频（无大小核）或读不到拓扑时返回 0。 */
    static int bigCoreCount() {
        List<Core> cs = cores();
        if (cs.size() < 2) return 0;
        long max = maxFreq(cs);
        int n = 0;
        for (Core c : cs) if (isBig(c, max)) n++;
        return n == cs.size() ? 0 : n;
    }

    /** 连续的大核区间（如 6-7）；不连续或不存在时返回 null。 */
    static String bigCoreRange() {
        List<Core> cs = cores();
        if (cs.size() < 2) return null;
        long max = maxFreq(cs);
        int lo = -1, hi = -1, n = 0;
        for (Core c : cs) {
            if (isBig(c, max)) {
                if (lo < 0) lo = c.id;
                hi = c.id;
                n++;
            }
        }
        if (n == 0 || n == cs.size()) return null;
        return (hi - lo + 1 == n) ? lo + "-" + hi : null;
    }

    /** 非连续大核的位掩码（十六进制，供 -C 使用）；不适用时返回 null。 */
    static String bigCoreMaskHex() {
        List<Core> cs = cores();
        if (cs.size() < 2) return null;
        long max = maxFreq(cs);
        long bits = 0;
        int n = 0;
        for (Core c : cs) {
            if (isBig(c, max)) {
                bits |= 1L << c.id;
                n++;
            }
        }
        if (n == 0 || n == cs.size()) return null;
        return Long.toHexString(bits).toUpperCase();
    }

    /** 自动线程数：大核个数，限制在 2..6；读不到拓扑时按总核数折半。 */
    static int recommendedThreads() {
        int big = bigCoreCount();
        if (big > 0) return Math.min(6, Math.max(2, big));
        int n = Runtime.getRuntime().availableProcessors();
        return Math.min(4, Math.max(2, n / 2));
    }

    /**
     * 设备是否支持 Vulkan 1.2。llama.cpp 的 Vulkan 后端最低要求 1.2，
     * 不满足时只能走 CPU（Vulkan 1.1 的 Adreno 620 等机型属于此类）。
     */
    static boolean supportsVulkan12(Context ctx) {
        try {
            return ctx.getPackageManager().hasSystemFeature(
                    PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00402000 /* VK 1.2 */);
        } catch (Throwable t) {
            return false;
        }
    }
}
