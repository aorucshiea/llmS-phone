package com.llms.phone;

import android.content.Context;

import java.util.Locale;

/**
 * 界面语言：auto（跟随系统）/ zh / en。
 * 中文系统默认中文，其他系统默认英文；设置页可手动覆盖。
 */
public final class I18n {
    public static final String AUTO = "auto";
    public static final String ZH = "zh";
    public static final String EN = "en";

    private I18n() {
    }

    public static String mode(Context c) {
        String m = c.getSharedPreferences("llms", Context.MODE_PRIVATE)
                .getString("lang", AUTO);
        return m == null || m.isEmpty() ? AUTO : m;
    }

    public static void setMode(Context c, String mode) {
        c.getSharedPreferences("llms", Context.MODE_PRIVATE)
                .edit().putString("lang", mode).apply();
    }

    /** 解析后的实际语言：zh / en。 */
    public static String lang(Context c) {
        String m = mode(c);
        if (ZH.equals(m) || EN.equals(m)) return m;
        String sys = Locale.getDefault().getLanguage();
        return sys != null && sys.toLowerCase(Locale.ROOT).startsWith("zh") ? ZH : EN;
    }

    public static boolean zh(Context c) {
        return ZH.equals(lang(c));
    }

    /** 取当前语言的文案。 */
    public static String t(Context c, String zh, String en) {
        return zh(c) ? zh : en;
    }

    public static String modeLabel(Context c, String mode) {
        if (AUTO.equals(mode)) return t(c, "跟随系统", "System");
        return ZH.equals(mode) ? "中文" : "English";
    }
}
