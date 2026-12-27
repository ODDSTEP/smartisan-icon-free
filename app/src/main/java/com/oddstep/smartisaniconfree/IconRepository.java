package com.oddstep.smartisaniconfree;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 从我们自己的 GitHub 图标库按包名下载并缓存图标，不依赖任何登录或账号体系。
 */
public final class IconRepository {
    public static final String ICON_BASE_URL =
            "https://raw.githubusercontent.com/ODDSTEP/smartisan-icons/main/drawable/";

    private static final int MAX_MEM_KB = 8 * 1024;
    private static final LruCache<String, Bitmap> MEM = new LruCache<>(MAX_MEM_KB);

    private IconRepository() {}

    public static File cacheFile(Context context, String packageName) {
        File dir = new File(context.getFilesDir(), "icons");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, packageName + ".png");
    }

    /** 先读内存，再读磁盘缓存；没有则访问 GitHub 直链。 */
    public static Bitmap get(Context context, String packageName) {
        String key = packageName;
        Bitmap bmp = MEM.get(key);
        if (bmp != null) return bmp;

        File cached = cacheFile(context, packageName);
        if (cached.exists()) {
            bmp = decode(cached);
            if (bmp != null) {
                MEM.put(key, bmp);
                return bmp;
            }
        }

        HttpURLConnection conn = null;
        try {
            URL url = new URL(ICON_BASE_URL + packageName + ".png");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("GET");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            try (InputStream in = conn.getInputStream()) {
                byte[] bytes = readAll(in);
                if (bytes.length > 1024 * 1024) return null;
                try (FileOutputStream out = new FileOutputStream(cached)) {
                    out.write(bytes);
                }
                bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bmp != null) MEM.put(key, bmp);
                return bmp;
            }
        } catch (IOException e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Bitmap decode(File file) {
        try {
            return BitmapFactory.decodeFile(file.getAbsolutePath());
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        return bos.toByteArray();
    }
}
