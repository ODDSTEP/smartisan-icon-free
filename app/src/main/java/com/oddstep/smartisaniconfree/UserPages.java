package com.oddstep.smartisaniconfree;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 上传图标、应用选择器、关于页（含 20 张证据图与全屏查看器）。 */
public final class UserPages {
    private UserPages() {}

    // ---------------- 上传图标 ----------------

    public static final class UploadPage extends Page {
        private final String initialPkg, initialLabel;
        private String selectedPkg, selectedLabel;
        private Bitmap pickedBitmap;
        private ImageView previewIv;
        private TextView targetText;
        private LinearLayout uploadedListBox;

        public UploadPage(String pkg, String label) {
            this.initialPkg = pkg; this.initialLabel = label;
            this.selectedPkg = pkg; this.selectedLabel = label;
        }

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));
            root.addView(Ui.topBar(h, h.getString(R.string.upload_title), h::popPage, null));

            ScrollView sv = new ScrollView(h);
            LinearLayout content = new LinearLayout(h);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 12), Ui.dp(h, 24));
            sv.addView(content);
            root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            // 预览卡
            LinearLayout card = new LinearLayout(h);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.cardBgDrawable(h));
            card.setPadding(Ui.dp(h, 18), Ui.dp(h, 22), Ui.dp(h, 18), Ui.dp(h, 22));

            previewIv = new ImageView(h);
            previewIv.setBackground(Ui.rounded(Ui.trackBg(h), 20, Ui.border(h), 1, h));
            previewIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            previewIv.setPadding(Ui.dp(h, 10), Ui.dp(h, 10), Ui.dp(h, 10), Ui.dp(h, 10));
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(h, 168), Ui.dp(h, 168), Gravity.CENTER_HORIZONTAL);
            card.addView(previewIv, pp);

            TextView tip = Ui.text(h, "建议选用正方形透明背景 PNG 图标，系统会自动居中适配为 512×512", 12, Ui.textSecondary(h));
            tip.setGravity(Gravity.CENTER);
            card.addView(tip, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));

            TextView pickBtn = Ui.button(h, h.getString(R.string.upload_pick_image), false, this::pickImage);
            card.addView(pickBtn, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(h, 46), 0, 16, 0, 0));
            content.addView(card);

            // 目标应用
            contentBoxLabel(content, h.getString(R.string.upload_target_app));
            Ui.Card targetCard = new Ui.Card(h);
            LinearLayout row = new LinearLayout(h);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(h, 16), Ui.dp(h, 12), Ui.dp(h, 16), Ui.dp(h, 12));
            targetText = Ui.text(h, selectedPkg != null ? (selectedLabel + "（" + selectedPkg + "）") : h.getString(R.string.upload_target_hint), 14, selectedPkg != null ? Ui.textPrimary(h) : Ui.textSecondary(h));
            targetText.setMaxLines(2);
            row.addView(targetText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(Ui.text(h, "›", 22, Ui.textHint(h)));
            row.setClickable(true);
            row.setOnClickListener(v -> host.pushPage(new AppPickerPage(this)));
            targetCard.add(hostCardWrapper(row));
            content.addView(targetCard.root, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 0));

            // 保存按钮
            TextView saveBtn = Ui.button(h, h.getString(R.string.upload_save_btn), true, this::saveIcon);
            content.addView(saveBtn, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(h, 48), 0, 20, 0, 0));

            // 已导入列表
            contentBoxLabel(content, h.getString(R.string.upload_my_uploads));
            uploadedListBox = new LinearLayout(h);
            uploadedListBox.setOrientation(LinearLayout.VERTICAL);
            content.addView(uploadedListBox);
            renderUploadedList();
            return root;
        }

        private void contentBoxLabel(LinearLayout parent, String s) {
            parent.addView(Ui.sectionHeader(host, s), Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 18, 0, 6));
        }

        private View hostCardWrapper(View inner) {
            LinearLayout holder = new LinearLayout(host);
            holder.addView(inner, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return holder;
        }

        public void onAppSelected(String pkg, String label) {
            this.selectedPkg = pkg;
            this.selectedLabel = label;
            if (targetText != null) {
                targetText.setText(label + "（" + pkg + "）");
                targetText.setTextColor(Ui.textPrimary(host));
            }
        }

        private void pickImage() {
            Intent it = new Intent(Intent.ACTION_GET_CONTENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("image/*");
            host.startForResult(Intent.createChooser(it, "选择图标图片"), (resultCode, data) -> {
                if (resultCode != android.app.Activity.RESULT_OK || data == null || data.getData() == null) return;
                final android.net.Uri uri = data.getData();
                Ui.toast(host, "正在读取图片…");
                new Thread(() -> {
                    try (InputStream in = host.getContentResolver().openInputStream(uri)) {
                        Bitmap raw = BitmapFactory.decodeStream(in);
                        if (raw == null) throw new Exception("无法解码该图片");
                        final Bitmap square = IconLoader.centerSquareBitmap(raw, 512);
                        host.runOnUiThread(() -> {
                            pickedBitmap = square;
                            if (previewIv != null) {
                                previewIv.setPadding(0, 0, 0, 0);
                                previewIv.setImageBitmap(square);
                            }
                        });
                    } catch (Exception e) {
                        host.runOnUiThread(() -> Ui.toast(host, "读取图片失败：" + e.getMessage()));
                    }
                }).start();
            });
        }

        private void saveIcon() {
            if (pickedBitmap == null) {
                Ui.toast(host, host.getString(R.string.upload_pick_image_first));
                return;
            }
            if (selectedPkg == null || selectedPkg.isEmpty()) {
                Ui.toast(host, host.getString(R.string.upload_pick_target_first));
                return;
            }
            try {
                File out = Prefs.get(host).customIconFile(selectedPkg);
                out.getParentFile().mkdirs();
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    pickedBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
                Prefs prefs = Prefs.get(host);
                prefs.setHasCustomIcon(selectedPkg, true);
                prefs.setChosenSourceId(selectedPkg, null);
                Ui.toast(host, host.getString(R.string.upload_saved_toast));
                renderUploadedList();
                // 清空预览方便继续导入下一张
                pickedBitmap = null;
                if (previewIv != null) previewIv.setImageDrawable(Ui.rect(Ui.trackBg(host), 20, host));
            } catch (Exception e) {
                Ui.toast(host, "保存失败：" + e.getMessage());
            }
        }

        private void renderUploadedList() {
            if (uploadedListBox == null || host == null) return;
            uploadedListBox.removeAllViews();
            Prefs prefs = Prefs.get(host);
            List<String> pkgs = new ArrayList<>();
            for (String name : prefs.customIconDir().list() != null ? prefs.customIconDir().list() : new String[0]) {
                if (name.endsWith(".png")) pkgs.add(name.substring(0, name.length() - 4));
            }
            Collections.sort(pkgs);
            if (pkgs.isEmpty()) {
                TextView empty = Ui.text(host, "尚未导入本地图标", 13, Ui.textSecondary(host));
                empty.setPadding(Ui.dp(host, 4), Ui.dp(host, 10), 0, 0);
                uploadedListBox.addView(empty);
                return;
            }
            Ui.Card card = new Ui.Card(host);
            for (String pkg : pkgs) {
                LinearLayout row = new LinearLayout(host);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(host, 14), Ui.dp(host, 10), Ui.dp(host, 14), Ui.dp(host, 10));
                ImageView iv = new ImageView(host);
                IconLoader.get().bind(host, "local:" + prefs.customIconFile(pkg).getAbsolutePath(), iv, Ui.rect(Ui.trackBg(host), 10, host));
                row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(host, 44), Ui.dp(host, 44)));

                String label = pkg;
                try { label = host.getPackageManager().getApplicationLabel(host.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
                catch (Exception ignored) {}
                LinearLayout mid = new LinearLayout(host);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.addView(Ui.text(host, label, 14.5f, Ui.textPrimary(host)));
                mid.addView(Ui.text(host, pkg, 11.5f, Ui.textSecondary(host)),
                        Ui.lpM(host, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 2, 0, 0));
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                mp.leftMargin = Ui.dp(host, 12);
                row.addView(mid, mp);

                TextView useBtn = Ui.text(host, "应用", 13, Ui.RED);
                useBtn.setPadding(Ui.dp(host, 8), Ui.dp(host, 6), Ui.dp(host, 8), Ui.dp(host, 6));
                final String fpkg = pkg;
                useBtn.setOnClickListener(v -> {
                    prefs.setChosenSourceId(fpkg, null);
                    Ui.toast(host, "已应用到 " + fpkg);
                });
                row.addView(useBtn);

                TextView del = Ui.text(host, "删除", 13, Ui.textSecondary(host));
                del.setPadding(Ui.dp(host, 10), Ui.dp(host, 6), Ui.dp(host, 4), Ui.dp(host, 6));
                del.setOnClickListener(v -> {
                    prefs.setHasCustomIcon(fpkg, false);
                    renderUploadedList();
                });
                row.addView(del);
                card.add(hostCardWrapper(row));
            }
            uploadedListBox.addView(card.root);
        }

        @Override public void onShow() { renderUploadedList(); }
    }

    // ---------------- 目标应用选择器 ----------------

    public static final class AppPickerPage extends Page {
        private final UploadPage target;
        private final List<AppScanner.InstalledApp> all = new ArrayList<>();
        private final List<AppScanner.InstalledApp> shown = new ArrayList<>();
        private Adapter adapter;
        private String query = "";
        private final Handler main = new Handler(Looper.getMainLooper());
        private final ExecutorService exec = Executors.newSingleThreadExecutor();
        private int seq = 0;

        public AppPickerPage(UploadPage target) { this.target = target; }

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));
            root.addView(Ui.topBar(h, "选择目标应用", h::popPage, null));

            LinearLayout sw = new LinearLayout(h);
            sw.setPadding(Ui.dp(h, 12), Ui.dp(h, 10), Ui.dp(h, 12), Ui.dp(h, 6));
            EditText et = Ui.searchInput(h, h.getString(R.string.apps_search_placeholder_installed));
            et.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) { query = s.toString(); doSearch(); }
            });
            sw.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(h, 44)));
            root.addView(sw);

            ListView lv = new ListView(h);
            lv.setDivider(null);
            lv.setDividerHeight(0);
            adapter = new Adapter(h, this);
            lv.setAdapter(adapter);
            lv.setOnItemClickListener((p, v, pos, id) -> {
                if (pos >= 0 && pos < shown.size()) {
                    AppScanner.InstalledApp a = shown.get(pos);
                    target.onAppSelected(a.pkg, a.label);
                    h.popPage();
                }
            });
            root.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            doSearch();
            return root;
        }

        private void doSearch() {
            final int s = ++seq;
            final String q = query.trim().toLowerCase(java.util.Locale.US);
            exec.execute(() -> {
                List<AppScanner.InstalledApp> res = new ArrayList<>();
                for (AppScanner.InstalledApp a : AppScanner.loadInstalledApps(host)) {
                    if (!q.isEmpty() && !(a.label + " " + a.pkg).toLowerCase(java.util.Locale.US).contains(q)) continue;
                    res.add(a);
                }
                if (s != seq) return;
                main.post(() -> {
                    all.clear(); all.addAll(res);
                    shown.clear(); shown.addAll(res);
                    if (adapter != null) adapter.notifyDataSetChanged();
                });
            });
        }

        private static final class Adapter extends BaseAdapter {
            private final Context c;
            private final AppPickerPage owner;
            Adapter(Context c, AppPickerPage o) { this.c = c; this.owner = o; }
            @Override public int getCount() { return owner.shown.size(); }
            @Override public Object getItem(int position) { return owner.shown.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override public View getView(int position, View convertView, ViewGroup parent) {
                AppScanner.InstalledApp a = owner.shown.get(position);
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundColor(Ui.pageBg(c));
                row.setPadding(Ui.dp(c, 14), Ui.dp(c, 8), Ui.dp(c, 14), Ui.dp(c, 8));
                ImageView iv = new ImageView(c);
                iv.setImageDrawable(IconLoader.get().originalIcon(c, a.pkg));
                row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
                LinearLayout mid = new LinearLayout(c);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.addView(Ui.text(c, a.label, 15, Ui.textPrimary(c)));
                mid.addView(Ui.text(c, a.pkg, 11.5f, Ui.textSecondary(c)));
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                mp.leftMargin = Ui.dp(c, 12);
                row.addView(mid, mp);
                return row;
            }
        }

        @Override public void onDestroyPage() { exec.shutdownNow(); }
    }

    // ---------------- 关于页：为什么我要做这个免费开源软件 ----------------

    public static final class AboutPage extends Page {
        private final ExecutorService exec = Executors.newFixedThreadPool(3);
        private final Handler main = new Handler(Looper.getMainLooper());
        private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
            @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
        };
        private String[] evidenceFiles = new String[0];

        @Override protected View build(MainActivity h) {
            LinearLayout root = new LinearLayout(h);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Ui.pageBg(h));

            // 顶栏标题与入口一致：为什么我要做这个免费开源软件
            root.addView(Ui.topBar(h, h.getString(R.string.about_entry), h::popPage, null));

            ScrollView sv = new ScrollView(h);
            sv.setClipToPadding(false);
            LinearLayout content = new LinearLayout(h);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(0, Ui.dp(h, 24), 0, Ui.dp(h, 32));
            sv.addView(content);
            root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            // Hero 插画（与 iconhub 关于页完全一致的盒子高清插画）
            ImageView heroIcon = new ImageView(h);
            heroIcon.setImageResource(R.drawable.app_icon_art);
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(Ui.dp(h, 144), Ui.dp(h, 144), Gravity.CENTER_HORIZONTAL);
            content.addView(heroIcon, hp);

            TextView appName = Ui.boldText(h, "Smartisan Icon", 28, Ui.textPrimary(h));
            appName.setGravity(Gravity.CENTER);
            content.addView(appName, Ui.lpM(h, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 16, 0, 0));

            String version = "1.0.0";
            try { version = h.getPackageManager().getPackageInfo(h.getPackageName(), 0).versionName; } catch (Exception ignored) {}
            TextView ver = Ui.text(h, h.getString(R.string.about_version, version), 15, Ui.textSecondary(h));
            ver.setGravity(Gravity.CENTER);
            content.addView(ver, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0));

            // 正文声明卡片（用户 GitHub 正文原文）
            LinearLayout statementCard = new LinearLayout(h);
            statementCard.setBackground(Ui.cardBgDrawable(h));
            statementCard.setPadding(Ui.dp(h, 18), Ui.dp(h, 20), Ui.dp(h, 18), Ui.dp(h, 20));
            TextView statement = Ui.text(h, h.getString(R.string.statement), 16.5f, Ui.textPrimary(h));
            statement.setLineSpacing(Ui.dp(h, 8), 1f);
            statementCard.addView(statement);
            content.addView(statementCard, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12, 26, 12, 0));

            // 20 张证据图卡片
            try {
                evidenceFiles = h.getAssets().list("evidence");
            } catch (Exception e) {
                evidenceFiles = new String[0];
            }
            if (evidenceFiles == null) evidenceFiles = new String[0];
            Arrays.sort(evidenceFiles);

            for (int i = 0; i < evidenceFiles.length; i++) {
                final int index = i;
                final String fileName = evidenceFiles[i];

                LinearLayout imgCard = new LinearLayout(h);
                imgCard.setOrientation(LinearLayout.VERTICAL);
                imgCard.setBackground(Ui.cardBgDrawable(h));
                imgCard.setPadding(Ui.dp(h, 12), Ui.dp(h, 10), Ui.dp(h, 12), Ui.dp(h, 12));

                LinearLayout header = new LinearLayout(h);
                header.setGravity(Gravity.CENTER_VERTICAL);
                TextView idxTv = Ui.text(h, String.format(java.util.Locale.US, "证据 %02d / %02d", i + 1, evidenceFiles.length), 12, Ui.textSecondary(h));
                header.addView(idxTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView zoomTip = Ui.text(h, "点击全屏查看 ›", 11.5f, Ui.textHint(h));
                header.addView(zoomTip);
                imgCard.addView(header, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4, 0, 4, 8));

                final ImageView iv = new ImageView(h);
                iv.setAdjustViewBounds(true);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setBackgroundColor(Ui.trackBg(h));
                iv.setMinimumHeight(Ui.dp(h, 120));
                LinearLayout.LayoutParams ivp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                imgCard.addView(iv, ivp);

                // 先显示缓存中的缩略图
                Bitmap cached = cache.get(fileName);
                if (cached != null) {
                    iv.setImageBitmap(cached);
                    iv.setTag(Boolean.TRUE);
                } else {
                    iv.setTag(Boolean.FALSE);
                }

                iv.setOnClickListener(v -> showViewer(index));

                // 异步解码（宽约 540px 缩略图保证滚动流畅）
                exec.execute(() -> {
                    Bitmap bmp = decodeAsset(h, fileName, 2);
                    if (bmp != null) cache.put(fileName, bmp);
                    main.post(() -> {
                        if (iv != null && !bmpNull(bmp)) {
                            iv.setImageBitmap(bmp);
                            iv.setMinimumHeight(0);
                        }
                    });
                });

                content.addView(imgCard, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12, 14, 12, 0));
            }

            // 底部版权说明（还原 iconhub 关于页底部居中灰字）
            TextView copyright = Ui.text(h, h.getString(R.string.about_copyright), 13.5f, Ui.textSecondary(h));
            copyright.setGravity(Gravity.CENTER);
            copyright.setLineSpacing(Ui.dp(h, 5), 1f);
            content.addView(copyright, Ui.lpM(h, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 22, 26, 22, 0));

            return root;
        }

        private boolean bmpNull(Bitmap b) { return b == null || b.isRecycled(); }

        private Bitmap decodeAsset(Context c, String fileName, int sample) {
            try (InputStream in = c.getAssets().open("evidence/" + fileName)) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                opts.inPreferredConfig = Bitmap.Config.RGB_565; // 截图展示省一半内存
                return BitmapFactory.decodeStream(in, null, opts);
            } catch (Exception e) {
                return null;
            }
        }

        private void showViewer(final int index) {
            if (evidenceFiles.length == 0) return;
            final Dialog dialog = new Dialog(host, android.R.style.Theme_Black_NoTitleBar);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF111111));
            }

            LinearLayout root = new LinearLayout(host);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(0xFF111111);

            LinearLayout top = new LinearLayout(host);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.setBackgroundColor(0xFF1E1E1E);
            TextView close = Ui.text(host, "关闭", 16, Color.WHITE);
            top.addView(close, Ui.lpM(host, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16, 0, 0, 0));
            close.setOnClickListener(v -> dialog.dismiss());
            final TextView counter = Ui.text(host, (index + 1) + " / " + evidenceFiles.length, 15, Color.WHITE);
            counter.setGravity(Gravity.CENTER);
            top.addView(counter, new LinearLayout.LayoutParams(0, Ui.dp(host, 52), 1f));
            top.addView(new View(host), new LinearLayout.LayoutParams(Ui.dp(host, 52), 1));
            root.addView(top);

            final ZoomImageView ziv = new ZoomImageView(host);
            root.addView(ziv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            LinearLayout bottom = new LinearLayout(host);
            bottom.setGravity(Gravity.CENTER);
            bottom.setBackgroundColor(0xFF1E1E1E);
            bottom.setPadding(0, Ui.dp(host, 8), 0, Ui.dp(host, 10));
            TextView prev = Ui.button(host, "上一张", false, null);
            TextView next = Ui.button(host, "下一张", false, null);
            bottom.addView(prev, Ui.lpM(host, Ui.dp(host, 120), Ui.dp(host, 44), 12, 0, 12, 0));
            bottom.addView(next, Ui.lpM(host, Ui.dp(host, 120), Ui.dp(host, 44), 12, 0, 12, 0));
            root.addView(bottom);

            final int[] cur = {index};
            final Runnable[] renderRef = new Runnable[1];
            renderRef[0] = () -> {
                counter.setText((cur[0] + 1) + " / " + evidenceFiles.length);
                ziv.resetZoom();
                final int targetIdx = cur[0];
                String fn = evidenceFiles[targetIdx];
                Bitmap c = cache.get(fn);
                if (c != null) ziv.setImageBitmap(c);
                exec.execute(() -> {
                    Bitmap full = decodeAsset(host, evidenceFiles[targetIdx], 1);
                    main.post(() -> {
                        if (full != null && dialog.isShowing()) ziv.setImageBitmap(full);
                    });
                });
            };
            prev.setOnClickListener(v -> { cur[0] = (cur[0] - 1 + evidenceFiles.length) % evidenceFiles.length; renderRef[0].run(); });
            next.setOnClickListener(v -> { cur[0] = (cur[0] + 1) % evidenceFiles.length; renderRef[0].run(); });

            dialog.setContentView(root);
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
            dialog.show();
            renderRef[0].run();
        }

        /** 支持双指缩放与单指拖拽的查看器。 */
        static final class ZoomImageView extends ImageView {
            private final Matrix matrix = new Matrix();
            private final ScaleGestureDetector scaleDetector;
            private float scale = 1f;
            private float lastX, lastY;
            private boolean dragging = false;

            ZoomImageView(Context c) {
                super(c);
                setScaleType(ScaleType.MATRIX);
                scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(ScaleGestureDetector detector) {
                        float factor = detector.getScaleFactor();
                        float next = scale * factor;
                        if (next < 0.5f) factor = 0.5f / scale;
                        else if (next > 6f) factor = 6f / scale;
                        scale *= factor;
                        matrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                        applyTransform();
                        return true;
                    }
                });
            }

            void resetZoom() {
                scale = 1f;
                post(() -> fitToScreen());
            }

            private void fitToScreen() {
                if (getDrawable() == null) return;
                float vw = getWidth(), vh = getHeight();
                float dw = getDrawable().getIntrinsicWidth(), dh = getDrawable().getIntrinsicHeight();
                if (dw <= 0 || dh <= 0 || vw <= 0 || vh <= 0) return;
                float s = Math.min(vw / dw, vh / dh);
                matrix.reset();
                matrix.postScale(s, s);
                matrix.postTranslate((vw - dw * s) / 2f, (vh - dh * s) / 2f);
                scale = 1f;
                setImageMatrix(matrix);
            }

            @Override public void setImageBitmap(Bitmap bm) {
                super.setImageBitmap(bm);
                fitToScreen();
            }

            private void applyTransform() { setImageMatrix(matrix); }

            @Override public boolean onTouchEvent(MotionEvent event) {
                scaleDetector.onTouchEvent(event);
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    lastX = event.getX(); lastY = event.getY();
                    dragging = true;
                } else if (action == MotionEvent.ACTION_MOVE && !scaleDetector.isInProgress() && dragging) {
                    float dx = event.getX() - lastX, dy = event.getY() - lastY;
                    lastX = event.getX(); lastY = event.getY();
                    matrix.postTranslate(dx, dy);
                    applyTransform();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    dragging = false;
                }
                return true;
            }
        }

        @Override public void onDestroyPage() {
            exec.shutdownNow();
        }
    }
}
