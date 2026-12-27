package com.oddstep.smartisaniconfree;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 图标异步加载与缓存：支持 sourceId（GitHub 图标库）、local:路径（本地自定义）、pkgicon:包名（原图标）。 */
public final class IconLoader {
    private static IconLoader sInstance;
    public static synchronized IconLoader get() {
        if (sInstance == null) sInstance = new IconLoader();
        return sInstance;
    }

    private final ExecutorService pool = Executors.newFixedThreadPool(8);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(32 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private final LruCache<String, Drawable> origIcons = new LruCache<String, Drawable>(256);
    private final Map<String, List<ImageView>> inflight = new ConcurrentHashMap<>();

    private File diskDir(Context c) {
        File d = new File(c.getCacheDir(), "icon_cache");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private File diskFile(Context c, String key) {
        try {
            byte[] md = java.security.MessageDigest.getInstance("MD5").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : md) sb.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
            return new File(diskDir(c), sb.toString() + ".png");
        } catch (Exception e) {
            return new File(diskDir(c), "fallback_" + Math.abs(key.hashCode()) + ".png");
        }
    }

    public Drawable originalIcon(Context c, String pkg) {
        Drawable d = origIcons.get(pkg);
        if (d != null) return d;
        try {
            PackageManager pm = c.getPackageManager();
            d = pm.getApplicationIcon(pkg);
            origIcons.put(pkg, d);
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    public void bind(Context context, final String ref, final ImageView iv, Drawable placeholder) {
        final Context c = context.getApplicationContext();
        iv.setTag(ref);
        if (placeholder != null) iv.setImageDrawable(placeholder);
        else iv.setImageDrawable(placeholderIcon(c));

        if (ref == null || ref.isEmpty()) return;

        Bitmap cached = mem.get(ref);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            return;
        }

        synchronized (inflight) {
            List<ImageView> list = inflight.get(ref);
            if (list != null) {
                list.add(iv);
                return;
            }
            list = new ArrayList<>();
            list.add(iv);
            inflight.put(ref, list);
        }

        pool.execute(() -> {
            Bitmap bmp = loadBitmapBlocking(c, ref);
            main.post(() -> {
                List<ImageView> targets;
                synchronized (inflight) {
                    targets = inflight.remove(ref);
                }
                if (bmp != null) mem.put(ref, bmp);
                if (targets != null) {
                    for (ImageView target : targets) {
                        if (target != null && ref.equals(target.getTag()) && bmp != null) {
                            target.setImageBitmap(bmp);
                        }
                    }
                }
            });
        });
    }

    private Drawable placeholderIcon(Context c) {
        return Ui.rect(Ui.trackBg(c), 12, c);
    }

    private Bitmap loadBitmapBlocking(Context c, String ref) {
        try {
            if (ref.startsWith("local:")) {
                return decodeLocalFile(new File(ref.substring(6)), 1024);
            }
            if (ref.startsWith("pkgicon:")) {
                String pkg = ref.substring(8);
                Drawable d = originalIcon(c, pkg);
                return drawableToBitmap(d);
            }
            byte[] png = getPngBytesBlocking(c, ref);
            if (png != null) {
                return BitmapFactory.decodeByteArray(png, 0, png.length);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static Bitmap drawableToBitmap(Drawable d) {
        if (d == null) return null;
        int w = Math.max(1, d.getIntrinsicWidth());
        int h = Math.max(1, d.getIntrinsicHeight());
        if (w > 512 || h > 512) { w = Math.min(w, 512); h = Math.min(h, 512); }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(canvas);
        return b;
    }

    public static Bitmap decodeLocalFile(File f, int maxDim) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) > maxDim) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
        } catch (Exception e) {
            return null;
        }
    }

    /** 读取图标 PNG 字节（本地缓存优先；本地自定义图统一编码为 512×512 PNG）。 */
    public byte[] getPngBytesBlocking(Context c, String ref) throws Exception {
        if (ref == null) return null;
        if (ref.startsWith("local:")) {
            File f = new File(ref.substring(6));
            Bitmap b = decodeLocalFile(f, 1024);
            if (b == null) return null;
            Bitmap scaled = centerSquareBitmap(b, 512);
            return compressPng(scaled);
        }
        if (ref.startsWith("pkgicon:")) {
            Drawable d = originalIcon(c, ref.substring(8));
            Bitmap b = drawableToBitmap(d);
            if (b == null) return null;
            return compressPng(centerSquareBitmap(b, 512));
        }
        // 网络图标 sourceId
        File cf = diskFile(c, ref);
        if (cf.exists() && cf.length() > 0) {
            return Files.readAllBytes(cf.toPath());
        }
        byte[] bytes = null;
        String u1 = Catalog.RAW_BASE + "drawable/" + ref + ".png";
        try {
            bytes = Catalog.httpGet(u1);
        } catch (Exception e1) {
            String u2 = Catalog.MIRROR_BASE + "drawable/" + ref + ".png";
            bytes = Catalog.httpGet(u2);
        }
        if (bytes != null && bytes.length > 0) {
            try (FileOutputStream fos = new FileOutputStream(cf)) {
                fos.write(bytes);
            }
        }
        return bytes;
    }

    public static byte[] compressPng(Bitmap b) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, bos);
        return bos.toByteArray();
    }

    /** 将任意图片居中放入透明正方形画布（不拉伸变形）。 */
    public static Bitmap centerSquareBitmap(Bitmap src, int outSize) {
        Bitmap out = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        int w = src.getWidth(), h = src.getHeight();
        float scale = Math.min((float) outSize / w, (float) outSize / h);
        int dw = Math.round(w * scale), dh = Math.round(h * scale);
        int left = (outSize - dw) / 2, top = (outSize - dh) / 2;
        Bitmap scaled = Bitmap.createScaledBitmap(src, Math.max(1, dw), Math.max(1, dh), true);
        canvas.drawBitmap(scaled, left, top, null);
        return out;
    }

    public long cacheSizeBytes(Context c) {
        long total = 0;
        File[] files = diskDir(c).listFiles();
        if (files != null) for (File f : files) total += f.length();
        return total;
    }

    public long clearDiskCache(Context c) {
        long size = cacheSizeBytes(c);
        File[] files = diskDir(c).listFiles();
        if (files != null) for (File f : files) f.delete();
        mem.evictAll();
        return size;
    }
}
