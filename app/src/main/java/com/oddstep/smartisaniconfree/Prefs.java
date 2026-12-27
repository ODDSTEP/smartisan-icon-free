package com.oddstep.smartisaniconfree;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;

/** 全部本地持久化状态：不登录、不上传、不请求第三方账号服务。 */
public final class Prefs {
    private static final String NAME = "smartisan_icon_free_prefs";
    private static Prefs instance;
    private final SharedPreferences sp;
    private final Context appContext;

    private Prefs(Context c) {
        this.appContext = c.getApplicationContext();
        this.sp = appContext.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static synchronized Prefs get(Context c) {
        if (instance == null) instance = new Prefs(c);
        return instance;
    }

    // 外观模式：light / dark / auto
    public String themeMode() { return sp.getString("theme_mode", "light"); }
    public void setThemeMode(String m) { sp.edit().putString("theme_mode", m).apply(); }

    // 每个应用选用的图标 sourceId 覆盖
    public String getChosenSourceId(String pkg) { return sp.getString("sel_" + pkg, null); }
    public void setChosenSourceId(String pkg, String sourceId) {
        sp.edit().putString("sel_" + pkg, sourceId).apply();
    }

    // 从图库手动关联已有图标（与默认样式选择分开记录，方便统计“已适配关联”）
    public String getLinkedSourceId(String pkg) { return sp.getString("link_" + pkg, null); }
    public void setLinkedSourceId(String pkg, String sourceId) {
        sp.edit().putString("link_" + pkg, sourceId).apply();
    }

    // 本地上传的自定义图标文件（保存在 filesDir/custom_icons/<pkg>.png）
    public File customIconDir() {
        File d = new File(appContext.getFilesDir(), "custom_icons");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public File customIconFile(String pkg) {
        return new File(customIconDir(), pkg + ".png");
    }

    public boolean hasCustomIcon(String pkg) {
        File f = customIconFile(pkg);
        return f.exists() && f.length() > 0;
    }

    public void setHasCustomIcon(String pkg, boolean has) {
        File f = customIconFile(pkg);
        if (has) sp.edit().putLong("cicon_t_" + pkg, System.currentTimeMillis()).apply();
        else {
            sp.edit().remove("cicon_t_" + pkg).apply();
            if (f.exists()) f.delete();
        }
    }

    public long customIconTime(String pkg) { return sp.getLong("cicon_t_" + pkg, 0L); }

    // 求图/支持适配本地记录
    public boolean hasRequested(String pkg) { return sp.getBoolean("req_" + pkg, false); }
    public void setRequested(String pkg, boolean r) { sp.edit().putBoolean("req_" + pkg, r).apply(); }

    public boolean hasSupported(String pkg) { return sp.getBoolean("sup_" + pkg, false); }

    /** 本地支持票数（含确定性基础票数，保证排行榜有自然排序）。 */
    public int supportCount(String pkg) {
        int base = 1 + Math.abs(pkg.hashCode() % 37);
        int extra = sp.getInt("sup_extra_" + pkg, 0);
        return Math.max(0, base + extra);
    }

    public void toggleSupport(String pkg) {
        boolean on = hasSupported(pkg);
        int cur = sp.getInt("sup_extra_" + pkg, 0);
        sp.edit().putBoolean("sup_" + pkg, !on).putInt("sup_extra_" + pkg, on ? cur - 1 : cur + 1).apply();
    }

    // 我的图标包本地状态
    public int packVersionCode() { return sp.getInt("pack_vc", 0); }
    public void setPackVersionCode(int v) { sp.edit().putInt("pack_vc", v).apply(); }
    public String packGeneratedAt() { return sp.getString("pack_gen_at", ""); }
    public void setPackGeneratedAt(String s) { sp.edit().putString("pack_gen_at", s).apply(); }
    public int packIncludedAdaptedCount() { return sp.getInt("pack_adapted_count", 0); }
    public void setPackIncludedAdaptedCount(int n) { sp.edit().putInt("pack_adapted_count", n).apply(); }
    public String packApkPath() { return sp.getString("pack_apk_path", null); }
    public void setPackApkPath(String p) { sp.edit().putString("pack_apk_path", p).apply(); }

    public SharedPreferences raw() { return sp; }
}
