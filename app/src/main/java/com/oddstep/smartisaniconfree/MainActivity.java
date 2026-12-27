package com.oddstep.smartisaniconfree;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends android.app.Activity {

    private final ExecutorService IO = Executors.newFixedThreadPool(6);
    private final Handler MAIN = new Handler(Looper.getMainLooper());
    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> visibleApps = new ArrayList<>();
    private AppAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setTitle(R.string.app_name);

        Button btnAbout = findViewById(R.id.btn_about);
        btnAbout.setOnClickListener(v -> startActivity(new Intent(this, AboutActivity.class)));

        EditText search = findViewById(R.id.et_search);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                filter(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        loadInstalledApps();
        adapter = new AppAdapter();
        ListView list = findViewById(R.id.lv_apps);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> showAppDialog(visibleApps.get(position)));
    }

    private void loadInstalledApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);
        Set<String> seen = new HashSet<>();
        for (ResolveInfo ri : resolved) {
            String pkg = ri.activityInfo.packageName;
            if (!seen.add(pkg) || pkg.equals(getPackageName())) continue;
            Drawable icon = ri.loadIcon(pm);
            String label = ri.loadLabel(pm).toString();
            allApps.add(new AppInfo(label, pkg, icon));
        }
        Collections.sort(allApps, Comparator.comparing(a -> a.label.toLowerCase(Locale.ROOT)));
        visibleApps.addAll(allApps);
    }

    private void filter(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        visibleApps.clear();
        for (AppInfo app : allApps) {
            if (q.isEmpty()
                    || app.label.toLowerCase(Locale.ROOT).contains(q)
                    || app.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                visibleApps.add(app);
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void loadIconAsync(AppInfo app, ImageView target) {
        target.setTag(app.packageName);
        target.setImageDrawable(app.defaultIcon);
        IO.execute(() -> {
            Bitmap bmp = IconRepository.get(this, app.packageName);
            MAIN.post(() -> {
                if (app.packageName.equals(target.getTag()) && bmp != null) {
                    target.setImageDrawable(new BitmapDrawable(getResources(), bmp));
                }
            });
        });
    }

    private void showAppDialog(AppInfo app) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_app, null);
        ImageView iv = view.findViewById(R.id.iv_dialog_icon);
        TextView tvLabel = view.findViewById(R.id.tv_dialog_label);
        TextView tvPkg = view.findViewById(R.id.tv_dialog_pkg);
        tvLabel.setText(app.label);
        tvPkg.setText(app.iconUrl());
        iv.setImageDrawable(app.defaultIcon);

        IO.execute(() -> {
            Bitmap bmp = IconRepository.get(this, app.packageName);
            MAIN.post(() -> {
                if (bmp != null) iv.setImageDrawable(new BitmapDrawable(getResources(), bmp));
            });
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(app.label)
                .setView(view)
                .setPositiveButton(R.string.pin_shortcut, (d, w) -> pinShortcut(app))
                .setNeutralButton(R.string.copy_url, (d, w) -> copyUrl(app.iconUrl()))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();
    }

    private void pinShortcut(AppInfo app) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(app.packageName);
        if (launch == null) {
            Toast.makeText(this, "无法启动该应用", Toast.LENGTH_SHORT).show();
            return;
        }
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            Toast.makeText(this, "当前桌面不支持固定快捷方式", Toast.LENGTH_SHORT).show();
            return;
        }
        IO.execute(() -> {
            Bitmap bmp = IconRepository.get(this, app.packageName);
            MAIN.post(() -> {
                ShortcutInfo.Builder b = new ShortcutInfo.Builder(this, "icon_" + app.packageName)
                        .setActivity(new android.content.ComponentName(this, MainActivity.class))
                        .setShortLabel(app.label)
                        .setLongLabel(app.label)
                        .setIntent(launch);
                if (bmp != null) b.setIcon(Icon.createWithBitmap(bmp));
                sm.requestPinShortcut(b.build(), null);
                Toast.makeText(this, "已请求在桌面创建快捷方式", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void copyUrl(String url) {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("icon_url", url));
            Toast.makeText(this, "已复制图标直链", Toast.LENGTH_SHORT).show();
        }
    }

    private class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return visibleApps.size(); }
        @Override public Object getItem(int position) { return visibleApps.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            ViewHolder h;
            if (v == null) {
                v = LayoutInflater.from(MainActivity.this).inflate(R.layout.list_item_app, parent, false);
                h = new ViewHolder(v);
                v.setTag(h);
            } else {
                h = (ViewHolder) v.getTag();
            }
            AppInfo app = visibleApps.get(position);
            h.label.setText(app.label);
            h.pkg.setText(app.packageName);
            loadIconAsync(app, h.icon);
            return v;
        }
    }

    private static class ViewHolder {
        final ImageView icon;
        final TextView label;
        final TextView pkg;
        ViewHolder(View v) {
            icon = v.findViewById(R.id.iv_icon);
            label = v.findViewById(R.id.tv_label);
            pkg = v.findViewById(R.id.tv_pkg);
        }
    }
}
