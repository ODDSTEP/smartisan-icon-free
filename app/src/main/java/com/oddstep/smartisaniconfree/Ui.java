package com.oddstep.smartisaniconfree;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** Smartisan Icon 1:1 视觉设计规范（基于界面实测像素标定）。 */
public final class Ui {
    private Ui() {}

    public static final int RED = Color.rgb(0xC8, 0x3A, 0x30);
    public static final int RED_LIGHT_BG = Color.rgb(0xFB, 0xEA, 0xE8);
    public static final int GREEN = Color.rgb(0x1D, 0x87, 0x3B);
    public static final int GREEN_BG = Color.rgb(0xE6, 0xF4, 0xEA);
    public static final int ORANGE = Color.rgb(0xC7, 0x64, 0x1E);
    public static final int ORANGE_BG = Color.rgb(0xFE, 0xF1, 0xE3);
    public static final int BLUE_BADGE = Color.rgb(0x50, 0xD6, 0xCA);

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static int statusBarHeight(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 24);
    }

    public static boolean isDark(Context c) {
        String mode = Prefs.get(c).themeMode();
        if ("dark".equals(mode)) return true;
        if ("light".equals(mode)) return false;
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void applyWindowTheme(Activity act) {
        boolean dark = isDark(act);
        act.setTheme(dark ? R.style.AppThemeDark : R.style.AppTheme);
        Window w = act.getWindow();
        w.setStatusBarColor(dark ? Color.rgb(0x1E, 0x1E, 0x1E) : Color.WHITE);
        w.setNavigationBarColor(dark ? Color.rgb(0x1E, 0x1E, 0x1E) : Color.WHITE);
        if (Build.VERSION.SDK_INT >= 23) {
            int flags = w.getDecorView().getSystemUiVisibility();
            if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    // 语义色
    public static int pageBg(Context c) { return isDark(c) ? Color.rgb(0x16, 0x16, 0x16) : Color.rgb(0xF1, 0xF1, 0xF1); }
    public static int cardBg(Context c) { return isDark(c) ? Color.rgb(0x24, 0x24, 0x24) : Color.WHITE; }
    public static int barBg(Context c) { return isDark(c) ? Color.rgb(0x1E, 0x1E, 0x1E) : Color.WHITE; }
    public static int border(Context c) { return isDark(c) ? Color.rgb(0x35, 0x35, 0x35) : Color.rgb(0xE0, 0xE0, 0xE0); }
    public static int divider(Context c) { return isDark(c) ? Color.rgb(0x32, 0x32, 0x32) : Color.rgb(0xEA, 0xEA, 0xEA); }
    public static int textPrimary(Context c) { return isDark(c) ? Color.rgb(0xEF, 0xEF, 0xEF) : Color.rgb(0x22, 0x22, 0x22); }
    public static int textSecondary(Context c) { return isDark(c) ? Color.rgb(0x99, 0x99, 0x99) : Color.rgb(0x8C, 0x8C, 0x8C); }
    public static int textHint(Context c) { return isDark(c) ? Color.rgb(0x77, 0x77, 0x77) : Color.rgb(0xAA, 0xAA, 0xAA); }
    public static int trackBg(Context c) { return isDark(c) ? Color.rgb(0x2C, 0x2C, 0x2C) : Color.rgb(0xE6, 0xE6, 0xE8); }

    public static GradientDrawable rect(int color, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        if (radiusDp > 0) g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable rounded(int color, float radiusDp, int strokeColor, int strokeWidthDp, Context c) {
        GradientDrawable g = rect(color, radiusDp, c);
        if (strokeWidthDp > 0) g.setStroke(dp(c, strokeWidthDp), strokeColor);
        return g;
    }

    public static GradientDrawable cardBgDrawable(Context c) {
        return rounded(cardBg(c), 14, border(c), 1, c);
    }

    public static StateListDrawable rippleBg(int baseColor, int pressedColor, float radiusDp, Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, rect(pressedColor, radiusDp, c));
        s.addState(new int[]{}, rect(baseColor, radiusDp, c));
        return s;
    }

    public static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    public static TextView boldText(Context c, String s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpM(Context c, int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    /** 白底顶栏（含状态栏占位）：左侧返回箭头、居中粗体标题、可选右侧控件。 */
    public static LinearLayout topBar(final Activity act, final String title, final Runnable onBack, View rightView) {
        Context c = act;
        LinearLayout outer = new LinearLayout(c);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(barBg(c));

        View status = new View(c);
        status.setBackgroundColor(barBg(c));
        outer.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, statusBarHeight(c)));

        FrameLayout bar = new FrameLayout(c);
        outer.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 60)));

        float titleSp = title.length() > 12 ? 17f : (title.length() > 8 ? 18.5f : 20f);
        TextView tv = boldText(c, title, titleSp, textPrimary(c));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        tp.leftMargin = dp(c, 44);
        tp.rightMargin = dp(c, 44);
        bar.addView(tv, tp);

        if (onBack != null) {
            ImageView back = new ImageView(c);
            back.setImageResource(R.drawable.ic_back);
            back.setScaleType(ImageView.ScaleType.CENTER);
            back.setContentDescription(c.getString(R.string.common_back_cd));
            back.setBackground(rippleBg(Color.TRANSPARENT, trackBg(c), 24, c));
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(c, 48), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.LEFT | Gravity.CENTER_VERTICAL);
            bp.leftMargin = dp(c, 6);
            bar.addView(back, bp);
            back.setOnClickListener(v -> onBack.run());
        }

        if (rightView != null) {
            FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            rp.rightMargin = dp(c, 8);
            bar.addView(rightView, rp);
        }

        View line = new View(c);
        line.setBackgroundColor(divider(c));
        outer.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 0.7f)));
        return outer;
    }

    public static LinearLayout topBarSimple(Context c, final Activity act, final String title, final Runnable onBack, View rightView) {
        return topBar(act, title, onBack, rightView);
    }

    /** 分区标题（灰字 14sp，位于卡片上方）。 */
    public static TextView sectionHeader(Context c, String s) {
        TextView t = text(c, s, 14, textSecondary(c));
        t.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        return t;
    }

    /** 卡片容器，可逐行加入 addRow 并自动添加分隔线。 */
    public static final class Card {
        public final LinearLayout root;
        private final Context c;
        private boolean hasRow = false;

        public Card(Context c) {
            this.c = c;
            root = new LinearLayout(c);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackground(cardBgDrawable(c));
            root.setClipToOutline(true);
        }

        public Card add(View v) {
            if (hasRow) {
                View d = new View(c);
                d.setBackgroundColor(divider(c));
                root.addView(d, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 0.7f)));
            }
            root.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            hasRow = true;
            return this;
        }

        public Card kv(String label, String value) { return add(kvRow(c, label, value, null)); }
        public Card kv(String label, String value, Runnable onClick) { return add(kvRow(c, label, value, onClick)); }

        public Card nav(String label, String sub, String value, Runnable onClick) {
            return add(navRow(c, label, sub, value, onClick));
        }
    }

    /** 还原截图规格：左右 16dp 内边距、标签列宽 100dp、最小行高 54dp、17sp 字。 */
    public static View kvRow(Context c, String label, String value, final Runnable onClick) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setMinimumHeight(dp(c, 54));
        //noinspection ResourceType
        row.setPadding(dp(c, 16), dp(c, 13), dp(c, 16), dp(c, 13));
        row.setBackground(rippleBg(cardBg(c), trackBg(c), 0, c));
        if (onClick != null) {
            row.setClickable(true);
            row.setFocusable(true);
        }

        TextView l = text(c, label, 16.5f, textSecondary(c));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 96), ViewGroup.LayoutParams.WRAP_CONTENT);
        row.addView(l, lp);

        TextView v = text(c, value, 16.5f, textPrimary(c));
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        vp.leftMargin = dp(c, 8);
        row.addView(v, vp);

        if (onClick != null) {
            TextView chev = text(c, "›", 24, textHint(c));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.leftMargin = dp(c, 8);
            row.addView(chev, cp);
            row.setOnClickListener(view -> onClick.run());
        }
        return row;
    }

    /** 列表导航行：主标题 + 灰色副标题 + 右侧值/箭头。 */
    public static View navRow(Context c, String title, String sub, String value, final Runnable onClick) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 64));
        row.setPadding(dp(c, 16), dp(c, 12), dp(c, 14), dp(c, 12));
        row.setBackground(rippleBg(cardBg(c), trackBg(c), 0, c));
        if (onClick != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> onClick.run());
        }

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(c, title, 16, textPrimary(c));
        col.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = text(c, sub, 12.5f, textSecondary(c));
            s.setMaxLines(1);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(s, lpM(c, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0));
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (value != null && !value.isEmpty()) {
            TextView v = text(c, value, 14, textSecondary(c));
            v.setSingleLine(true);
            row.addView(v, lpM(c, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 6, 0));
        }
        TextView chev = text(c, "›", 22, textHint(c));
        row.addView(chev);
        return row;
    }

    /** 圆角按钮。 */
    public static TextView button(Context c, String label, boolean primary, final Runnable onClick) {
        TextView b = boldText(c, label, 15, primary ? Color.WHITE : textPrimary(c));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        b.setMinimumHeight(dp(c, 46));
        if (primary) {
            b.setBackground(rippleBg(RED, Color.rgb(0xA8, 0x2C, 0x24), 10, c));
        } else {
            b.setBackground(rippleBg(isDark(c) ? Color.rgb(0x2E,0x2E,0x2E) : Color.rgb(0xF0,0xF0,0xF2), trackBg(c), 10, c));
        }
        b.setClickable(true);
        b.setFocusable(true);
        if (onClick != null) b.setOnClickListener(v -> onClick.run());
        return b;
    }

    public static TextView chip(Context c, String label, boolean active, final Runnable onClick) {
        TextView t = text(c, label, 13.5f, active ? Color.WHITE : textSecondary(c));
        t.setGravity(Gravity.CENTER);
        if (active) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7));
        t.setBackground(rounded(active ? RED : cardBg(c), 18, active ? RED : border(c), 1, c));
        t.setClickable(true);
        if (onClick != null) t.setOnClickListener(v -> onClick.run());
        return t;
    }

    public static TextView badge(Context c, String label, int textColor, int bgColor) {
        TextView t = text(c, label, 11, textColor);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 7), dp(c, 2), dp(c, 7), dp(c, 2));
        t.setBackground(rect(bgColor, 6, c));
        t.setSingleLine(true);
        return t;
    }

    /** 圆角胶囊子标签栏（iconhub tabTrackBg / tabPillBg 风格）。 */
    public static LinearLayout pillTabs(Context c, String[] labels, final boolean[] checkedHolder, final Runnable onChange) {
        final LinearLayout track = new LinearLayout(c);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setPadding(dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
        track.setBackground(rect(trackBg(c), 12, c));
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView tv = text(c, labels[i], 14.5f, textSecondary(c));
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(c, 38), 1f);
            track.addView(tv, p);
        }
        Runnable render = () -> {
            for (int i = 0; i < labels.length; i++) {
                TextView tv = (TextView) track.getChildAt(i);
                boolean sel = checkedHolder[i];
                tv.setTextColor(sel ? textPrimary(c) : textSecondary(c));
                tv.setTypeface(tv.getTypeface(), sel ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                tv.setBackground(sel ? rect(isDark(c) ? Color.rgb(0x44,0x44,0x44) : Color.WHITE, 10, c) : null);
            }
        };
        render.run();
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            track.getChildAt(i).setOnClickListener(v -> {
                for (int j = 0; j < labels.length; j++) checkedHolder[j] = (j == idx);
                render.run();
                if (onChange != null) onChange.run();
            });
        }
        return track;
    }

    public static EditText searchInput(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(textHint(c));
        e.setTextColor(textPrimary(c));
        e.setTextSize(14.5f);
        e.setSingleLine(true);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        e.setBackground(rect(isDark(c) ? Color.rgb(0x2E,0x2E,0x2E) : Color.rgb(0xF3,0xF3,0xF5), 10, c));
        e.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        return e;
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static void copyText(Context c, String text) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("icon", text));
    }

    public static void hideKeyboard(Context c, View v) {
        InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && v != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    public static void tint(Drawable d, int color) {
        if (d != null) d.setColorFilter(color, PorterDuff.Mode.SRC_IN);
    }
}
