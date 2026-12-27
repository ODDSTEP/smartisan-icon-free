package com.oddstep.smartisaniconfree;

import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 二级/三级详情页面集合。 */
public final class DetailPages {
    private DetailPages() {}

    public static Page appDetail(AppScanner.InstalledApp app) { return new AppDetailPage(app); }
    public static Page iconDetail(Catalog.IconItem item) { return new IconDetailPage(item, item.appKey); }
    public static Page iconDetail(Catalog.IconItem item, String targetPkg) { return new IconDetailPage(item, targetPkg); }
    public static Page iconPicker(String targetPkg, String targetLabel) { return new IconPickerPage(targetPkg, targetLabel); }
    public static Page unadaptedDetail(AppScanner.InstalledApp app) { return new UnadaptedDetailPage(app); }
    public static Page requestsPage() { return new RequestsPage(); }
    public static Page worksPage() { return new WorksPage(); }
    public static Page uploadPage() { return new UserPages.UploadPage(null, null); }
    public static Page uploadPageFor(String pkg, String label) { return new UserPages.UploadPage(pkg, label); }
    public static Page aboutPage() { return new UserPages.AboutPage(); }

    // ---------------- 应用图标（variants 页） ----------------

    private static final class AppDetailPage extends Page {
        private final AppScanner.InstalledApp app;
        private LinearLayout contentBox;
        private TextView currentStatusText;

