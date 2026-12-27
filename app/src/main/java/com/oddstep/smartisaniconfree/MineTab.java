package com.oddstep.smartisaniconfree;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 底部第 3 个 Tab「我的」：不含登录/激活/会员/付费功能。 */
public class MineTab extends Page {
    private TextView statIconsValue, statAdaptedValue, cacheValue, themeValue;
    private LinearLayout cardsRoot;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();

    @Override
    protected View build(MainActivity host) {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.pageBg(host));

        root.addView(Ui.topBar(host, host.getString(R.string.mine_title), null, null));

        ScrollView sv = new ScrollView(host);
        sv.setClipToPadding(false);
        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 24));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        cardsRoot = content;

        // 个人卡片（免费开源版，无登录按钮、无激活徽章）
        LinearLayout profileCard = new LinearLayout(host);
        profileCard.setOrientation(LinearLayout.VERTICAL);
        profileCard.setBackground(Ui.cardBgDrawable(host));

        LinearLayout topRow = new LinearLayout(host);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(Ui.dp(host, 16), Ui.dp(host, 18), Ui.dp(host, 16), Ui.dp(host, 16));

        // 圆形“未”字头像占位
        TextView avatar = Ui.boldText(host, "免", 22, Ui.textSecondary(host));
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Ui.trackBg(host));
        avatar.setBackground(circle);
        topRow.addView(avatar, new LinearLayout.LayoutParams(Ui.dp(host, 58), Ui.dp(host, 58)));

        LinearLayout info = new LinearLayout(host);
        info.setOrientation(LinearLayout.VERTICAL);
        info.addView(Ui.boldText(host, host.getString(R.string.mine_offline_profile_title), 19, Ui.textPrimary(host)));
        TextView sub = Ui.text(host, host.getString(R.string.mine_offline_profile_subtitle), 12, Ui.textSecondary(host));
        info.addView(sub, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 5, 0, 0));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ip.leftMargin = Ui.dp(host, 14);
        topRow.addView(info, ip);

        topRow.addView(Ui.badge(host, host.getString(R.string.mine_badge_free), Ui.GREEN, Ui.GREEN_BG));
        profileCard.addView(topRow);

        View div = new View(host);
        div.setBackgroundColor(Ui.divider(host));
        profileCard.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 0.7f)));

        LinearLayout stats = new LinearLayout(host);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setGravity(Gravity.CENTER);
        stats.addView(makeStat("收录图标", "…", true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stats.addView(makeStat("本机已适配", "…", false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        profileCard.addView(stats);

        content.addView(profileCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 图标共创分组
        addSectionHeader(host, content, host.getString(R.string.mine_group_cocreation));
        Ui.Card cocreate = new Ui.Card(host);
        cocreate.nav(host.getString(R.string.mine_row_submit_title), host.getString(R.string.mine_row_submit_sub), null,
                () -> host.pushPage(DetailPages.uploadPage()));
        cocreate.nav(host.getString(R.string.mine_row_works_title), host.getString(R.string.mine_row_works_sub), null,
                () -> host.pushPage(DetailPages.worksPage()));
        cocreate.nav(host.getString(R.string.mine_row_requests_title), host.getString(R.string.mine_row_requests_sub), null,
                () -> host.pushPage(DetailPages.requestsPage()));
        cocreate.nav(host.getString(R.string.mine_row_iconpack_title), host.getString(R.string.mine_row_iconpack_sub), null,
                () -> host.pushPage(new IconPackPage()));
        content.addView(cocreate.root, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 0));

        // 设置与帮助分组
        addSectionHeader(host, content, host.getString(R.string.mine_group_settings));
        Ui.Card settings = new Ui.Card(host);

        LinearLayout themeRow = (LinearLayout) Ui.navRow(host, host.getString(R.string.mine_row_theme_title),
                host.getString(R.string.mine_row_theme_sub), themeLabel(), this::showThemeDialog);
        settings.add(themeRow);

        settings.nav(host.getString(R.string.mine_row_language_title), host.getString(R.string.mine_row_language_sub), "简体中文", () -> {
            new AlertDialog.Builder(host).setTitle(host.getString(R.string.mine_row_language_title))
                    .setSingleChoiceItems(new String[]{"简体中文"}, 0, (d, which) -> d.dismiss())
                    .setNegativeButton(host.getString(R.string.common_cancel), null).show();
        });

        LinearLayout cacheRow = (LinearLayout) Ui.navRow(host, host.getString(R.string.mine_row_cache_title),
                host.getString(R.string.mine_row_cache_sub), "计算中", this::showCacheDialog);
        settings.add(cacheRow);

        String curVersion = "2.0.0";
        try { curVersion = host.getPackageManager().getPackageInfo(host.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        settings.nav(host.getString(R.string.mine_row_update_title),
                host.getString(R.string.mine_row_update_sub, curVersion), null, this::checkUpdate);
        settings.nav(host.getString(R.string.mine_row_about_title), host.getString(R.string.mine_row_about_sub), null,
                () -> host.pushPage(DetailPages.aboutPage()));
        content.addView(settings.root, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 0));

        TextView footer = Ui.text(host, host.getString(R.string.mine_offline_footer), 12, Ui.textSecondary(host));
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(1.35f, 1f);
        content.addView(footer, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16, 22, 16, 0));

        updateStatsAsync();
        updateCacheLabelAsync(cacheRow);
        return root;
    }

    private View makeStat(String label, String value, boolean openGallery) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, Ui.dp(host, 12), 0, Ui.dp(host, 12));
        TextView v = Ui.boldText(host, value, 20, Ui.textPrimary(host));
        v.setGravity(Gravity.CENTER);
        TextView l = Ui.text(host, label, 12, Ui.textSecondary(host));
        l.setGravity(Gravity.CENTER);
        box.addView(v);
        box.addView(l, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 3, 0, 0));
        if (statIconsValue == null && openGallery) statIconsValue = v;
        else if (!openGallery) statAdaptedValue = v;
        box.setClickable(true);
        box.setOnClickListener(view -> {
            if (openGallery) host.openAppsSubTab(1);
            else host.openAppsSubTab(0);
        });
        return box;
    }

    private void addSectionHeader(Context c, LinearLayout parent, String s) {
        parent.addView(Ui.sectionHeader(c, s), Ui.lpM(c, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 20, 0, 2));
    }

    private String themeLabel() {
        String m = Prefs.get(host).themeMode();
        if ("dark".equals(m)) return "深色";
        if ("auto".equals(m)) return "跟随系统";
        return "浅色";
    }

    private void showThemeDialog() {
        String[] items = {"浅色", "深色", "跟随系统"};
        String cur = Prefs.get(host).themeMode();
        int checked = "light".equals(cur) ? 0 : ("dark".equals(cur) ? 1 : 2);
        new AlertDialog.Builder(host)
                .setTitle(host.getString(R.string.mine_row_theme_title))
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    String m = which == 0 ? "light" : (which == 1 ? "dark" : "auto");
                    Prefs.get(host).setThemeMode(m);
                    d.dismiss();
                    host.recreate();
                })
                .setNegativeButton(host.getString(R.string.common_cancel), null)
                .show();
    }

    private void updateStatsAsync() {
        if (host == null) return;
        bg.execute(() -> {
            int adapted = 0;
            try {
                for (AppScanner.InstalledApp a : AppScanner.loadInstalledApps(host)) if (a.adapted) adapted++;
            } catch (Exception ignored) {}
            final int finalAdapted = adapted;
            final int totalIcons = Catalog.get().loaded ? Catalog.get().totalIconCount : 5198;
            main.post(() -> {
                if (host == null) return;
                if (statIconsValue != null) statIconsValue.setText(String.valueOf(totalIcons));
                if (statAdaptedValue != null) statAdaptedValue.setText(String.valueOf(finalAdapted));
            });
        });
    }

    private void updateCacheLabelAsync(LinearLayout cacheRow) {
        if (host == null || cacheRow == null) return;
        bg.execute(() -> {
            long bytes = IconLoader.get().cacheSizeBytes(host);
            main.post(() -> setRowRightValue(cacheRow, Ui.formatBytes(bytes)));
        });
    }

    private void setRowRightValue(LinearLayout row, String value) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View ch = row.getChildAt(i);
            if (ch instanceof TextView) {
                TextView t = (TextView) ch;
                String txt = String.valueOf(t.getText());
                if (!txt.equals("›") && i >= row.getChildCount() - 2) {
                    t.setText(value);
                    return;
                }
            }
        }
    }

    private void showCacheDialog() {
        final long bytes = IconLoader.get().cacheSizeBytes(host);
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(host, 22), Ui.dp(host, 12), Ui.dp(host, 22), 0);
        box.addView(Ui.text(host, "当前图标缩略图磁盘缓存与内存缓存占用：", 14, Ui.textSecondary(host)));
        box.addView(Ui.boldText(host, Ui.formatBytes(bytes), 22, Ui.textPrimary(host)), Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));

        final AlertDialog dlg = new AlertDialog.Builder(host)
                .setTitle(host.getString(R.string.mine_cache_dialog_title))
                .setView(box)
                .setNegativeButton(host.getString(R.string.common_cancel), null)
                .setPositiveButton(host.getString(R.string.mine_cache_clear_btn), null)
                .create();
        dlg.setOnShowListener(d -> {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Ui.RED);
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                bg.execute(() -> {
                    long freed = IconLoader.get().clearDiskCache(host);
                    main.post(() -> {
                        if (!host.isFinishing()) {
                            dlg.dismiss();
                            Ui.toast(host, host.getString(R.string.mine_cache_cleared_toast, Ui.formatBytes(freed)));
                        }
                    });
                });
            });
        });
        dlg.show();
    }

    private void checkUpdate() {
        if (host == null) return;
        final TextView msg = Ui.text(host, "正在从 GitHub 图标仓库拉取最新图标目录…", 14, Ui.textSecondary(host));
        msg.setPadding(Ui.dp(host, 24), Ui.dp(host, 20), Ui.dp(host, 24), Ui.dp(host, 8));
        final AlertDialog dlg = new AlertDialog.Builder(host)
                .setTitle(host.getString(R.string.mine_row_update_title))
                .setView(msg)
                .setCancelable(false)
                .setNegativeButton(host.getString(R.string.common_cancel), (d, w) -> d.dismiss())
                .create();
        dlg.show();
        Catalog.get().refreshFromNetwork(host, new Catalog.Callback() {
            @Override public void onReady(Catalog catalog) {
                if (dlg.isShowing()) dlg.dismiss();
                if (!host.isFinishing()) {
                    Ui.toast(host, "图标目录已更新：共 " + catalog.totalIconCount + " 枚图标");
                    updateStatsAsync();
                }
            }
            @Override public void onError(String message) {
                if (dlg.isShowing()) dlg.dismiss();
                if (!host.isFinishing()) {
                    new AlertDialog.Builder(host)
                            .setTitle("更新未成功")
                            .setMessage("本次联网检查失败：" + message + "\n当前已缓存的图标与应用功能不受影响。")
                            .setNegativeButton("稍后", null)
                            .setPositiveButton(host.getString(R.string.common_retry), (d, w) -> checkUpdate())
                            .show();
                }
            }
        });
    }

    @Override public void onShow() {
        updateStatsAsync();
    }

    @Override public void onCatalogUpdated() {
        updateStatsAsync();
    }

    @Override public void onDestroyPage() {
        main.removeCallbacksAndMessages(null);
        bg.shutdownNow();
    }
}
