package com.oddstep.smartisaniconfree;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.oddstep.smartisaniconfree.pack.IconPackGenerator;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** 「我的图标包」：完全在本机生成、签名、安装和导出标准图标包 APK。 */
public class IconPackPage extends Page {
    private static final String LATEST_APK_NAME = "SmartisanIconPack.apk";
    private static final String PACK_LABEL = "Smartisan Icon Pack";

    private TextView statusText, countsText, progressText, generateBtn, installBtn, exportBtn;
    private LinearLayout newAdaptedCard;
    private LinearLayout historyBox;
    private Switch includeCustomSwitch;
    private boolean includeCustom = true;
    private boolean generating = false;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService downloadPool = Executors.newFixedThreadPool(8);
    private final AtomicBoolean cancelFlag = new AtomicBoolean(false);
    private volatile int lastAdaptedCount = -1;

    @Override protected View build(MainActivity h) {
        LinearLayout root = new LinearLayout(h);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.pageBg(h));
        root.addView(Ui.topBar(h, h.getString(R.string.iconpack_title), h::popPage, null));

        ScrollView sv = new ScrollView(h);
        sv.setClipToPadding(false);
        LinearLayout content = new LinearLayout(h);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 28));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 顶部图标包概览卡
        LinearLayout hero = new LinearLayout(h);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setBackground(Ui.cardBgDrawable(h));
        hero.setPadding(Ui.dp(h, 18), Ui.dp(h, 24), Ui.dp(h, 18), Ui.dp(h, 22));

        ImageView icon = new ImageView(h);
        icon.setImageResource(R.drawable.app_icon_art);
        hero.addView(icon, new LinearLayout.LayoutParams(Ui.dp(h, 96), Ui.dp(h, 96)));

        TextView packTitle = Ui.boldText(h, PACK_LABEL, 20, Ui.textPrimary(h));
        hero.addView(packTitle, Ui.lpM(h, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));

        statusText = Ui.text(h, h.getString(R.string.iconpack_not_installed), 13, Ui.textSecondary(h));
        hero.addView(statusText, Ui.lpM(h, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 5, 0, 0));

        countsText = Ui.text(h, "正在统计本机应用…", 13, Ui.textPrimary(h));
        hero.addView(countsText, Ui.lpM(h, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));
        content.addView(hero);

        // 新增适配提醒
        newAdaptedCard = new LinearLayout(h);
        newAdaptedCard.setOrientation(LinearLayout.VERTICAL);
        newAdaptedCard.setBackground(Ui.rounded(0xFFFFF5F2, 12, 0xFFFFD8CC, 1, h));
        newAdaptedCard.setPadding(Ui.dp(h, 16), Ui.dp(h, 14), Ui.dp(h, 16), Ui.dp(h, 14));
        newAdaptedCard.setVisibility(View.GONE);
        content.addView(newAdaptedCard, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));

        // 选项卡
        content.addView(Ui.sectionHeader(h, "生成选项"),
                Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 18, 0, 6));
        Ui.Card opts = new Ui.Card(h);
        LinearLayout optRow = new LinearLayout(h);
        optRow.setGravity(Gravity.CENTER_VERTICAL);
        optRow.setPadding(Ui.dp(h, 16), Ui.dp(h, 10), Ui.dp(h, 12), Ui.dp(h, 10));
        LinearLayout optText = new LinearLayout(h);
        optText.setOrientation(LinearLayout.VERTICAL);
        optText.addView(Ui.text(h, "包含本机导入的自定义图标", 15, Ui.textPrimary(h)));
        optText.addView(Ui.text(h, "相册导入与本地关联的图标一并写入安装包", 12, Ui.textSecondary(h)),
                Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 3, 0, 0));
        optRow.addView(optText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        includeCustomSwitch = new Switch(h);
        includeCustomSwitch.setChecked(true);
        includeCustomSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> includeCustom = isChecked);
        optRow.addView(includeCustomSwitch);
        opts.add(optRow);
        content.addView(opts.root, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0));

        // 主操作按钮
        generateBtn = Ui.button(h, h.getString(R.string.iconpack_btn_generate), true, () -> {
            if (generating) cancelGeneration();
            else startGeneration();
        });
        content.addView(generateBtn, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(h, 50), 0, 18, 0, 0));

        LinearLayout installRow = new LinearLayout(h);
        installBtn = Ui.button(h, h.getString(R.string.iconpack_btn_install), false, this::installOrRequestPermission);
        exportBtn = Ui.button(h, h.getString(R.string.iconpack_btn_export_apk), false, this::exportApk);
        installRow.addView(installBtn, new LinearLayout.LayoutParams(0, Ui.dp(h, 48), 1f));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(0, Ui.dp(h, 48), 1f);
        ep.leftMargin = Ui.dp(h, 10);
        installRow.addView(exportBtn, ep);
        content.addView(installRow, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));

        progressText = Ui.text(h, "", 12.5f, Ui.RED);
        progressText.setGravity(Gravity.CENTER);
        progressText.setVisibility(View.GONE);
        content.addView(progressText, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));

        // 历史生成记录
        content.addView(Ui.sectionHeader(h, "生成记录"),
                Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 20, 0, 6));
        historyBox = new LinearLayout(h);
        historyBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(historyBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        renderHistory();

        // 使用说明
        TextView hint = Ui.text(h, h.getString(R.string.iconpack_usage_hint), 12.5f, Ui.textSecondary(h));
        hint.setLineSpacing(Ui.dp(h, 5), 1f);
        content.addView(hint, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 18, 4, 0));

        refreshStatusAsync();
        return root;
    }

    private void renderHistory() {
        if (host == null || historyBox == null) return;
        historyBox.removeAllViews();
        Ui.Card history = new Ui.Card(host);
        String generatedAt = Prefs.get(host).packGeneratedAt();
        if (generatedAt != null && !generatedAt.isEmpty()) {
            history.kv("本次生成版本", "v" + Prefs.get(host).packVersionCode() + " · " + generatedAt);
            history.kv(host.getString(R.string.mine_stat_adapted), Prefs.get(host).packIncludedAdaptedCount() + " 个应用样式");
        } else {
            LinearLayout row = new LinearLayout(host);
            row.setPadding(Ui.dp(host, 16), Ui.dp(host, 16), Ui.dp(host, 16), Ui.dp(host, 16));
            row.addView(Ui.text(host, "尚未生成图标包，点击上方「生成图标包」开始", 14, Ui.textSecondary(host)));
            history.add(row);
        }
        historyBox.addView(history.root);
    }

    @Override public void onShow() {
        if (statusText != null) refreshStatusAsync();
    }

    private void refreshStatusAsync() {
        io.execute(() -> {
            List<AppScanner.InstalledApp> apps = AppScanner.loadInstalledApps(host);
            int adapted = 0;
            for (AppScanner.InstalledApp a : apps) if (a.adapted) adapted++;
            final int total = apps.size();
            final int adaptedCount = adapted;
            main.post(() -> {
                if (host == null) return;
                lastAdaptedCount = adaptedCount;
                if (countsText != null) {
                    countsText.setText(host.getString(R.string.iconpack_counts_ready, total, adaptedCount, Math.max(0, total - adaptedCount)));
                }
                renderPackStatus();
            });
        });
    }

    private void renderPackStatus() {
        Prefs p = Prefs.get(host);
        Integer installedVer = installedPackVersion(host);
        File latest = new File(new File(host.getFilesDir(), "packs"), LATEST_APK_NAME);
        boolean hasFile = latest.exists() && latest.length() > 0 && p.packApkPath() != null;
        StringBuilder sb = new StringBuilder();
        if (installedVer != null) sb.append(host.getString(R.string.iconpack_installed_ver, installedVer));
        else sb.append(host.getString(R.string.iconpack_not_installed));
        if (hasFile) sb.append(" · 本地已生成 v").append(p.packVersionCode());
        if (statusText != null) statusText.setText(sb.toString());

        int included = p.packIncludedAdaptedCount();
        if (newAdaptedCard != null && lastAdaptedCount >= 0 && hasFile && lastAdaptedCount > included) {
            newAdaptedCard.removeAllViews();
            int diff = lastAdaptedCount - included;
            newAdaptedCard.addView(Ui.boldText(host, host.getString(R.string.iconpack_new_adapted_title, diff), 14, Ui.RED));
            TextView d = Ui.text(host, host.getString(R.string.iconpack_new_adapted_desc), 12.5f, Ui.textSecondary(host));
            newAdaptedCard.addView(d, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 5, 0, 0));
            newAdaptedCard.setVisibility(View.VISIBLE);
        } else if (newAdaptedCard != null) {
            newAdaptedCard.setVisibility(View.GONE);
        }

        if (!generating) {
            if (generateBtn != null) generateBtn.setText(hasFile ? host.getString(R.string.iconpack_btn_regenerate) : host.getString(R.string.iconpack_btn_generate));
            if (installBtn != null) installBtn.setText(installedVer != null && installedVer < p.packVersionCode() ? host.getString(R.string.iconpack_btn_install_update) : host.getString(R.string.iconpack_btn_install));
        }
    }

    private static Integer installedPackVersion(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(IconPackGenerator.PACK_PACKAGE, 0);
            if (Build.VERSION.SDK_INT >= 28) return (int) pi.getLongVersionCode();
            return pi.versionCode;
        } catch (Exception e) {
            return null;
        }
    }

    private static final class Item {
        String key;
        String pkg;
        String cls;
        String ref;
        Item(String key, String pkg, String cls, String ref) { this.key = key; this.pkg = pkg; this.cls = cls; this.ref = ref; }
    }

    private void startGeneration() {
        if (generating) return;
        generating = true;
        cancelFlag.set(false);
        generateBtn.setText(host.getString(R.string.iconpack_btn_cancel_gen));
        progressText.setVisibility(View.VISIBLE);
        progressText.setText(host.getString(R.string.iconpack_btn_generating));
        setSecondaryEnabled(false);

        final boolean withCustom = includeCustom;
        final int nextVersion = Prefs.get(host).packVersionCode() + 1;

        io.execute(() -> {
            try {
                List<AppScanner.InstalledApp> installed = AppScanner.loadInstalledApps(host);
                Map<String, Item> uniqueItems = new LinkedHashMap<>();
                Map<String, Integer> pkgBindingCount = new ConcurrentHashMap<>();
                for (AppScanner.InstalledApp a : installed) {
                    String ref = Catalog.get().effectiveIconRef(host, a.pkg, a.appKey);
                    if (ref == null) continue;
                    // 主入口 Activity 绑定（保持组件映射第一条即为当前选用图标）
                    String itemKey = "app_" + a.pkg;
                    uniqueItems.put(itemKey, new Item(itemKey, a.pkg, a.activityClass, ref));
                    pkgBindingCount.put(a.pkg, 1);
                }
                if (withCustom) {
                    File dir = Prefs.get(host).customIconDir();
                    File[] files = dir.listFiles();
                    if (files != null) {
                        Arrays.sort(files, (x, y) -> x.getName().compareToIgnoreCase(y.getName()));
                        for (File f : files) {
                            if (!f.isFile() || !f.getName().endsWith(".png")) continue;
                            String pkg = f.getName().substring(0, f.getName().length() - 4);
                            String key = "custom_" + pkg;
                            if (!uniqueItems.containsKey(key)) {
                                uniqueItems.put(key, new Item(key, pkg, pkg, "local:" + f.getAbsolutePath()));
                            }
                        }
                    }
                }

                final List<Item> items = new ArrayList<>(uniqueItems.values());
                final Map<String, byte[]> pngByKey = new ConcurrentHashMap<>();
                final int total = items.size();
                final java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger(0);

                CountDownLatch latch = new CountDownLatch(items.size());
                for (final Item it : items) {
                    downloadPool.execute(() -> {
                        try {
                            if (!cancelFlag.get()) {
                                byte[] png = IconLoader.get().getPngBytesBlocking(host, it.ref);
                                if (png != null && png.length > 0) pngByKey.put(it.key, png);
                            }
                        } catch (Exception ignored) {
                        } finally {
                            int d = done.incrementAndGet();
                            latch.countDown();
                            if (d % 4 == 0 || d == total) {
                                main.post(() -> {
                                    if (generating) progressText.setText("正在准备图标 " + d + " / " + total);
                                });
                            }
                        }
                    });
                }
                latch.await();
                if (cancelFlag.get()) {
                    main.post(() -> finishGenerationUi(false, "已取消生成"));
                    return;
                }

                List<IconPackGenerator.Binding> bindings = new ArrayList<>();
                // 每个应用的精确 Activity 绑定优先
                for (Item it : items) {
                    if (!pngByKey.containsKey(it.key)) continue;
                    if (it.cls != null && !it.cls.isEmpty()) {
                        bindings.add(new IconPackGenerator.Binding(it.pkg, it.cls, it.key));
                    }
                }
                // 再补充包名兜底绑定（组件 class=package 仅用于无精确 Activity 时的包级回退）
                for (Item it : items) {
                    if (!pngByKey.containsKey(it.key)) continue;
                    bindings.add(new IconPackGenerator.Binding(it.pkg, it.pkg, it.key));
                }

                if (pngByKey.isEmpty()) {
                    main.post(() -> finishGenerationUi(false, "没有可写入的已适配图标，请先适配或上传图标"));
                    return;
                }

                main.post(() -> progressText.setText("正在签名并封装 APK…"));
                byte[] dexBytes = readAsset(host, "pack_template/classes.dex");
                byte[] iconPng = readAsset(host, "pack_template/pack_icon.png");
                byte[] p12Bytes = readAsset(host, "pack_template/signing.p12");
                byte[] apk = IconPackGenerator.buildApk(PACK_LABEL, nextVersion, dexBytes, iconPng, bindings, pngByKey, p12Bytes);

                File packsDir = new File(host.getFilesDir(), "packs");
                if (!packsDir.exists()) packsDir.mkdirs();
                File target = new File(packsDir, LATEST_APK_NAME);
                try (FileOutputStream fos = new FileOutputStream(target)) {
                    fos.write(apk);
                }
                String time = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
                Prefs p = Prefs.get(host);
                p.setPackVersionCode(nextVersion);
                p.setPackGeneratedAt(time);
                p.setPackIncludedAdaptedCount(totalAdaptedWritten(uniqueItems, pngByKey));
                p.setPackApkPath(target.getAbsolutePath());
                main.post(() -> finishGenerationUi(true, "已生成 v" + nextVersion + "（含 " + bindings.size() + " 条组件映射），可直接安装"));
            } catch (Throwable e) {
                final String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                main.post(() -> finishGenerationUi(false, "生成失败：" + msg));
            }
        });
    }

    private int totalAdaptedWritten(Map<String, Item> uniqueItems, Map<String, byte[]> pngs) {
        int n = 0;
        for (Item it : uniqueItems.values()) if (pngs.containsKey(it.key)) n++;
        return n;
    }

    private static byte[] readAsset(Context c, String path) throws Exception {
        try (InputStream in = c.getAssets().open(path)) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    private void finishGenerationUi(boolean ok, String message) {
        generating = false;
        if (host == null) return;
        if (generateBtn != null) generateBtn.setText(ok ? host.getString(R.string.iconpack_btn_regenerate) : host.getString(R.string.iconpack_btn_generate));
        setSecondaryEnabled(true);
        if (progressText != null) progressText.setText(message);
        Ui.toast(host, message);
        renderHistory();
        refreshStatusAsync();
    }

    private void setSecondaryEnabled(boolean enabled) {
        if (installBtn != null) {
            installBtn.setEnabled(enabled);
            installBtn.setAlpha(enabled ? 1f : 0.5f);
        }
        if (exportBtn != null) {
            exportBtn.setEnabled(enabled);
            exportBtn.setAlpha(enabled ? 1f : 0.5f);
        }
        if (includeCustomSwitch != null) includeCustomSwitch.setEnabled(enabled);
    }

    private void cancelGeneration() {
        cancelFlag.set(true);
        progressText.setText("正在取消…");
    }

    private File latestApkFile() {
        return new File(new File(host.getFilesDir(), "packs"), LATEST_APK_NAME);
    }

    private void installOrRequestPermission() {
        final File apk = latestApkFile();
        if (!apk.exists() || apk.length() == 0) {
            Ui.toast(host, "请先点击「生成图标包」");
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !host.getPackageManager().canRequestPackageInstalls()) {
            Ui.toast(host, host.getString(R.string.iconpack_perm_open_settings));
            Intent it = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + host.getPackageName()));
            try {
                host.startForResult(it, (resultCode, data) -> {
                    if (Build.VERSION.SDK_INT < 26 || host.getPackageManager().canRequestPackageInstalls()) {
                        launchPackageInstaller(apk);
                    } else {
                        Ui.toast(host, host.getString(R.string.iconpack_perm_open_settings));
                    }
                });
            } catch (Exception e) {
                openUnknownSourcesSettings();
            }
            return;
        }
        launchPackageInstaller(apk);
    }

    private void openUnknownSourcesSettings() {
        try {
            host.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
        } catch (ActivityNotFoundException ignored) {}
    }

    private void launchPackageInstaller(File apk) {
        try {
            Uri uri = PackProvider.uriFor(apk.getName());
            Intent it = new Intent(Intent.ACTION_VIEW);
            it.setDataAndType(uri, "application/vnd.android.package-archive");
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            host.startActivity(it);
        } catch (Exception e) {
            Ui.toast(host, "无法调起系统安装器：" + e.getMessage());
        }
    }

    private void exportApk() {
        final File apk = latestApkFile();
        if (!apk.exists() || apk.length() == 0) {
            Ui.toast(host, "请先生成图标包");
            return;
        }
        int vc = Math.max(1, Prefs.get(host).packVersionCode());
        Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("application/vnd.android.package-archive");
        it.putExtra(Intent.EXTRA_TITLE, "SmartisanIconPack-v" + vc + ".apk");
        try {
            host.startForResult(it, (resultCode, data) -> {
                if (resultCode != android.app.Activity.RESULT_OK || data == null || data.getData() == null) return;
                final Uri targetUri = data.getData();
                Ui.toast(host, "正在导出 APK…");
                io.execute(() -> {
                    try (InputStream in = new FileInputStream(apk);
                         OutputStream out = host.getContentResolver().openOutputStream(targetUri, "w")) {
                        if (out == null) throw new Exception("无法打开目标位置");
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                        main.post(() -> Ui.toast(host, host.getString(R.string.iconpack_export_success)));
                    } catch (Exception e) {
                        main.post(() -> Ui.toast(host, host.getString(R.string.iconpack_export_failed) + "：" + e.getMessage()));
                    }
                });
            });
        } catch (Exception e) {
            Ui.toast(host, "当前系统不支持文件导出选择器");
        }
    }

    @Override public void onDestroyPage() {
        cancelFlag.set(true);
        io.shutdownNow();
        downloadPool.shutdownNow();
    }
}