        AppDetailPage(AppScanner.InstalledApp app) { this.app = app; }

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));
            root.addView(Ui.topBar(h, h.getString(R.string.variants_title), h::popPage, null));

            ScrollView sv = new ScrollView(h);
            contentBox = new LinearLayout(h);
            contentBox.setOrientation(LinearLayout.VERTICAL);
            contentBox.setPadding(Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 24));
            sv.addView(contentBox);
            root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            renderContent();
            return root;
        }

        private void renderContent() {
            if (host == null || contentBox == null) return;
            contentBox.removeAllViews();
            final Catalog cat = Catalog.get();
            final Prefs prefs = Prefs.get(host);
            app.appKey = cat.resolveAppKey(app.pkg, app.activityClass);
            app.candidateSourceIds = cat.candidateSourceIds(app.pkg, app.appKey);
            app.effectiveRef = cat.effectiveIconRef(host, app.pkg, app.appKey);
            app.adapted = app.effectiveRef != null;

            // Hero 预览卡片
            LinearLayout hero = new LinearLayout(host);
            hero.setOrientation(LinearLayout.VERTICAL);
            hero.setGravity(Gravity.CENTER_HORIZONTAL);
            hero.setBackground(Ui.cardBgDrawable(host));
            hero.setPadding(Ui.dp(host, 20), Ui.dp(host, 24), Ui.dp(host, 20), Ui.dp(host, 22));

            ImageView bigIcon = new ImageView(host);
            bigIcon.setBackground(Ui.rect(Ui.trackBg(host), 28, host));
            hero.addView(bigIcon, new LinearLayout.LayoutParams(Ui.dp(host, 168), Ui.dp(host, 168)));
            Drawable orig = IconLoader.get().originalIcon(host, app.pkg);
            IconLoader.get().bind(host, app.effectiveRef, bigIcon, orig != null ? orig : Ui.rect(Ui.trackBg(host), 28, host));
            if (app.effectiveRef == null && orig != null) bigIcon.setImageDrawable(orig);

            TextView name = Ui.boldText(host, app.label, 21, Ui.textPrimary(host));
            name.setGravity(Gravity.CENTER);
            hero.addView(name, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 18, 0, 0));

            TextView pkgTv = Ui.text(host, app.pkg, 13, Ui.textSecondary(host));
            pkgTv.setGravity(Gravity.CENTER);
            hero.addView(pkgTv, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 5, 0, 0));

            LinearLayout badgeRow = new LinearLayout(host);
            badgeRow.setGravity(Gravity.CENTER);
            TextView statusBadge = app.adapted
                    ? Ui.badge(host, host.getString(R.string.icon_detail_status_published), Ui.GREEN, Ui.GREEN_BG)
                    : Ui.badge(host, host.getString(R.string.unadapted_badge_unadapted), Ui.ORANGE, Ui.ORANGE_BG);
            badgeRow.addView(statusBadge);
            badgeRow.addView(Ui.badge(host, app.candidateSourceIds.size() + " 款在线样式", Ui.textSecondary(host), Ui.trackBg(host)),
                    Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0));
            hero.addView(badgeRow, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));

            contentBox.addView(hero);

            // 主操作按钮
            LinearLayout btnRow = new LinearLayout(host);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView shortcutBtn = Ui.button(host, "创建桌面快捷方式", true, () -> {
                Ui.toast(host, host.getString(R.string.common_processing));
                new Thread(() -> {
                    String ref = cat.effectiveIconRef(host, app.pkg, app.appKey);
                    Bitmap bmp = ShortcutHelper.loadIconBitmapForRef(host, ref, app.pkg, orig);
                    host.runOnUiThread(() -> ShortcutHelper.pinShortcut(host, app.pkg, app.label, bmp));
                }).start();
            });
            btnRow.addView(shortcutBtn, new LinearLayout.LayoutParams(0, Ui.dp(host, 48), 1f));
            TextView openBtn = Ui.button(host, "打开应用", false, () -> ShortcutHelper.launchPackage(host, app.pkg));
            btnRow.addView(openBtn, Ui.lpM(host, 0, Ui.dp(host, 48), 10, 0, 0, 0));
            ((LinearLayout.LayoutParams) openBtn.getLayoutParams()).weight = 1f;
            LinearLayout btnWrap = new LinearLayout(host);
            btnWrap.addView(btnRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 48)));
            contentBox.addView(btnWrap, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 48), 0, 14, 0, 0));

            // 可选图标样式分组
            LinearLayout styleHeader = new LinearLayout(host);
            styleHeader.setGravity(Gravity.CENTER_VERTICAL);
            TextView sh = Ui.sectionHeader(host, host.getString(R.string.variants_group_title));
            styleHeader.addView(sh, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView cnt = Ui.text(host, host.getString(R.string.variants_group_count, app.candidateSourceIds.size() + (prefs.hasCustomIcon(app.pkg) ? 1 : 0)), 12.5f, Ui.textSecondary(host));
            styleHeader.addView(cnt);
            contentBox.addView(styleHeader, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 18, 4, 6));

            // 构建 3 列样式卡片（线性行布局，避免嵌套滚动）
            List<String> items = new ArrayList<>();
            if (prefs.hasCustomIcon(app.pkg)) items.add("local:" + prefs.customIconFile(app.pkg).getAbsolutePath());
            items.addAll(app.candidateSourceIds);

            LinearLayout gridCard = new LinearLayout(host);
            gridCard.setOrientation(LinearLayout.VERTICAL);
            gridCard.setBackground(Ui.cardBgDrawable(host));
            gridCard.setPadding(Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12));

            if (items.isEmpty()) {
                TextView empty = Ui.text(host, host.getString(R.string.variants_group_empty), 14, Ui.textSecondary(host));
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, Ui.dp(host, 24), 0, Ui.dp(host, 24));
                gridCard.addView(empty);
            } else {
                for (int i = 0; i < items.size(); i += 3) {
                    LinearLayout row = new LinearLayout(host);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    for (int j = 0; j < 3; j++) {
                        int idx = i + j;
                        if (idx >= items.size()) {
                            row.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
                            continue;
                        }
                        String ref = items.get(idx);
                        LinearLayout card = buildVariantCard(host, ref, app, cat);
                        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        cp.leftMargin = Ui.dp(host, j == 0 ? 0 : 5);
                        cp.rightMargin = Ui.dp(host, j == 2 ? 0 : 5);
                        cp.bottomMargin = Ui.dp(host, 10);
                        row.addView(card, cp);
                    }
                    gridCard.addView(row);
                }
            }
            contentBox.addView(gridCard);

            // 关联/本地操作分组
            Ui.Card actions = new Ui.Card(host);
            actions.nav(host.getString(R.string.variants_submit_title), host.getString(R.string.variants_submit_desc), null,
                    () -> host.pushPage(DetailPages.iconPicker(app.pkg, app.label)));
            actions.nav("从相册导入图标", "使用自己绘制的图片作为此应用图标（仅保存在本机）", null,
                    () -> host.pushPage(DetailPages.uploadPageFor(app.pkg, app.label)));
            if (!prefs.hasCustomIcon(app.pkg) || prefs.getChosenSourceId(app.pkg) != null) {
                // 若存在非默认选择，提供恢复图库默认
                if (prefs.getChosenSourceId(app.pkg) != null || prefs.hasCustomIcon(app.pkg)) {
                    actions.nav("恢复图库默认图标", "清除手动选择与自定义关联", null, () -> {
                        prefs.setChosenSourceId(app.pkg, null);
                        prefs.setHasCustomIcon(app.pkg, false);
                        Ui.toast(host, "已恢复图库默认图标");
                        renderContent();
                    });
                }
            }
            contentBox.addView(actions.root, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 18, 0, 0));

            // 求图/申请入口
            if (!cat.isAdaptedByCatalog(app.pkg, app.appKey)) {
                Ui.Card reqCard = new Ui.Card(host);
                boolean requested = prefs.hasRequested(app.pkg);
                reqCard.nav(requested ? host.getString(R.string.unadapted_action_requested) : host.getString(R.string.unadapted_action_request),
                        "当前支持人数：" + prefs.supportCount(app.pkg), null, () -> {
                            prefs.setRequested(app.pkg, !prefs.hasRequested(app.pkg));
                            renderContent();
                        });
                contentBox.addView(reqCard.root, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));
            }
        }

        private LinearLayout buildVariantCard(Context c, String ref, AppScanner.InstalledApp app, Catalog catalog) {
            boolean isLocal = ref.startsWith("local:");
            String sid = isLocal ? null : ref;
            String currentRef = catalog.effectiveIconRef(c, app.pkg, app.appKey);
            boolean selected = currentRef != null && currentRef.equals(ref);

            String primarySid = null;
            if (app.appKey != null && catalog.apps.get(app.appKey) != null) primarySid = catalog.apps.get(app.appKey).primary;

            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setBackground(Ui.rounded(Ui.cardBg(c), 10, selected ? Ui.RED : Ui.border(c), selected ? 2 : 1, c));
            card.setPadding(Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6), Ui.dp(c, 10));

            ImageView iv = new ImageView(c);
            card.addView(iv, new LinearLayout.LayoutParams(Ui.dp(c, 64), Ui.dp(c, 64)));
            IconLoader.get().bind(c, ref, iv, Ui.rect(Ui.trackBg(c), 12, c));

            TextView label = Ui.text(c, isLocal ? "本地自定义" : host.getString(R.string.variants_default_icon_name), 11.5f, Ui.textPrimary(c));
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            card.addView(label, Ui.lpM(c, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));

            String tagText = selected ? host.getString(R.string.variants_tag_applied)
                    : (primarySid != null && primarySid.equals(sid) ? host.getString(R.string.variants_tag_recommended) : "样式");
            TextView tag = Ui.text(c, tagText, 10.5f, selected ? Ui.RED : Ui.textSecondary(c));
            tag.setGravity(Gravity.CENTER);
            tag.setSingleLine(true);
            card.addView(tag, Ui.lpM(c, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 3, 0, 0));

            card.setClickable(true);
            card.setOnClickListener(v -> {
                Prefs p = Prefs.get(c);
                if (isLocal) {
                    p.setChosenSourceId(app.pkg, null);
                } else {
                    p.setChosenSourceId(app.pkg, sid);
                    Ui.toast(c, c.getString(R.string.icon_detail_toast_set_default));
                }
                renderContent();
            });
            return card;
        }

        @Override public void onShow() { renderContent(); }
    }

    // ---------------- 图标详情页 ----------------

    private static final class IconDetailPage extends Page {
        private final Catalog.IconItem item;
        private final String targetPkg;
        private LinearLayout contentBox;
        private TextView sizeValueText;
        private TextView defaultBtn;

        IconDetailPage(Catalog.IconItem item, String targetPkg) {
            this.item = item;
            this.targetPkg = targetPkg == null || targetPkg.isEmpty() ? item.appKey : targetPkg;
        }

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));
            root.addView(Ui.topBar(h, h.getString(R.string.icon_detail_title), h::popPage, null));

            ScrollView sv = new ScrollView(h);
            contentBox = new LinearLayout(h);
            contentBox.setOrientation(LinearLayout.VERTICAL);
            contentBox.setPadding(Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 24));
            sv.addView(contentBox);
            root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            renderContent();
            return root;
        }

        private void renderContent() {
            contentBox.removeAllViews();
            Catalog cat = Catalog.get();

            // Hero 大图卡片
            LinearLayout hero = new LinearLayout(host);
            hero.setOrientation(LinearLayout.VERTICAL);
            hero.setGravity(Gravity.CENTER_HORIZONTAL);
            hero.setBackground(Ui.cardBgDrawable(host));
            hero.setPadding(Ui.dp(host, 20), Ui.dp(host, 26), Ui.dp(host, 20), Ui.dp(host, 22));

            ImageView big = new ImageView(host);
            hero.addView(big, new LinearLayout.LayoutParams(Ui.dp(host, 196), Ui.dp(host, 196)));
            IconLoader.get().bind(host, item.sourceId, big, Ui.rect(Ui.trackBg(host), 24, host));

            TextView name = Ui.boldText(host, item.name, 21, Ui.textPrimary(host));
            name.setGravity(Gravity.CENTER);
            hero.addView(name, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 18, 0, 0));

            TextView idLine = Ui.text(host, item.sourceId, 12.5f, Ui.textSecondary(host));
            idLine.setGravity(Gravity.CENTER);
            hero.addView(idLine, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 5, 0, 0));

            LinearLayout badges = new LinearLayout(host);
            badges.setGravity(Gravity.CENTER);
            badges.addView(Ui.badge(host, host.getString(R.string.icon_detail_status_published), Ui.GREEN, Ui.GREEN_BG));
            badges.addView(Ui.badge(host, Catalog.categoryLabel(item.category), Ui.textSecondary(host), Ui.trackBg(host)),
                    Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0));
            hero.addView(badges, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));
            contentBox.addView(hero);

            // 按钮组：设为默认 / 保存高清原图
            LinearLayout btnRow = new LinearLayout(host);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            defaultBtn = Ui.button(host, isDefaultSet() ? host.getString(R.string.icon_detail_default_set) : host.getString(R.string.icon_detail_set_default), true, () -> {
                Prefs.get(host).setChosenSourceId(targetPkg, item.sourceId);
                Ui.toast(host, host.getString(R.string.icon_detail_toast_set_default));
                renderContent();
            });
            btnRow.addView(defaultBtn, new LinearLayout.LayoutParams(0, Ui.dp(host, 48), 1f));

            TextView saveBtn = Ui.button(host, host.getString(R.string.icon_detail_download_png), false, this::saveOriginalPng);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, Ui.dp(host, 48), 1f);
            sp.leftMargin = Ui.dp(host, 10);
            btnRow.addView(saveBtn, sp);
            contentBox.addView(btnRow, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 48), 0, 14, 0, 0));

            TextView pinBtn = Ui.button(host, "创建桌面快捷方式", false, () -> pinShortcutForItem());
            contentBox.addView(pinBtn, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 46), 0, 10, 0, 0));

            // 图标基础信息
            contentBox.addView(Ui.sectionHeader(host, host.getString(R.string.icon_detail_section_basic)),
                    Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 20, 0, 6));
            Ui.Card basic = new Ui.Card(host);
            basic.kv(host.getString(R.string.icon_detail_label_app), item.name);
            basic.kv(host.getString(R.string.icon_detail_label_name), item.name);
            basic.kv(host.getString(R.string.icon_detail_label_packages), targetPkg, () -> {
                Ui.copyText(host, targetPkg);
                Ui.toast(host, host.getString(R.string.icon_detail_toast_copied_id, targetPkg));
            });
            basic.kv(host.getString(R.string.icon_detail_category_label), Catalog.categoryLabel(item.category));
            View sizeRow = Ui.kvRow(host, host.getString(R.string.icon_detail_label_size), "读取中…", null);
            basic.add(sizeRow);
            sizeValueText = findRightText(sizeRow);
            basic.kv(host.getString(R.string.icon_detail_alpha_label), host.getString(R.string.icon_detail_alpha_default));
            basic.kv(host.getString(R.string.icon_detail_label_status), host.getString(R.string.icon_detail_status_published));
            basic.kv(host.getString(R.string.icon_detail_source_type_label), item.primaryOfApp ? "官方基准" : "社区 / 候选样式");
            contentBox.addView(basic.root, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 0));

            // 作者信息
            contentBox.addView(Ui.sectionHeader(host, host.getString(R.string.icon_detail_section_author)),
                    Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 20, 0, 6));
            Ui.Card author = new Ui.Card(host);
            author.kv(host.getString(R.string.icon_detail_label_creator),
                    item.primaryOfApp ? host.getString(R.string.icon_detail_creator_official) : host.getString(R.string.icon_detail_creator_community));
            author.kv(host.getString(R.string.icon_detail_resource_id), item.sourceId, () -> {
                Ui.copyText(host, item.sourceId);
                Ui.toast(host, host.getString(R.string.icon_detail_toast_copied_id, item.sourceId));
            });
            contentBox.addView(author.root, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 0));

            // 候选样式（同应用其他变体）
            List<String> variants = cat.candidateSourceIds(item.appKey, item.appKey);
            List<String> others = new ArrayList<>();
            for (String sid : variants) if (!sid.equals(item.sourceId)) others.add(sid);
            if (!others.isEmpty()) {
                contentBox.addView(Ui.sectionHeader(host, host.getString(R.string.icon_detail_section_variants)),
                        Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 20, 0, 6));
                LinearLayout vCard = new LinearLayout(host);
                vCard.setOrientation(LinearLayout.VERTICAL);
                vCard.setBackground(Ui.cardBgDrawable(host));
                vCard.setPadding(Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 4));
                for (int i = 0; i < others.size(); i += 4) {
                    LinearLayout row = new LinearLayout(host);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    for (int j = 0; j < 4; j++) {
                        int idx = i + j;
                        if (idx >= others.size()) {
                            row.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
                            continue;
                        }
                        final String sid = others.get(idx);
                        LinearLayout box = new LinearLayout(host);
                        box.setOrientation(LinearLayout.VERTICAL);
                        box.setGravity(Gravity.CENTER_HORIZONTAL);
                        box.setPadding(Ui.dp(host, 4), Ui.dp(host, 6), Ui.dp(host, 4), Ui.dp(host, 10));
                        ImageView iv = new ImageView(host);
                        box.addView(iv, new LinearLayout.LayoutParams(Ui.dp(host, 58), Ui.dp(host, 58)));
                        IconLoader.get().bind(host, sid, iv, Ui.rect(Ui.trackBg(host), 10, host));
                        TextView t = Ui.text(host, "样式 " + (idx + 2), 11, Ui.textSecondary(host));
                        t.setGravity(Gravity.CENTER);
                        box.addView(t, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 5, 0, 0));
                        box.setOnClickListener(v -> {
                            Catalog.IconItem target = cat.bySourceId.get(sid);
                            if (target != null) host.pushPage(DetailPages.iconDetail(target, targetPkg));
                        });
                        row.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    }
                    vCard.addView(row);
                }
                contentBox.addView(vCard);
            }

            // 后台测量真实尺寸
            new Thread(() -> {
                try {
                    byte[] png = IconLoader.get().getPngBytesBlocking(host, item.sourceId);
                    if (png != null && sizeValueText != null) {
                        BitmapFactory.Options opts = new BitmapFactory.Options();
                        opts.inJustDecodeBounds = true;
                        BitmapFactory.decodeByteArray(png, 0, png.length, opts);
                        final String txt = host.getString(R.string.icon_detail_size_px, opts.outWidth, opts.outHeight);
                        host.runOnUiThread(() -> { if (sizeValueText != null) sizeValueText.setText(txt); });
                    }
                } catch (Exception ignored) {}
            }).start();
        }

        private boolean isDefaultSet() {
            String chosen = Prefs.get(host).getChosenSourceId(targetPkg);
            if (chosen != null) return chosen.equals(item.sourceId);
            String ref = Catalog.get().effectiveIconRef(host, targetPkg, item.appKey);
            return item.sourceId.equals(ref);
        }

        private TextView findRightText(View row) {
            if (row instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) row;
                for (int i = g.getChildCount() - 1; i >= 0; i--) {
                    View c = g.getChildAt(i);
                    if (c instanceof TextView && !((TextView) c).getText().toString().equals("›")) return (TextView) c;
                }
            }
            return null;
        }

        private void pinShortcutForItem() {
            Ui.toast(host, host.getString(R.string.common_processing));
            new Thread(() -> {
                Bitmap bmp = ShortcutHelper.loadIconBitmapForRef(host, item.sourceId, targetPkg, null);
                String label = item.name;
                // 若目标应用已安装，用本机应用名
                try {
                    String l = host.getPackageManager().getApplicationLabel(host.getPackageManager().getApplicationInfo(targetPkg, 0)).toString();
                    label = l;
                } catch (Exception ignored) {}
                final String finalLabel = label;
                host.runOnUiThread(() -> ShortcutHelper.pinShortcut(host, targetPkg, finalLabel, bmp));
            }).start();
        }

        private void saveOriginalPng() {
            Ui.toast(host, "正在保存高清原图…");
            new Thread(() -> {
                try {
                    byte[] png = IconLoader.get().getPngBytesBlocking(host, item.sourceId);
                    if (png == null) throw new Exception("图片数据为空");
                    String fileName = item.sourceId + ".png";
                    String savedPath = null;
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                        cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SmartisanIcon");
                        Uri uri = host.getContentResolver().insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), cv);
                        if (uri != null) {
                            try (OutputStream os = host.getContentResolver().openOutputStream(uri)) {
                                if (os != null) os.write(png);
                            }
                            savedPath = "相册 Pictures/SmartisanIcon/" + fileName;
                        }
                    }
                    if (savedPath == null) {
                        File dir = host.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                        if (dir == null) dir = new File(host.getFilesDir(), "Pictures");
                        dir.mkdirs();
                        File out = new File(dir, fileName);
                        try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(png); }
                        savedPath = out.getAbsolutePath();
                    }
                    final String msg = "已保存：" + savedPath;
                    host.runOnUiThread(() -> Ui.toast(host, msg));
                } catch (Exception e) {
                    host.runOnUiThread(() -> Ui.toast(host, "保存失败：" + e.getMessage()));
                }
            }).start();
        }
    }

    // ---------------- 从图库选择图标关联 ----------------

    private static final class IconPickerPage extends Page {
        private final String targetPkg;
        private final String targetLabel;
        private final List<Catalog.IconItem> full = new ArrayList<>();
        private final List<Catalog.IconItem> shown = new ArrayList<>();
        private String query = "";
        private Adapter adapter;
        private TextView countText;
        private final Handler main = new Handler(Looper.getMainLooper());
        private final ExecutorService exec = Executors.newSingleThreadExecutor();
        private int seq = 0;

        IconPickerPage(String targetPkg, String targetLabel) {
            this.targetPkg = targetPkg; this.targetLabel = targetLabel;
        }

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));
            root.addView(Ui.topBar(h, "选择图标", h::popPage, null));

            TextView sub = Ui.text(h, h.getString(R.string.icon_detail_pick_subtitle, targetLabel, targetPkg), 12.5f, Ui.textSecondary(h));
            sub.setPadding(Ui.dp(h, 14), Ui.dp(h, 10), Ui.dp(h, 14), Ui.dp(h, 6));
            root.addView(sub);

            LinearLayout sw = new LinearLayout(h);
            sw.setPadding(Ui.dp(h, 12), 0, Ui.dp(h, 12), Ui.dp(h, 8));
            EditText et = Ui.searchInput(h, h.getString(R.string.apps_search_placeholder_gallery));
            et.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) { query = s.toString(); doSearch(); }
            });
            sw.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(h, 44)));
            root.addView(sw);

            countText = Ui.text(h, "", 12, Ui.textSecondary(h));
            countText.setPadding(Ui.dp(h, 14), 0, Ui.dp(h, 14), Ui.dp(h, 6));
            root.addView(countText);

            GridView gv = new GridView(h);
            gv.setNumColumns(4);
            gv.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
            gv.setHorizontalSpacing(Ui.dp(h, 8));
            gv.setVerticalSpacing(Ui.dp(h, 8));
            gv.setPadding(Ui.dp(h, 12), 0, Ui.dp(h, 12), Ui.dp(h, 12));
            gv.setClipToPadding(false);
            adapter = new Adapter(h, this);
            gv.setAdapter(adapter);
            gv.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
                @Override public void onScrollStateChanged(android.widget.AbsListView view, int scrollState) {}
                @Override public void onScroll(android.widget.AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                    if (totalItemCount > 0 && firstVisibleItem + visibleItemCount >= totalItemCount - 16 && shown.size() < full.size()) {
                        int end = Math.min(full.size(), shown.size() + 60);
                        shown.addAll(full.subList(shown.size(), end));
                        adapter.notifyDataSetChanged();
                    }
                }
            });
            gv.setOnItemClickListener((p, v, pos, id) -> {
                if (pos >= 0 && pos < shown.size()) confirmPick(shown.get(pos));
            });
            root.addView(gv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            doSearch();
            return root;
        }

        private void doSearch() {
            final int s = ++seq;
            final String q = query;
            exec.execute(() -> {
                List<Catalog.IconItem> res = Catalog.get().searchIcons(q, "all");
                if (s != seq) return;
                main.post(() -> {
                    full.clear(); full.addAll(res);
                    shown.clear();
                    shown.addAll(res.subList(0, Math.min(res.size(), 100)));
                    adapter.notifyDataSetChanged();
                    countText.setText("共 " + full.size() + " 枚图标（上下滑动加载更多）");
                });
            });
        }

        @Override public void onDestroyPage() {
            exec.shutdownNow();
        }

        private void confirmPick(Catalog.IconItem item) {
            new AlertDialog.Builder(host)
                    .setTitle("关联此图标")
                    .setMessage("将「" + item.name + "」的此样式设为「" + targetLabel + "」的图标？应用后会同时包含在导出的图标包中。")
                    .setNegativeButton(host.getString(R.string.common_cancel), null)
                    .setPositiveButton(host.getString(R.string.common_confirm), (d, w) -> {
                        Prefs.get(host).setChosenSourceId(targetPkg, item.sourceId);
                        Ui.toast(host, "已关联图标，可在「我的图标包」中生成导出");
                        host.popPage();
                    })
                    .show();
        }

        private static final class Adapter extends BaseAdapter {
            private final Context c;
            private final IconPickerPage owner;
            Adapter(Context c, IconPickerPage o) { this.c = c; this.owner = o; }
            @Override public int getCount() { return owner.shown.size(); }
            @Override public Object getItem(int position) { return owner.shown.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override public View getView(int position, View convertView, ViewGroup parent) {
                Catalog.IconItem item = owner.shown.get(position);
                LinearLayout box;
                ImageView iv;
                TextView name;
                if (convertView == null) {
                    box = new LinearLayout(c);
                    box.setOrientation(LinearLayout.VERTICAL);
                    box.setGravity(Gravity.CENTER_HORIZONTAL);
                    box.setBackground(Ui.cardBgDrawable(c));
                    box.setPadding(Ui.dp(c, 6), Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 8));
                    iv = new ImageView(c);
                    box.addView(iv, new LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 52)));
                    name = Ui.text(c, "", 10.5f, Ui.textPrimary(c));
                    name.setGravity(Gravity.CENTER);
                    name.setSingleLine(true);
                    name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    box.addView(name, Ui.lpM(c, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 5, 0, 0));
                    box.setTag(new Object[]{iv, name});
                } else {
                    box = (LinearLayout) convertView;
                    Object[] t = (Object[]) box.getTag();
                    iv = (ImageView) t[0]; name = (TextView) t[1];
                }
                name.setText(item.name);
                IconLoader.get().bind(c, item.sourceId, iv, Ui.rect(Ui.trackBg(c), 10, c));
                return box;
            }
        }
    }

    // ---------------- 未适配应用详情 ----------------

    private static final class UnadaptedDetailPage extends Page {
        private final AppScanner.InstalledApp app;
        private LinearLayout box;

        UnadaptedDetailPage(AppScanner.InstalledApp app) { this.app = app; }

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));
            root.addView(Ui.topBar(h, h.getString(R.string.unadapted_title), h::popPage, null));
            ScrollView sv = new ScrollView(h);
            box = new LinearLayout(h);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 24));
            sv.addView(box);
            root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            render();
            return root;
        }

        private void render() {
            box.removeAllViews();
            Prefs prefs = Prefs.get(host);
            String pkg = app.pkg;
            boolean adaptedNow = Catalog.get().effectiveIconRef(host, pkg, app.appKey) != null;

            // 顶部应用卡
            LinearLayout hero = new LinearLayout(host);
            hero.setOrientation(LinearLayout.HORIZONTAL);
            hero.setGravity(Gravity.CENTER_VERTICAL);
            hero.setBackground(Ui.cardBgDrawable(host));
            hero.setPadding(Ui.dp(host, 18), Ui.dp(host, 18), Ui.dp(host, 18), Ui.dp(host, 18));
            ImageView iv = new ImageView(host);
            Drawable orig = IconLoader.get().originalIcon(host, pkg);
            iv.setImageDrawable(orig);
            hero.addView(iv, new LinearLayout.LayoutParams(Ui.dp(host, 64), Ui.dp(host, 64)));

            LinearLayout info = new LinearLayout(host);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(Ui.boldText(host, app.label, 18, Ui.textPrimary(host)));
            TextView p = Ui.text(host, pkg, 12.5f, Ui.textSecondary(host));
            info.addView(p, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0));
            info.addView(Ui.badge(host, adaptedNow ? "已本地关联" : host.getString(R.string.unadapted_badge_unadapted),
                    adaptedNow ? Ui.GREEN : Ui.ORANGE, adaptedNow ? Ui.GREEN_BG : Ui.ORANGE_BG),
                    Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ip.leftMargin = Ui.dp(host, 14);
            hero.addView(info, ip);
            box.addView(hero);

            // 元数据卡
            Ui.Card meta = new Ui.Card(host);
            meta.kv(host.getString(R.string.unadapted_meta_name), app.label);
            meta.kv(host.getString(R.string.unadapted_meta_package), pkg);
            meta.kv(host.getString(R.string.unadapted_meta_activity), app.activityClass != null ? pkg + "/" + app.activityClass : "默认入口");
            meta.kv(host.getString(R.string.unadapted_meta_status), adaptedNow ? "已关联图标（本地）" : host.getString(R.string.unadapted_status_unlisted));
            meta.kv("支持人数", prefs.supportCount(pkg) + " 人" + (prefs.hasRequested(pkg) ? "（已申请）" : ""));
            box.addView(meta.root, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));

            // 操作按钮
            Ui.Card ops = new Ui.Card(host);
            ops.nav(host.getString(R.string.unadapted_action_link_existing), "从 5198 枚在线图标中挑选并立即应用到该应用", null,
                    () -> host.pushPage(DetailPages.iconPicker(pkg, app.label)));
            ops.nav("从相册上传图标", "用相册里的图片为该应用绘制或指定图标", null,
                    () -> host.pushPage(DetailPages.uploadPageFor(pkg, app.label)));

            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView supBtn = Ui.button(host, prefs.hasSupported(pkg) ? "已支持" : host.getString(R.string.unadapted_action_support), false, () -> {
                prefs.toggleSupport(pkg);
                if (prefs.hasSupported(pkg)) prefs.setRequested(pkg, true);
                render();
            });
            row.addView(supBtn, new LinearLayout.LayoutParams(0, Ui.dp(host, 46), 1f));
            TextView reqBtn = Ui.button(host, prefs.hasRequested(pkg) ? host.getString(R.string.unadapted_action_requested) : host.getString(R.string.unadapted_action_request), true, () -> {
                prefs.setRequested(pkg, !prefs.hasRequested(pkg));
                Ui.toast(host, prefs.hasRequested(pkg) ? "已记录适配申请（本地）" : "已取消申请");
                render();
            });
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, Ui.dp(host, 46), 1f);
            rp.leftMargin = Ui.dp(host, 10);
            row.addView(reqBtn, rp);

            LinearLayout btnCard = new LinearLayout(host);
            btnCard.setOrientation(LinearLayout.VERTICAL);
            btnCard.setBackground(Ui.cardBgDrawable(host));
            btnCard.setPadding(Ui.dp(host, 14), Ui.dp(host, 14), Ui.dp(host, 14), Ui.dp(host, 14));
            btnCard.addView(row);
            box.addView(btnCard, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));

            // 说明卡
            Ui.Card guide = new Ui.Card(host);
            guide.root.addView(makeGuideContent());
            box.addView(guide.root, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 20, 0, 0));
        }

        private View makeGuideContent() {
            LinearLayout v = new LinearLayout(host);
            v.setOrientation(LinearLayout.VERTICAL);
            v.setPadding(Ui.dp(host, 16), Ui.dp(host, 14), Ui.dp(host, 16), Ui.dp(host, 14));
            v.addView(Ui.boldText(host, host.getString(R.string.unadapted_guide_title), 14.5f, Ui.textPrimary(host)));
            TextView body = Ui.text(host, host.getString(R.string.unadapted_guide_body), 13, Ui.textSecondary(host));
            body.setLineSpacing(Ui.dp(host, 4), 1f);
            v.addView(body, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
            return v;
        }

        @Override public void onShow() { render(); }
    }

    // ---------------- 适配申请管理页 ----------------

    private static final class RequestsPage extends Page {
        private ListView listView;
        private LinearLayout topBox;

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));
            root.addView(Ui.topBar(h, h.getString(R.string.mine_row_requests_title), h::popPage, null));

            topBox = new LinearLayout(h);
            topBox.setOrientation(LinearLayout.VERTICAL);
            root.addView(topBox);

            listView = new ListView(h);
            listView.setDivider(null);
            listView.setDividerHeight(0);
            root.addView(listView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            refresh();
            return root;
        }

        private void refresh() {
            if (host == null) return;
            final Prefs prefs = Prefs.get(host);
            topBox.removeAllViews();

            LinearLayout summary = new LinearLayout(host);
            summary.setPadding(Ui.dp(host, 16), Ui.dp(host, 12), Ui.dp(host, 16), Ui.dp(host, 8));
            summary.addView(Ui.text(host, "本机未收录应用的适配进度与求图申请（保存在本机，无需登录）", 13, Ui.textSecondary(host)));
            topBox.addView(summary);

            new Thread(() -> {
                List<AppScanner.InstalledApp> all = AppScanner.loadInstalledApps(host);
                final List<AppScanner.InstalledApp> un = new ArrayList<>();
                for (AppScanner.InstalledApp a : all) if (!Catalog.get().isAdaptedByCatalog(a.pkg, a.appKey)) un.add(a);
                host.runOnUiThread(() -> {
                    listView.setAdapter(new BaseAdapter() {
                        @Override public int getCount() { return un.size(); }
                        @Override public Object getItem(int position) { return un.get(position); }
                        @Override public long getItemId(int position) { return position; }

                        @Override public View getView(int position, View convertView, ViewGroup parent) {
                            AppScanner.InstalledApp a = un.get(position);
                            LinearLayout wrap = new LinearLayout(host);
                            wrap.setPadding(Ui.dp(host, 12), Ui.dp(host, 4), Ui.dp(host, 12), Ui.dp(host, 4));
                            LinearLayout row = new LinearLayout(host);
                            row.setGravity(Gravity.CENTER_VERTICAL);
                            row.setBackground(Ui.cardBgDrawable(host));
                            row.setPadding(Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 10));

                            ImageView iv = new ImageView(host);
                            iv.setImageDrawable(IconLoader.get().originalIcon(host, a.pkg));
                            row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(host, 44), Ui.dp(host, 44)));

                            LinearLayout mid = new LinearLayout(host);
                            mid.setOrientation(LinearLayout.VERTICAL);
                            mid.addView(Ui.text(host, a.label, 15, Ui.textPrimary(host)));
                            String status = prefs.getChosenSourceId(a.pkg) != null || prefs.hasCustomIcon(a.pkg) ? "已本地关联图标"
                                    : (prefs.hasRequested(a.pkg) ? "已申请适配（本地）" : "未申请");
                            mid.addView(Ui.text(host, status + " · " + prefs.supportCount(a.pkg) + " 人支持", 12, Ui.textSecondary(host)),
                                    Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 3, 0, 0));
                            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                            mp.leftMargin = Ui.dp(host, 12);
                            row.addView(mid, mp);

                            TextView btn = Ui.text(host, prefs.hasRequested(a.pkg) ? "已申请" : "请求适配", 12.5f,
                                    prefs.hasRequested(a.pkg) ? Ui.textSecondary(host) : Ui.RED);
                            btn.setGravity(Gravity.CENTER);
                            btn.setPadding(Ui.dp(host, 10), Ui.dp(host, 6), Ui.dp(host, 10), Ui.dp(host, 6));
                            btn.setBackground(Ui.rounded(prefs.hasRequested(a.pkg) ? Ui.trackBg(host) : Ui.RED_LIGHT_BG, 14, Ui.border(host), 1, host));
                            btn.setOnClickListener(v -> {
                                prefs.setRequested(a.pkg, !prefs.hasRequested(a.pkg));
                                refresh();
                            });
                            row.addView(btn);
                            wrap.addView(row);
                            return wrap;
                        }
                    });
                    listView.setOnItemClickListener((p, v, pos, id) -> host.pushPage(DetailPages.unadaptedDetail(un.get(pos))));
                });
            }).start();
        }

        @Override public void onShow() { refresh(); }
    }

    // ---------------- 我的投稿（本机图标记录） ----------------

    private static final class WorksPage extends Page {
        private LinearLayout box;

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));
            root.addView(Ui.topBar(h, h.getString(R.string.mine_row_works_title), h::popPage, null));
            ScrollView sv = new ScrollView(h);
            box = new LinearLayout(h);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 24));
            sv.addView(box);
            root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            render();
            return root;
        }

        private void render() {
            box.removeAllViews();
            Prefs prefs = Prefs.get(host);
            Catalog cat = Catalog.get();
            List<String> customPkgs = new ArrayList<>();
            List<String> chosenPkgs = new ArrayList<>();
            for (String k : prefs.raw().getAll().keySet()) {
                if (k.startsWith("cicon_t_")) {
                    String pkg = k.substring(7);
                    if (prefs.hasCustomIcon(pkg)) customPkgs.add(pkg);
                } else if (k.startsWith("sel_")) {
                    String pkg = k.substring(4);
                    if (prefs.getChosenSourceId(pkg) != null && prefs.raw().contains("sel_" + pkg)) {
                        // 去重：只在没有自定义图优先且确有值时显示
                        chosenPkgs.add(pkg);
                    }
                }
            }
            Collections.sort(customPkgs, (a, b) -> Long.compare(prefs.customIconTime(b), prefs.customIconTime(a)));
            Collections.sort(chosenPkgs);

            Ui.Card summary = new Ui.Card(host);
            summary.kv("已导入本地图标", customPkgs.size() + " 款");
            summary.kv("手动指定图库样式", chosenPkgs.size() + " 款");
            box.addView(summary.root);

            if (customPkgs.isEmpty() && chosenPkgs.isEmpty()) {
                LinearLayout emptyCard = new LinearLayout(host);
                emptyCard.setOrientation(LinearLayout.VERTICAL);
                emptyCard.setGravity(Gravity.CENTER);
                emptyCard.setBackground(Ui.cardBgDrawable(host));
                emptyCard.setPadding(Ui.dp(host, 24), Ui.dp(host, 36), Ui.dp(host, 24), Ui.dp(host, 32));
                emptyCard.addView(Ui.boldText(host, "暂无本机自定义记录", 16, Ui.textPrimary(host)));
                TextView tip = Ui.text(host, "你可以从相册上传图标，或从图库挑选图标关联到本机应用，全部立即生效并自动加入图标包。", 13, Ui.textSecondary(host));
                tip.setGravity(Gravity.CENTER);
                tip.setLineSpacing(Ui.dp(host, 4), 1f);
                emptyCard.addView(tip, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
                TextView up = Ui.button(host, host.getString(R.string.upload_title), true, () -> host.pushPage(DetailPages.uploadPage()));
                emptyCard.addView(up, Ui.lpM(host, Ui.dp(host, 200), Ui.dp(host, 46), 0, 20, 0, 0));
                TextView pick = Ui.button(host, host.getString(R.string.variants_submit_title), false, () -> host.openAppsSubTab(1));
                emptyCard.addView(pick, Ui.lpM(host, Ui.dp(host, 200), Ui.dp(host, 46), 0, 10, 0, 0));
                box.addView(emptyCard, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));
                return;
            }

            for (String pkg : customPkgs) box.addView(recordCard(pkg, true), Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));
            for (String pkg : chosenPkgs) box.addView(recordCard(pkg, false), Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
        }

        private View recordCard(String pkg, boolean isCustom) {
            Prefs prefs = Prefs.get(host);
            Catalog cat = Catalog.get();
            String appName = pkg;
            try { appName = host.getPackageManager().getApplicationLabel(host.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
            catch (Exception e) { if (cat.apps.get(pkg) != null) appName = cat.apps.get(pkg).name; }

            LinearLayout card = new LinearLayout(host);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(Ui.cardBgDrawable(host));
            card.setPadding(Ui.dp(host, 14), Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12));

            ImageView iv = new ImageView(host);
            String ref = isCustom ? "local:" + prefs.customIconFile(pkg).getAbsolutePath() : prefs.getChosenSourceId(pkg);
            IconLoader.get().bind(host, ref, iv, Ui.rect(Ui.trackBg(host), 10, host));
            card.addView(iv, new LinearLayout.LayoutParams(Ui.dp(host, 50), Ui.dp(host, 50)));

            LinearLayout mid = new LinearLayout(host);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.addView(Ui.text(host, appName, 15, Ui.textPrimary(host)));
            mid.addView(Ui.text(host, pkg, 11.5f, Ui.textSecondary(host)),
                    Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 2, 0, 0));
            mid.addView(Ui.badge(host, isCustom ? "本地自定义 · 已生效" : "已选图库样式 · 已生效", Ui.GREEN, Ui.GREEN_BG),
                    Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 5, 0, 0));
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mp.leftMargin = Ui.dp(host, 12);
            card.addView(mid, mp);

            TextView del = Ui.text(host, "移除", 12.5f, Ui.RED);
            del.setPadding(Ui.dp(host, 10), Ui.dp(host, 6), Ui.dp(host, 6), Ui.dp(host, 6));
            del.setOnClickListener(v -> {
                prefs.setChosenSourceId(pkg, null);
                prefs.setHasCustomIcon(pkg, false);
                Ui.toast(host, "已移除该自定义记录");
                render();
            });
            card.addView(del);
            return card;
        }

        @Override public void onShow() { render(); }
    }
}
