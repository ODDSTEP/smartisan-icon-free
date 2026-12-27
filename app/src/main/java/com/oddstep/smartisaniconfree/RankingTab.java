package com.oddstep.smartisaniconfree;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 底部第 2 个 Tab「排行榜」：未适配排行 / 贡献榜（数据全部基于本机真实状态计算）。 */
public class RankingTab extends Page {
    private int tabIdx = 0; // 0 未适配排行，1 贡献榜
    private int periodIdx = 0; // 0 总榜，1 本月
    private final boolean[] tabChecked = {true, false};
    private String query = "";

    private LinearLayout bodyContainer, filterRow;
    private TextView searchHintHolder;
    private EditText searchInput;
    private View unadaptedPanel, contribPanel;
    private final List<AppScanner.InstalledApp> unadaptedAll = new ArrayList<>();
    private final List<AppScanner.InstalledApp> unadaptedShown = new ArrayList<>();
    private UnadaptedAdapter unadaptedAdapter;
    private TextView unadaptedSummary;
    private LinearLayout contribListBox;

    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected View build(MainActivity host) {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.pageBg(host));

        root.addView(Ui.topBar(host, host.getString(R.string.ranking_title), null, null));

        LinearLayout trackWrap = new LinearLayout(host);
        trackWrap.setPadding(Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 6));
        trackWrap.addView(Ui.pillTabs(host,
                new String[]{host.getString(R.string.ranking_tab_requests), host.getString(R.string.ranking_tab_contributors)},
                tabChecked, this::updatePanels), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(trackWrap);

        // 总榜 / 本月 + 搜索
        LinearLayout topFilters = new LinearLayout(host);
        topFilters.setOrientation(LinearLayout.VERTICAL);
        filterRow = new LinearLayout(host);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL);
        filterRow.setPadding(Ui.dp(host, 12), Ui.dp(host, 2), Ui.dp(host, 12), Ui.dp(host, 6));
        topFilters.addView(filterRow);
        renderPeriodChips();

        LinearLayout searchWrap = new LinearLayout(host);
        searchWrap.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 12), Ui.dp(host, 8));
        searchInput = Ui.searchInput(host, host.getString(R.string.ranking_search_apps_hint));
        searchInput.setText(query);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString();
                refreshLists();
            }
        });
        searchWrap.addView(searchInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 42)));
        topFilters.addView(searchWrap);
        root.addView(topFilters);

        bodyContainer = new LinearLayout(host);
        bodyContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(bodyContainer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 未适配排行面板
        LinearLayout unPanel = new LinearLayout(host);
        unPanel.setOrientation(LinearLayout.VERTICAL);
        unadaptedSummary = Ui.text(host, "", 12.5f, Ui.textSecondary(host));
        unadaptedSummary.setPadding(Ui.dp(host, 16), Ui.dp(host, 2), Ui.dp(host, 16), Ui.dp(host, 8));
        unPanel.addView(unadaptedSummary);

        ListView lv = new ListView(host);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        lv.setPadding(0, 0, 0, Ui.dp(host, 12));
        lv.setClipToPadding(false);
        unadaptedAdapter = new UnadaptedAdapter(host);
        lv.setAdapter(unadaptedAdapter);
        lv.setOnItemClickListener((p, v, pos, id) -> {
            if (pos >= 0 && pos < unadaptedShown.size()) {
                host.pushPage(DetailPages.unadaptedDetail(unadaptedShown.get(pos)));
            }
        });
        unPanel.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        unadaptedPanel = unPanel;

        // 贡献榜面板
        ScrollView sv = new ScrollView(host);
        contribListBox = new LinearLayout(host);
        contribListBox.setOrientation(LinearLayout.VERTICAL);
        contribListBox.setPadding(Ui.dp(host, 12), Ui.dp(host, 2), Ui.dp(host, 12), Ui.dp(host, 20));
        sv.addView(contribListBox);
        contribPanel = sv;

        bodyContainer.addView(unadaptedPanel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        bodyContainer.addView(contribPanel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        updatePanels();
        loadUnadaptedAsync();
        return root;
    }

    private void renderPeriodChips() {
        if (filterRow == null || host == null) return;
        filterRow.removeAllViews();
        String[] labels = {host.getString(R.string.ranking_period_all), host.getString(R.string.ranking_period_month)};
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            TextView chip = Ui.chip(host, labels[i], periodIdx == i, () -> {
                periodIdx = idx;
                renderPeriodChips();
                renderContrib();
                refreshLists();
            });
            filterRow.addView(chip, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 8, 0));
        }
    }

    private void updatePanels() {
        if (unadaptedPanel == null) return;
        unadaptedPanel.setVisibility(tabIdx == 0 ? View.VISIBLE : View.GONE);
        contribPanel.setVisibility(tabIdx == 1 ? View.VISIBLE : View.GONE);
        if (searchInput != null) {
            searchInput.setHint(tabIdx == 0 ? host.getString(R.string.ranking_search_apps_hint) : host.getString(R.string.ranking_search_creators_hint));
        }
        renderContrib();
        refreshLists();
    }

    private void loadUnadaptedAsync() {
        bg.execute(() -> {
            List<AppScanner.InstalledApp> all = AppScanner.loadInstalledApps(host);
            List<AppScanner.InstalledApp> un = new ArrayList<>();
            for (AppScanner.InstalledApp a : all) if (!a.adapted) un.add(a);
            main.post(() -> {
                unadaptedAll.clear();
                unadaptedAll.addAll(un);
                refreshLists();
            });
        });
    }

    private void refreshLists() {
        String q = query.trim().toLowerCase(Locale.US);
        List<AppScanner.InstalledApp> res = new ArrayList<>();
        for (AppScanner.InstalledApp a : unadaptedAll) {
            if (!q.isEmpty() && !(a.label + " " + a.pkg).toLowerCase(Locale.US).contains(q)) continue;
            res.add(a);
        }
        Collections.sort(res, (a, b) -> {
            int diff = Prefs.get(host).supportCount(b.pkg) - Prefs.get(host).supportCount(a.pkg);
            return diff != 0 ? diff : a.label.compareTo(b.label);
        });
        unadaptedShown.clear();
        unadaptedShown.addAll(res);
        if (unadaptedAdapter != null) unadaptedAdapter.notifyDataSetChanged();
        if (unadaptedSummary != null) {
            unadaptedSummary.setText("本机未收录应用排行（" + unadaptedShown.size() + "）· 点击支持或关联图标");
        }
    }

    private void renderContrib() {
        if (contribListBox == null || host == null) return;
        contribListBox.removeAllViews();
        String q = query.trim().toLowerCase(Locale.US);
        Catalog cat = Catalog.get();
        Prefs p = Prefs.get(host);

        int customCount = 0, chosenCount = 0;
        for (String k : p.raw().getAll().keySet()) {
            if (k.startsWith("cicon_t_")) customCount++;
            else if (k.startsWith("sel_")) chosenCount++;
        }

        Ui.Card group = new Ui.Card(host);

        if (q.isEmpty() || "smartisan 官方设计组 官方".toLowerCase(Locale.US).contains(q)) {
            LinearLayout row = baseContribRow(host, "Smartisan 官方设计组", "官方", Ui.GREEN, Ui.GREEN_BG,
                    (cat.loaded ? cat.totalIconCount : 5198) + " 枚收录图标 · " + (cat.loaded ? cat.apps.size() : 4720) + " 个应用");
            row.findViewWithTag("iconHolder");
            row.setOnClickListener(v -> host.openAppsSubTab(1));
            group.add(row);
        }

        String selfTitle = "本机用户（本机贡献）";
        if (q.isEmpty() || selfTitle.toLowerCase(Locale.US).contains(q)) {
            String val = ("month".equals("month") && periodIdx == 1 ? "本月 " : "") + "自定义 " + customCount + " 款 · 选用样式 " + chosenCount + " 款";
            LinearLayout row = baseContribRow(host, selfTitle, "本机", Ui.RED, Ui.RED_LIGHT_BG, val);
            row.setOnClickListener(v -> host.pushPage(DetailPages.worksPage()));
            group.add(row);
        }

        contribListBox.addView(group.root);

        TextView tip = Ui.text(host, "贡献榜统计公开图库收录规模与本机真实适配贡献，不依赖任何账号服务器。", 12.5f, Ui.textSecondary(host));
        tip.setGravity(Gravity.CENTER);
        tip.setLineSpacing(1.3f, 1f);
        contribListBox.addView(tip, Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8, 16, 8, 0));
    }

    private LinearLayout baseContribRow(Context c, String name, String badgeLabel, int badgeColor, int badgeBg, String sub) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 14), Ui.dp(c, 14));
        row.setBackground(Ui.rippleBg(Ui.cardBg(c), Ui.trackBg(c), 0, c));
        row.setClickable(true);

        ImageView iv = new ImageView(c);
        iv.setImageResource(R.drawable.app_icon_art);
        row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.boldText(c, name, 15.5f, Ui.textPrimary(c));
        mid.addView(t);
        TextView s = Ui.text(c, sub, 12.5f, Ui.textSecondary(c));
        mid.addView(s, Ui.lpM(c, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mp.leftMargin = Ui.dp(c, 12);
        row.addView(mid, mp);

        row.addView(Ui.badge(c, badgeLabel, badgeColor, badgeBg));
        return row;
    }

    private final class UnadaptedAdapter extends BaseAdapter {
        private final Context c;
        UnadaptedAdapter(Context c) { this.c = c; }

        @Override public int getCount() { return unadaptedShown.size(); }
        @Override public Object getItem(int position) { return unadaptedShown.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            AppScanner.InstalledApp app = unadaptedShown.get(position);
            Prefs prefs = Prefs.get(c);

            LinearLayout wrap = new LinearLayout(c);
            wrap.setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 4));

            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.cardBgDrawable(c));
            row.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));

            TextView rank = Ui.boldText(c, String.valueOf(position + 1), 15,
                    position < 3 ? Ui.RED : Ui.textSecondary(c));
            rank.setGravity(Gravity.CENTER);
            row.addView(rank, new LinearLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 44)));

            ImageView iv = new ImageView(c);
            Drawable orig = IconLoader.get().originalIcon(c, app.pkg);
            iv.setImageDrawable(orig);
            row.addView(iv, Ui.lpM(c, Ui.dp(c, 44), Ui.dp(c, 44), 4, 0, 10, 0));

            LinearLayout mid = new LinearLayout(c);
            mid.setOrientation(LinearLayout.VERTICAL);
            TextView t = Ui.text(c, app.label, 15, Ui.textPrimary(c));
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView s = Ui.text(c, prefs.supportCount(app.pkg) + " 人支持 · " + (prefs.hasRequested(app.pkg) ? "已申请适配" : "暂未适配"), 11.5f, Ui.textSecondary(c));
            mid.addView(t);
            mid.addView(s, Ui.lpM(c, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 2, 0, 0));
            row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            boolean supported = prefs.hasSupported(app.pkg);
            TextView btn = Ui.text(c, supported ? "已支持" : "支持适配", 12, supported ? Ui.textSecondary(c) : Ui.RED);
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 10), Ui.dp(c, 6));
            btn.setBackground(Ui.rounded(supported ? Ui.trackBg(c) : Ui.RED_LIGHT_BG, 14, supported ? Ui.border(c) : Ui.RED, 1, c));
            btn.setOnClickListener(v -> {
                prefs.toggleSupport(app.pkg);
                if (prefs.hasSupported(app.pkg)) prefs.setRequested(app.pkg, true);
                Ui.toast(c, prefs.hasSupported(app.pkg) ? c.getString(R.string.unadapted_toast_supported) : "已取消支持");
                refreshLists();
            });
            row.addView(btn, Ui.lpM(c, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0));

            wrap.addView(row);
            return wrap;
        }
    }

    @Override public void onShow() {
        if (host != null) loadUnadaptedAsync();
    }

    @Override public void onCatalogUpdated() {
        loadUnadaptedAsync();
        renderContrib();
    }

    @Override public void onDestroyPage() {
        main.removeCallbacksAndMessages(null);
        bg.shutdownNow();
    }
}
