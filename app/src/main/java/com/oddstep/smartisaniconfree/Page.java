package com.oddstep.smartisaniconfree;

import android.view.View;

/** 轻量页面基类：主界面 3 个一级 Tab 与所有子页面统一用页面栈管理。 */
public abstract class Page {
    protected MainActivity host;
    protected View view;

    public final View getView(MainActivity h) {
        if (view == null) {
            this.host = h;
            view = build(h);
        }
        this.host = h;
        return view;
    }

    protected abstract View build(MainActivity host);

    public void onShow() {}

    public boolean handleBack() { return false; }

    public void onCatalogUpdated() {}

    private boolean destroyed = false;

    public void onDestroyPage() {}

    public final void destroy() {
        if (destroyed) return;
        destroyed = true;
        onDestroyPage();
    }
}
