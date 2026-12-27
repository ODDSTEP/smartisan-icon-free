package com.oddstep.smartisaniconfree;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 主容器：底部 3 Tab（应用 / 排行榜 / 我的）+ 子页面页面栈。 */
public class MainActivity extends Activity {

    private FrameLayout contentFrame;
    private LinearLayout bottomNav;
    private final TextView[] tabLabels = new TextView[3];
    private final ImageView[] tabIcons = new ImageView[3];
    private final Page[] tabPages = new Page[3];

    private int currentTab = 0;
    private final List<Page> backStack = new ArrayList<>();
    private String pendingTabSubTab = null;

    public interface ActivityResultCallback {
        void onResult(int resultCode, Intent data);
    }

    private int nextReqCode = 9100;
    private final java.util.Map<Integer, ActivityResultCallback> resultCallbacks = new java.util.HashMap<>();

    public void startForResult(Intent intent, ActivityResultCallback cb) {
        int code = nextReqCode++;
        if (nextReqCode > 20000) nextReqCode = 9100;
        resultCallbacks.put(code, cb);
        try {
            startActivityForResult(intent, code);
        } catch (Exception e) {
            resultCallbacks.remove(code);
            Ui.toast(this, "无法打开系统选择器：" + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        ActivityResultCallback cb = resultCallbacks.remove(requestCode);
        if (cb != null) cb.onResult(resultCode, data);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyWindowTheme(this);
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.pageBg(this));

        contentFrame = new FrameLayout(this);
        root.addView(contentFrame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomNav = buildBottomNav();
        root.addView(bottomNav, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 62)));

        setContentView(root);
        switchTab(0, false);

        Catalog.get().ensureLoaded(this, new Catalog.Callback() {
            @Override public void onReady(Catalog catalog) {
                for (Page p : tabPages) if (p != null) p.onCatalogUpdated();
                for (Page p : new ArrayList<>(backStack)) p.onCatalogUpdated();
            }
            @Override public void onError(String message) {
                Ui.toast(MainActivity.this, "图标目录加载失败：" + message + "，可稍后点击刷新");
            }
        });

        handleIntent(getIntent());
    }

    private LinearLayout buildBottomNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Ui.barBg(this));
        bar.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));

        int[] icons = {R.drawable.ic_nav_apps, R.drawable.ic_nav_ranking, R.drawable.ic_nav_mine};
        String[] names = {getString(R.string.nav_apps), getString(R.string.nav_ranking), getString(R.string.nav_mine)};

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setFocusable(true);

            ImageView iv = new ImageView(this);
            iv.setImageResource(icons[i]);
            item.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 25), Ui.dp(this, 25)));
            tabIcons[i] = iv;

            TextView tv = Ui.text(this, names[i], 11.5f, Ui.textSecondary(this));
            tv.setGravity(Gravity.CENTER);
            item.addView(tv, Ui.lpM(this, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 2, 0, 0));
            tabLabels[i] = tv;

            item.setOnClickListener(v -> switchTab(idx, true));
            bar.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        return bar;
    }

    private void updateBottomNavUi() {
        boolean dark = Ui.isDark(this);
        bottomNav.setBackgroundColor(Ui.barBg(this));
        for (int i = 0; i < 3; i++) {
            boolean sel = (i == currentTab);
            int color = sel ? Ui.RED : (dark ? 0xFF8A8A8A : 0xFF888888);
            tabIcons[i].setColorFilter(color);
            tabLabels[i].setTextColor(sel ? Ui.RED : Ui.textSecondary(this));
            tabLabels[i].setTypeface(tabLabels[i].getTypeface(), sel ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    public void switchTab(int idx) {
        switchTab(idx, true);
    }

    private void switchTab(int idx, boolean announce) {
        // 清空子页面栈
        while (!backStack.isEmpty()) {
            Page p = backStack.remove(backStack.size() - 1);
            p.destroy();
        }
        contentFrame.removeAllViews();
        currentTab = idx;

        if (tabPages[idx] == null) {
            if (idx == 0) tabPages[idx] = new AppsTab();
            else if (idx == 1) tabPages[idx] = new RankingTab();
            else tabPages[idx] = new MineTab();
        }
        View v = tabPages[idx].getView(this);
        contentFrame.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bottomNav.setVisibility(View.VISIBLE);
        updateBottomNavUi();
        tabPages[idx].onShow();
    }

    /** 打开「应用」页并切换到指定子标签（0=手机应用，1=在线图标库）。 */
    public void openAppsSubTab(int subTab) {
        if (currentTab != 0 || !backStack.isEmpty()) {
            switchTab(0, false);
        }
        if (tabPages[0] instanceof AppsTab) {
            ((AppsTab) tabPages[0]).selectSubTab(subTab);
        }
    }

    public void pushPage(Page p) {
        View v = p.getView(this);
        contentFrame.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        backStack.add(p);
        bottomNav.setVisibility(View.GONE);
        p.onShow();
    }

    public void popPage() {
        if (backStack.isEmpty()) return;
        Page top = backStack.remove(backStack.size() - 1);
        if (top.view != null) contentFrame.removeView(top.view);
        top.destroy();
        if (backStack.isEmpty()) {
            bottomNav.setVisibility(View.VISIBLE);
            updateBottomNavUi();
            if (tabPages[currentTab] != null) tabPages[currentTab].onShow();
        } else {
            Page now = backStack.get(backStack.size() - 1);
            now.onShow();
        }
    }

    public void reloadCurrentTab() {
        if (tabPages[currentTab] != null) {
            contentFrame.removeView(tabPages[currentTab].view);
            tabPages[currentTab].destroy();
            tabPages[currentTab] = null;
        }
        if (backStack.isEmpty()) {
            if (tabPages[currentTab] == null) {
                if (currentTab == 0) tabPages[currentTab] = new AppsTab();
                else if (currentTab == 1) tabPages[currentTab] = new RankingTab();
                else tabPages[currentTab] = new MineTab();
            }
            View v = tabPages[currentTab].getView(this);
            contentFrame.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            tabPages[currentTab].onShow();
        }
    }

    @Override
    public void onBackPressed() {
        if (!backStack.isEmpty()) {
            Page top = backStack.get(backStack.size() - 1);
            if (top.handleBack()) return;
            popPage();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        Uri data = intent.getData();
        if (data != null && "smartisaniconfree".equals(data.getScheme()) && "launch".equals(data.getHost())) {
            String pkg = data.getQueryParameter("pkg");
            if (pkg != null) {
                ShortcutHelper.launchPackage(this, pkg);
                finish();
            }
        } else if (intent.getBooleanExtra("open_about", false)) {
            intent.removeExtra("open_about");
            pushPage(DetailPages.aboutPage());
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
    }

    @Override
    protected void onDestroy() {
        while (!backStack.isEmpty()) backStack.remove(backStack.size() - 1).destroy();
        for (int i = 0; i < tabPages.length; i++) {
            if (tabPages[i] != null) {
                tabPages[i].destroy();
                tabPages[i] = null;
            }
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateBottomNavUi();
        if (backStack.isEmpty() && tabPages[currentTab] != null) tabPages[currentTab].onShow();
        else if (!backStack.isEmpty()) backStack.get(backStack.size() - 1).onShow();
    }
}
