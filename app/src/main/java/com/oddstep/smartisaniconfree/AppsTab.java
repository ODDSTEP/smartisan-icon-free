package com.oddstep.smartisaniconfree;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** 底部第 1 个 Tab「应用」：手机应用 / 在线图标库 两个子标签。 */
public class AppsTab extends Page {
    private int subTabIdx = 0; // 0 手机应用，1 在线图标库
    private final boolean[] subChecked = {true, false};

    private LinearLayout root;
    private FrameLayout bodyContainer;
    private View installedPanel, galleryPanel;

    // 手机应用
    private final List<AppScanner.InstalledApp> installedAll = new ArrayList<>();
    private final List<AppScanner.InstalledApp> installedShown = new ArrayList<>();
    private String installedQuery = "";
    private int installedFilter = 0; // 0 全部，1 已适配，2 未适配
    private InstalledAdapter installedAdapter;
    private LinearLayout installedChipContainer;
    private TextView installedCountText;

    // 在线图标库
    private final List<Catalog.IconItem> galleryFull = new ArrayList<>();
    private String galleryQuery = "";
    private String galleryCategory = "all";
    private GalleryAdapter galleryAdapter;
    private TextView galleryTitleText;
    private TextView categoryDropdownText;
    private TextView galleryStateText;
    private View galleryLoadingBox;
    private GridView galleryGrid;
    private TextView galleryTopBtn;

    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final ExecutorService searchExec = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger searchSeq = new AtomicInteger(0);
    private final AtomicInteger instSeq = new AtomicInteger(0);
    private boolean installedDirty = true;

    public void selectSubTab(int idx) {
        subTabIdx = idx;
        subChecked[0] = (idx == 0);
        subChecked[1] = (idx == 1);
        updateSubTabPanels();
    }

    @Override
    protected View build(MainActivity host) {
        root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.pageBg(host));

