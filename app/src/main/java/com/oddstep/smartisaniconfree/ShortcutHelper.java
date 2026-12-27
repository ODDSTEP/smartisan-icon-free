package com.oddstep.smartisaniconfree;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;

/** 创建带自定义图标的桌面快捷方式，并支持直接启动目标应用。 */
public final class ShortcutHelper {
    private ShortcutHelper() {}

    public static void launchPackage(Context c, String pkg) {
        try {
            Intent it = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (it != null) {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(it);
                return;
            }
        } catch (Exception ignored) {}
        Ui.toast(c, "无法打开该应用，可能已被卸载");
    }

    public static boolean pinShortcut(Activity act, String pkg, String label, Bitmap iconBmp) {
        try {
            Intent launchIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("smartisaniconfree://launch?pkg=" + Uri.encode(pkg)));
            launchIntent.setPackage(act.getPackageName());

            if (Build.VERSION.SDK_INT >= 26) {
                ShortcutManager sm = act.getSystemService(ShortcutManager.class);
                if (sm != null && sm.isRequestPinShortcutSupported()) {
                    Bitmap safeBmp = iconBmp != null ? iconBmp : fallbackBitmap(act);
                    ShortcutInfo info = new ShortcutInfo.Builder(act, "pin_" + pkg + "_" + System.currentTimeMillis())
                            .setShortLabel(label)
                            .setLongLabel(label)
                            .setIcon(Icon.createWithBitmap(safeBmp))
                            .setIntent(launchIntent)
                            .build();
                    boolean ok = sm.requestPinShortcut(info, null);
                    if (ok) {
                        Ui.toast(act, "请在桌面确认添加快捷方式");
                        return true;
                    }
                }
            }

            // 兼容部分国产桌面
            Bitmap safeBmp = iconBmp != null ? iconBmp : fallbackBitmap(act);
            Intent shortcut = new Intent("com.android.launcher.action.INSTALL_SHORTCUT");
            shortcut.putExtra(Intent.EXTRA_SHORTCUT_NAME, label);
            shortcut.putExtra("duplicate", false);
            shortcut.putExtra(Intent.EXTRA_SHORTCUT_ICON, safeBmp);
            Intent inner = new Intent(Intent.ACTION_MAIN);
            inner.addCategory(Intent.CATEGORY_LAUNCHER);
            try {
                inner.setComponent(act.getPackageManager().getLaunchIntentForPackage(pkg).getComponent());
            } catch (Exception ignored) {}
            shortcut.putExtra(Intent.EXTRA_SHORTCUT_INTENT, launchIntent);
            act.sendBroadcast(shortcut);
            Ui.toast(act, "已请求桌面添加图标快捷方式");
            return true;
        } catch (Exception e) {
            Ui.toast(act, "当前桌面不支持直接创建快捷方式，可导出图标包在桌面设置中应用");
            return false;
        }
    }

    private static Bitmap fallbackBitmap(Context c) {
        Drawable d = c.getApplicationInfo().loadIcon(c.getPackageManager());
        int w = Math.max(192, d.getIntrinsicWidth()), h = Math.max(192, d.getIntrinsicHeight());
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(cv);
        return b;
    }

    public static Bitmap loadIconBitmapForRef(Context c, String ref, String pkg, Drawable fallback) {
        if (ref != null) {
            try {
                if (ref.startsWith("local:")) {
                    Bitmap b = IconLoader.decodeLocalFile(new java.io.File(ref.substring(6)), 512);
                    if (b != null) return IconLoader.centerSquareBitmap(b, 192);
                } else {
                    byte[] png = IconLoader.get().getPngBytesBlocking(c, ref);
                    if (png != null) {
                        Bitmap b = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.length);
                        if (b != null) return IconLoader.centerSquareBitmap(b, 192);
                    }
                }
            } catch (Exception ignored) {}
        }
        if (fallback != null) {
            Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            fallback.setBounds(0, 0, 192, 192);
            fallback.draw(cv);
            return b;
        }
        return fallbackBitmap(c);
    }
}