        // 顶栏：应用 + 右侧搜索图标
        ImageView searchIv = new ImageView(host);
        searchIv.setImageResource(R.drawable.ic_search);
        searchIv.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 12), 0);
        searchIv.setOnClickListener(v -> toggleSearchFocus());
        root.addView(Ui.topBar(host, host.getString(R.string.apps_title), null, searchIv));

        // 子标签胶囊轨道
        LinearLayout pillWrap = new LinearLayout(host);
        pillWrap.setPadding(Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 6));
        LinearLayout track = Ui.pillTabs(host,
                new String[]{host.getString(R.string.apps_subtab_installed), host.getString(R.string.apps_subtab_gallery)},
                subChecked, this::updateSubTabPanels);
        pillWrap.addView(track, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(pillWrap);

        bodyContainer = new FrameLayout(host);
        root.addView(bodyContainer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        installedPanel = buildInstalledPanel(host);
        galleryPanel = buildGalleryPanel(host);
        bodyContainer.addView(installedPanel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bodyContainer.addView(galleryPanel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        updateSubTabPanels();
        loadInstalledAppsAsync();
        ensureGalleryData();

        // 目录就绪回调
        Catalog.get().ensureLoaded(host, new Catalog.Callback() {
            @Override public void onReady(Catalog catalog) { refreshGalleryList(true); }
            @Override public void onError(String message) { showGalleryError(message); }
        });
        return root;
    }

    private LinearLayout searchBar(Context c, String hint, String initial, final String tag) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 6));

        final EditText input = Ui.searchInput(c, hint);
        input.setTag(tag);
        input.setText(initial);
        box.addView(input, new LinearLayout.LayoutParams(0, Ui.dp(c, 44), 1f));

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s.toString();
                if ("installed".equals(tag)) {
                    installedQuery = q;
                    refreshInstalledFilterDebounced();
                } else {
                    galleryQuery = q;
                    refreshGalleryList(false);
                }
            }
        });
        return box;
    }

    private LinearLayout installedSearchBarRef;
    private LinearLayout gallerySearchBarRef;

    private View buildInstalledPanel(MainActivity host) {
        LinearLayout p = new LinearLayout(host);
        p.setOrientation(LinearLayout.VERTICAL);

        installedSearchBarRef = searchBar(host, host.getString(R.string.apps_search_placeholder_installed), installedQuery, "installed");
        p.addView(installedSearchBarRef);

        // 筛选胶囊：全部 / 已适配 / 未适配 + 右侧数量
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 12), Ui.dp(host, 8));

        installedChipContainer = new LinearLayout(host);
        installedChipContainer.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(installedChipContainer, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        installedCountText = Ui.text(host, "", 12.5f, Ui.textSecondary(host));
        row.addView(installedCountText);
        p.addView(row);
        renderInstalledChips(host);

        ListView lv = new ListView(host);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        lv.setBackgroundColor(Ui.pageBg(host));
        lv.setPadding(0, Ui.dp(host, 2), 0, Ui.dp(host, 12));
        lv.setClipToPadding(false);
        installedAdapter = new InstalledAdapter(host, installedShown);
        lv.setAdapter(installedAdapter);
        lv.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < installedShown.size()) {
                AppScanner.InstalledApp app = installedShown.get(position);
                host.pushPage(DetailPages.appDetail(app));
            }
        });
        lv.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < installedShown.size()) {
                showInstalledItemMenu(host, installedShown.get(position));
                return true;
            }
            return false;
        });
        p.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return p;
    }

    private void renderInstalledChips(Context c) {
        if (installedChipContainer == null) return;
        installedChipContainer.removeAllViews();
        String[] names = {"全部", "已适配", "未适配"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.chip(c, names[i], installedFilter == i, () -> {
                installedFilter = idx;
                renderInstalledChips(c);
                refreshInstalledFilter();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Ui.dp(c, 8);
            installedChipContainer.addView(chip, lp);
        }
    }

    private void showInstalledItemMenu(MainActivity host, AppScanner.InstalledApp app) {
        String[] items = {"打开应用", "创建桌面快捷方式", "选择图标 / 详情", "从图库选择已有图标关联"};
        new AlertDialog.Builder(host)
                .setTitle(app.label)
                .setItems(items, (d, which) -> {
                    if (which == 0) ShortcutHelper.launchPackage(host, app.pkg);
                    else if (which == 1) pinShortcutForApp(host, app);
                    else if (which == 2) host.pushPage(DetailPages.appDetail(app));
                    else if (which == 3) host.pushPage(DetailPages.iconPicker(app.pkg, app.label));
                })
                .show();
    }

    public static void pinShortcutForApp(MainActivity host, AppScanner.InstalledApp app) {
        Ui.toast(host, host.getString(R.string.common_processing));
        AppScanner.InstalledApp copy = app;
        new Thread(() -> {
            String ref = Catalog.get().effectiveIconRef(host, copy.pkg, copy.appKey);
            android.graphics.Bitmap bmp = ShortcutHelper.loadIconBitmapForRef(host, ref, copy.pkg,
                    IconLoader.get().originalIcon(host, copy.pkg));
            host.runOnUiThread(() -> ShortcutHelper.pinShortcut(host, copy.pkg, copy.label, bmp));
        }).start();
    }

    private void loadInstalledAppsAsync() {
        final int seq = instSeq.incrementAndGet();
        bg.execute(() -> {
            final List<AppScanner.InstalledApp> list = AppScanner.loadInstalledApps(host);
            if (seq != instSeq.get() || host == null) return;
            main.post(() -> {
                installedAll.clear();
                installedAll.addAll(list);
                installedDirty = false;
                refreshInstalledFilter();
            });
        });
    }

    private final Runnable installedFilterRunnable = this::refreshInstalledFilter;
    private void refreshInstalledFilterDebounced() {
        main.removeCallbacks(installedFilterRunnable);
        main.postDelayed(installedFilterRunnable, 200);
    }

    private void refreshInstalledFilter() {
        if (host == null) return;
        final String q = installedQuery.trim().toLowerCase(Locale.US);
        final int filter = installedFilter;
        final List<AppScanner.InstalledApp> snapshot = new ArrayList<>(installedAll);
        searchExec.execute(() -> {
            List<AppScanner.InstalledApp> res = new ArrayList<>();
            for (AppScanner.InstalledApp a : snapshot) {
                if (filter == 1 && !a.adapted) continue;
                if (filter == 2 && a.adapted) continue;
                if (!q.isEmpty()) {
                    String hay = (a.label + " " + a.pkg).toLowerCase(Locale.US);
                    // 同时利用目录里的拼音关键词搜索本机应用
                    Catalog.IconItem item = a.appKey != null ? Catalog.get().bySourceId.get(
                            Catalog.get().apps.get(a.appKey) != null ? Catalog.get().apps.get(a.appKey).primary : "") : null;
                    if (!hay.contains(q) && (item == null || !item.termsLower.contains(q))) continue;
                }
                res.add(a);
            }
            main.post(() -> {
                if (host == null) return;
                installedShown.clear();
                installedShown.addAll(res);
                if (installedAdapter != null) installedAdapter.notifyDataSetChanged();
                if (installedCountText != null) {
                    installedCountText.setText("共 " + installedShown.size() + " 个应用");
                }
            });
        });
    }

    private static final class InstalledAdapter extends BaseAdapter {
        private final Context c;
        private final List<AppScanner.InstalledApp> currentList;

        InstalledAdapter(Context c, List<AppScanner.InstalledApp> data) {
            this.c = c; this.currentList = data;
        }

        @Override public int getCount() { return currentList.size(); }
        @Override public Object getItem(int position) { return currentList.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            AppScanner.InstalledApp app = currentList.get(position);
            LinearLayout wrap;
            TextView nameTv, subTv;
            ImageView icon;
            TextView badge;

            if (convertView == null) {
                wrap = new LinearLayout(c);
                wrap.setOrientation(LinearLayout.VERTICAL);
                wrap.setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 4));

                LinearLayout card = new LinearLayout(c);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackground(Ui.cardBgDrawable(c));
                card.setPadding(Ui.dp(c, 14), Ui.dp(c, 11), Ui.dp(c, 14), Ui.dp(c, 11));

                icon = new ImageView(c);
                card.addView(icon, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));

                LinearLayout mid = new LinearLayout(c);
                mid.setOrientation(LinearLayout.VERTICAL);
                nameTv = Ui.text(c, "", 16, Ui.textPrimary(c));
                nameTv.setSingleLine(true);
                nameTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                subTv = Ui.text(c, "", 12, Ui.textSecondary(c));
                subTv.setSingleLine(true);
                subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                mid.addView(nameTv);
                mid.addView(subTv, Ui.lpM(c, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 3, 0, 0));
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                mp.leftMargin = Ui.dp(c, 12);
                card.addView(mid, mp);

                LinearLayout right = new LinearLayout(c);
                right.setOrientation(LinearLayout.HORIZONTAL);
                right.setGravity(Gravity.CENTER_VERTICAL);
                badge = Ui.text(c, "", 11.5f, Ui.GREEN);
                badge.setGravity(Gravity.CENTER);
                right.addView(badge);
                TextView chev = Ui.text(c, "›", 20, Ui.textHint(c));
                right.addView(chev, Ui.lpM(c, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6, 0, 0, 0));
                card.addView(right);

                wrap.addView(card);
                wrap.setTag(new Object[]{icon, nameTv, subTv, badge});
            } else {
                wrap = (LinearLayout) convertView;
                Object[] tags = (Object[]) wrap.getTag();
                icon = (ImageView) tags[0];
                nameTv = (TextView) tags[1];
                subTv = (TextView) tags[2];
                badge = (TextView) tags[3];
            }

            nameTv.setText(app.label);
            subTv.setText(app.pkg + (app.candidateSourceIds.size() > 0 ? "  ·  " + app.candidateSourceIds.size() + " 款样式" : ""));
            if (app.adapted) {
                badge.setText("已适配");
                badge.setTextColor(Ui.GREEN);
                badge.setBackground(Ui.rect(Ui.GREEN_BG, 6, c));
            } else {
                badge.setText("未适配");
                badge.setTextColor(Ui.textSecondary(c));
                badge.setBackground(Ui.rect(Ui.trackBg(c), 6, c));
            }
            Drawable orig = IconLoader.get().originalIcon(c, app.pkg);
            if (app.effectiveRef != null) {
                IconLoader.get().bind(c, app.effectiveRef, icon, orig);
            } else {
                icon.setTag("orig:" + app.pkg);
                icon.setImageDrawable(orig);
            }
            return wrap;
        }
    }

    // ---- 在线图标库 ----

    private View buildGalleryPanel(MainActivity host) {
        LinearLayout p = new LinearLayout(host);
        p.setOrientation(LinearLayout.VERTICAL);

        // 搜索 + 刷新
        LinearLayout searchRow = new LinearLayout(host);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout sb = searchBar(host, host.getString(R.string.apps_search_placeholder_gallery), galleryQuery, "gallery");
        // searchBar 自带左右 padding，这里去掉右侧多余空隙
        sb.setPadding(Ui.dp(host, 12), Ui.dp(host, 4), Ui.dp(host, 4), Ui.dp(host, 4));
        gallerySearchBarRef = sb;
        searchRow.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView refreshBtn = Ui.text(host, host.getString(R.string.gallery_refresh), 14, Ui.RED);
        refreshBtn.setGravity(Gravity.CENTER);
        refreshBtn.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 14), 0);
        refreshBtn.setClickable(true);
        refreshBtn.setOnClickListener(v -> refreshCatalogFromNetwork(refreshBtn));
        searchRow.addView(refreshBtn);
        p.addView(searchRow);

        // 分类下拉 + 标题计数
        LinearLayout titleRow = new LinearLayout(host);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(Ui.dp(host, 14), Ui.dp(host, 2), Ui.dp(host, 14), Ui.dp(host, 8));

        categoryDropdownText = Ui.text(host, host.getString(R.string.gallery_category_all_dropdown), 14, Ui.textPrimary(host));
        categoryDropdownText.setGravity(Gravity.CENTER_VERTICAL);
        categoryDropdownText.setPadding(Ui.dp(host, 10), Ui.dp(host, 6), Ui.dp(host, 10), Ui.dp(host, 6));
        categoryDropdownText.setBackground(Ui.rounded(Ui.cardBg(host), 8, Ui.border(host), 1, host));
        categoryDropdownText.setOnClickListener(v -> showCategoryMenu(host));
        titleRow.addView(categoryDropdownText);

        galleryTitleText = Ui.text(host, host.getString(R.string.gallery_title_all), 13, Ui.textSecondary(host));
        galleryTitleText.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = Ui.dp(host, 10);
        titleRow.addView(galleryTitleText, tp);
        p.addView(titleRow);

        // Grid + 状态遮罩 + 顶部按钮
        FrameLayout gridWrap = new FrameLayout(host);
        p.addView(gridWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        galleryGrid = new GridView(host);
        galleryGrid.setNumColumns(3);
        galleryGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        galleryGrid.setHorizontalSpacing(Ui.dp(host, 9));
        galleryGrid.setVerticalSpacing(Ui.dp(host, 9));
        galleryGrid.setPadding(Ui.dp(host, 12), Ui.dp(host, 2), Ui.dp(host, 12), Ui.dp(host, 12));
        galleryGrid.setClipToPadding(false);
        galleryAdapter = new GalleryAdapter(host, galleryFull);
        galleryGrid.setAdapter(galleryAdapter);
        galleryGrid.setOnItemClickListener((parent, view, position, id) -> {
            Catalog.IconItem item = galleryAdapter.getItemAt(position);
            if (item != null) host.pushPage(DetailPages.iconDetail(item));
        });
        galleryGrid.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int scrollState) {}
            @Override public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                if (totalItemCount > 0 && firstVisibleItem + visibleItemCount >= totalItemCount - 12) {
                    galleryAdapter.appendMore(60);
                }
                if (galleryTopBtn != null) {
                    galleryTopBtn.setVisibility(firstVisibleItem > 18 ? View.VISIBLE : View.GONE);
                }
            }
        });
        gridWrap.addView(galleryGrid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        galleryLoadingBox = new LinearLayout(host);
        ((LinearLayout) galleryLoadingBox).setOrientation(LinearLayout.VERTICAL);
        ((LinearLayout) galleryLoadingBox).setGravity(Gravity.CENTER);
        ((LinearLayout) galleryLoadingBox).setBackgroundColor(Ui.pageBg(host));
        galleryStateText = Ui.text(host, host.getString(R.string.gallery_catalog_loading), 14, Ui.textSecondary(host));
        galleryStateText.setGravity(Gravity.CENTER);
        ((LinearLayout) galleryLoadingBox).addView(galleryStateText);
        TextView retry = Ui.button(host, host.getString(R.string.common_retry), true, () -> {
            galleryStateText.setText(host.getString(R.string.gallery_catalog_loading));
            ensureGalleryData();
        });
        ((LinearLayout) galleryLoadingBox).addView(retry, Ui.lpM(host, Ui.dp(host, 120), Ui.dp(host, 44), 0, 16, 0, 0));
        gridWrap.addView(galleryLoadingBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        galleryTopBtn = Ui.text(host, host.getString(R.string.gallery_top_button), 12.5f, Ui.textPrimary(host));
        galleryTopBtn.setGravity(Gravity.CENTER);
        galleryTopBtn.setPadding(Ui.dp(host, 12), Ui.dp(host, 8), Ui.dp(host, 12), Ui.dp(host, 8));
        galleryTopBtn.setBackground(Ui.rounded(Ui.cardBg(host), 18, Ui.border(host), 1, host));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.RIGHT | Gravity.BOTTOM);
        bp.rightMargin = Ui.dp(host, 20);
        bp.bottomMargin = Ui.dp(host, 24);
        gridWrap.addView(galleryTopBtn, bp);
        galleryTopBtn.setVisibility(View.GONE);
        galleryTopBtn.setOnClickListener(v -> galleryGrid.smoothScrollToPositionFromTop(0, 0, 300));

        return p;
    }

    private void showCategoryMenu(MainActivity host) {
        PopupMenu pm = new PopupMenu(host, categoryDropdownText);
        for (int i = 0; i < Catalog.CATEGORY_CODES.length; i++) {
            pm.getMenu().add(0, i, i, Catalog.categoryDisplay(Catalog.CATEGORY_CODES[i]));
        }
        pm.setOnMenuItemClickListener(item -> {
            galleryCategory = Catalog.CATEGORY_CODES[item.getItemId()];
            categoryDropdownText.setText(Catalog.categoryDisplay(galleryCategory) + " ▾");
            refreshGalleryList(true);
            return true;
        });
        pm.show();
    }

    private void ensureGalleryData() {
        if (Catalog.get().loaded) {
            if (galleryLoadingBox != null) galleryLoadingBox.setVisibility(View.GONE);
            refreshGalleryList(true);
        } else {
            if (galleryLoadingBox != null) galleryLoadingBox.setVisibility(View.VISIBLE);
        }
    }

    private void refreshCatalogFromNetwork(final TextView btn) {
        if (host == null) return;
        btn.setText(host.getString(R.string.gallery_updating));
        btn.setEnabled(false);
        Catalog.get().refreshFromNetwork(host, new Catalog.Callback() {
            @Override public void onReady(Catalog catalog) {
                btn.setText(host.getString(R.string.gallery_refresh));
                btn.setEnabled(true);
                refreshGalleryList(true);
                Ui.toast(host, "图标目录已更新：" + catalog.totalIconCount + " 枚");
            }
            @Override public void onError(String message) {
                btn.setText(host.getString(R.string.gallery_refresh));
                btn.setEnabled(true);
                Ui.toast(host, "更新失败：" + message);
            }
        });
    }

    private void showGalleryError(String msg) {
        if (host == null || galleryStateText == null) return;
        galleryLoadingBox.setVisibility(View.VISIBLE);
        galleryStateText.setText("目录加载失败：" + msg + "\n请检查网络后重试");
    }

    private final Runnable gallerySearchRunnable = this::performGallerySearch;

    private void refreshGalleryList(boolean immediate) {
        if (host == null) return;
        if (!Catalog.get().loaded) {
            if (galleryLoadingBox != null) galleryLoadingBox.setVisibility(View.VISIBLE);
            Catalog.get().ensureLoaded(host, new Catalog.Callback() {
                @Override public void onReady(Catalog catalog) {
                    if (galleryLoadingBox != null) galleryLoadingBox.setVisibility(View.GONE);
                    refreshGalleryList(true);
                }
                @Override public void onError(String message) { showGalleryError(message); }
            });
            return;
        }
        main.removeCallbacks(gallerySearchRunnable);
        if (immediate) performGallerySearch();
        else main.postDelayed(gallerySearchRunnable, 200);
    }

    private void performGallerySearch() {
        final int seq = searchSeq.incrementAndGet();
        final String q = galleryQuery;
        final String cat = galleryCategory;
        final Catalog catalog = Catalog.get();
        bg.execute(() -> {
            List<Catalog.IconItem> list = catalog.searchIcons(q, cat);
            if (seq != searchSeq.get() || host == null) return;
            main.post(() -> {
                if (seq != searchSeq.get() || host == null) return;
                galleryFull.clear();
                galleryFull.addAll(list);
                galleryAdapter.resetAndNotify();
                if (galleryLoadingBox != null) galleryLoadingBox.setVisibility(galleryFull.isEmpty() ? View.VISIBLE : View.GONE);
                if (galleryFull.isEmpty() && galleryStateText != null) {
                    galleryStateText.setText(host.getString(R.string.gallery_empty));
                }
                if (galleryTitleText != null) {
                    String titleName = "all".equals(galleryCategory) ? host.getString(R.string.gallery_title_all) : Catalog.categoryLabel(galleryCategory);
                    if (!galleryQuery.trim().isEmpty()) titleName = "搜索结果";
                    galleryTitleText.setText(host.getString(R.string.gallery_title_with_count, titleName, galleryFull.size()));
                }
            });
        });
    }

    private static final class GalleryAdapter extends BaseAdapter {
        private final Context c;
        private final List<Catalog.IconItem> data;
        private int shown = 90;

        GalleryAdapter(Context c, List<Catalog.IconItem> data) {
            this.c = c; this.data = data;
        }

        void resetAndNotify() {
            shown = 90;
            notifyDataSetChanged();
        }

        void appendMore(int n) {
            if (shown >= data.size()) return;
            shown = Math.min(data.size(), shown + n);
            notifyDataSetChanged();
        }

        Catalog.IconItem getItemAt(int pos) {
            return (pos >= 0 && pos < getCount()) ? (Catalog.IconItem) getItem(pos) : null;
        }

        @Override public int getCount() { return Math.min(shown, data.size()); }
        @Override public Object getItem(int position) { return data.get(position); }
        @Override public long getItemId(int position) { return position; }

        private static final class Holder {
            ImageView icon;
            TextView name;
            TextView tag;
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            Holder h;
            if (convertView == null) {
                LinearLayout card = new LinearLayout(c);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER_HORIZONTAL);
                card.setBackground(Ui.cardBgDrawable(c));
                card.setPadding(Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 10));

                SquareImageView iv = new SquareImageView(c);
                card.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                TextView name = Ui.text(c, "", 13.5f, Ui.textPrimary(c));
                name.setGravity(Gravity.CENTER);
                name.setMaxLines(1);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                card.addView(name, Ui.lpM(c, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));

                TextView tag = Ui.text(c, "", 10.5f, Ui.textSecondary(c));
                tag.setGravity(Gravity.CENTER);
                tag.setMaxLines(1);
                card.addView(tag, Ui.lpM(c, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 3, 0, 0));

                h = new Holder();
                h.icon = iv; h.name = name; h.tag = tag;
                card.setTag(h);
                convertView = card;
            } else {
                h = (Holder) convertView.getTag();
            }

            Catalog.IconItem item = data.get(position);
            h.name.setText(item.name);
            h.tag.setText(item.primaryOfApp ? "官方基准 · " + Catalog.categoryLabel(item.category) : Catalog.categoryLabel(item.category) + " · 候选样式");
            IconLoader.get().bind(c, item.sourceId, h.icon, Ui.rect(Ui.trackBg(c), 12, c));
            return convertView;
        }
    }

    public static class SquareImageView extends ImageView {
        public SquareImageView(Context c) { super(c); }
        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, widthMeasureSpec);
        }
    }

    private void updateSubTabPanels() {
        if (installedPanel == null || galleryPanel == null) return;
        installedPanel.setVisibility(subTabIdx == 0 ? View.VISIBLE : View.GONE);
        galleryPanel.setVisibility(subTabIdx == 1 ? View.VISIBLE : View.GONE);
        if (subTabIdx == 1) ensureGalleryData();
        else if (installedDirty) loadInstalledAppsAsync();
    }

    private void toggleSearchFocus() {
        View bar = subTabIdx == 0 ? installedSearchBarRef : gallerySearchBarRef;
        if (bar == null) return;
        EditText et = findEditText(bar);
        if (et != null) {
            et.requestFocus();
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(et, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private EditText findEditText(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                EditText r = findEditText(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    @Override public boolean handleBack() {
        if (subTabIdx == 1 && !galleryQuery.isEmpty()) {
            EditText et = findEditText(gallerySearchBarRef);
            if (et != null) et.setText("");
            return true;
        }
        return false;
    }

    @Override
    public void onShow() {
        if (host == null) return;
        if (installedPanel != null) {
            loadInstalledAppsAsync();
        }
        if (Catalog.get().loaded && galleryAdapter != null && galleryFull.isEmpty()) {
            refreshGalleryList(true);
        }
    }

    @Override
    public void onCatalogUpdated() {
        refreshInstalledFilter();
        refreshGalleryList(true);
    }

    @Override
    public void onDestroyPage() {
        main.removeCallbacksAndMessages(null);
        bg.shutdownNow();
        searchExec.shutdownNow();
    }
}
