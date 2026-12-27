package com.oddstep.smartisaniconfree;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 从自有 GitHub 仓库 ODDSTEP/smartisan-icons 加载公开图标目录。 */
public final class Catalog {
    public static final String REPO = "ODDSTEP/smartisan-icons";
    public static final String RAW_BASE = "https://raw.githubusercontent.com/" + REPO + "/main/";
    public static final String MIRROR_BASE = "https://cdn.jsdelivr.net/gh/" + REPO + "@main/";

    public interface Callback {
        void onReady(Catalog catalog);

        default void onError(String message) {}
    }

    public static final class IconItem {
        public final String sourceId;
        public final String name;
        public final String category;
        public final String appKey;
        public final String termsLower;
        public final boolean primaryOfApp;

        public IconItem(String sourceId, String name, String category, String appKey, String termsLower, boolean primaryOfApp) {
            this.sourceId = sourceId;
            this.name = name == null || name.isEmpty() ? sourceId : name;
            this.category = category;
            this.appKey = appKey;
            this.termsLower = termsLower;
            this.primaryOfApp = primaryOfApp;
        }

        public String pngFile() { return sourceId + ".png"; }
        public String rawUrl() { return RAW_BASE + "drawable/" + sourceId + ".png"; }
        public String mirrorUrl() { return MIRROR_BASE + "drawable/" + sourceId + ".png"; }
    }

    public static final class CatalogApp {
        public final String key;
        public final String name;
        public final String nameEn;
        public final String category;
        public final String primary;
        public final List<String> icons = new ArrayList<>();
        public final List<String> packages = new ArrayList<>();

        public CatalogApp(String key, String name, String nameEn, String category, String primary) {
            this.key = key; this.name = name; this.nameEn = nameEn; this.category = category; this.primary = primary;
        }
    }

    private static Catalog sInstance;
    public static synchronized Catalog get() {
        if (sInstance == null) sInstance = new Catalog();
        return sInstance;
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Object lock = new Object();
    private final List<Callback> pending = new ArrayList<>();
    private volatile boolean loading = false;

    public volatile boolean loaded = false;
    public volatile List<IconItem> allIcons = new ArrayList<>();
    public volatile Map<String, IconItem> bySourceId = new HashMap<>();
    public volatile Map<String, CatalogApp> apps = new HashMap<>();
    public volatile Map<String, String> packageToAppKey = new HashMap<>();
    public volatile Map<String, List<String>> variantsByPkg = new HashMap<>();
    public volatile Map<String, String> componentsMap = new HashMap<>();
    public volatile int totalIconCount = 0;

    public static String categoryLabel(String code) {
        if (code == null) return "其他";
        switch (code) {
            case "social": return "社交";
            case "shopping": return "购物";
            case "media": return "影音";
            case "games": return "游戏";
            case "tools": return "工具";
            case "lifestyle": return "生活";
            case "travel": return "出行";
            case "productivity": return "办公";
            case "finance": return "金融";
            case "reading": return "阅读";
            case "education": return "教育";
            case "news": return "新闻";
            case "system": return "系统";
            case "personalization": return "个性";
            case "parenting": return "母婴";
            case "browser": return "浏览器";
            default: return "其他";
        }
    }

    public static final String[] CATEGORY_CODES = {
            "all", "social", "shopping", "media", "games", "tools", "lifestyle", "travel",
            "productivity", "finance", "reading", "education", "news", "system",
            "personalization", "parenting", "browser", "other"
    };

    public static String categoryDisplay(String code) {
        return "all".equals(code) ? "全部分类" : categoryLabel(code);
    }

    private File cacheDir(Context c) {
        File d = new File(c.getFilesDir(), "catalog_cache");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public void ensureLoaded(final Context context, Callback cb) {
        final Context c = context.getApplicationContext();
        synchronized (lock) {
            if (loaded) {
                mainHandler.post(() -> cb.onReady(this));
                return;
            }
            if (cb != null) pending.add(cb);
            if (loading) return;
            loading = true;
        }
        io.execute(() -> {
            Exception err = null;
            try {
                File cf = new File(cacheDir(c), "catalog.json");
                File vf = new File(cacheDir(c), "variants.json");
                if (cf.exists() && vf.exists() && cf.length() > 10000) {
                    String cj = new String(java.nio.file.Files.readAllBytes(cf.toPath()), StandardCharsets.UTF_8);
                    String vj = new String(java.nio.file.Files.readAllBytes(vf.toPath()), StandardCharsets.UTF_8);
                    try {
                        parse(cj, vj);
                        finishReady();
                        return;
                    } catch (Exception parseFail) {
                        // 缓存损坏则走网络重新下载
                    }
                }
                // 无本地缓存时先读取内置离线目录，保证首次打开即可搜索与生成图标包
                try {
                    byte[] catSeed = readAssetBytes(c, "catalog_seed/catalog.json");
                    byte[] varSeed = readAssetBytes(c, "catalog_seed/variants.json");
                    writeAtomic(cf, catSeed);
                    writeAtomic(vf, varSeed);
                    parse(new String(catSeed, StandardCharsets.UTF_8), new String(varSeed, StandardCharsets.UTF_8));
                    finishReady();
                    return;
                } catch (Exception seedFail) {
                    downloadAndLoad(c);
                }
            } catch (Exception e) {
                err = e;
            }
            finishError(err == null ? "加载失败" : err.getMessage());
        });
    }

    public void refreshFromNetwork(final Context context, final Callback cb) {
        final Context c = context.getApplicationContext();
        synchronized (lock) {
            if (loading) {
                if (cb != null) pending.add(new Callback() {
                    @Override public void onReady(Catalog catalog) { cb.onReady(catalog); }
                    @Override public void onError(String message) { cb.onError(message); }
                });
                return;
            }
            loading = true;
        }
        io.execute(() -> {
            Exception err = null;
            try {
                downloadAndLoad(c);
                finishReadyWith(cb);
                return;
            } catch (Exception e) {
                err = e;
            }
            finishError(err == null ? "刷新失败" : err.getMessage(), cb);
        });
    }

    private void downloadAndLoad(Context c) throws Exception {
        byte[] catBytes = downloadTextBytes("catalog.json");
        byte[] varBytes = downloadTextBytes("variants.json");
        File dir = cacheDir(c);
        writeAtomic(new File(dir, "catalog.json"), catBytes);
        writeAtomic(new File(dir, "variants.json"), varBytes);
        parse(new String(catBytes, StandardCharsets.UTF_8), new String(varBytes, StandardCharsets.UTF_8));
    }

    private static byte[] readAssetBytes(Context c, String path) throws Exception {
        try (InputStream in = c.getAssets().open(path)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    private static void writeAtomic(File target, byte[] data) throws Exception {
        File tmp = new File(target.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
            fos.getFD().sync();
        }
        if (target.exists()) target.delete();
        if (!tmp.renameTo(target)) {
            java.nio.file.Files.move(tmp.toPath(), target.toPath());
        }
    }

    public static byte[] httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(25000);
        conn.setRequestProperty("User-Agent", "SmartisanIconFree/2.0 (Android)");
        conn.setUseCaches(false);
        try {
            int code = conn.getResponseCode();
            if (code != 200) throw new java.io.IOException("HTTP " + code);
            InputStream in = new BufferedInputStream(conn.getInputStream());
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            return bos.toByteArray();
        } finally {
            conn.disconnect();
        }
    }

    private byte[] downloadTextBytes(String rel) throws Exception {
        try {
            return httpGet(RAW_BASE + rel);
        } catch (Exception first) {
            return httpGet(MIRROR_BASE + rel);
        }
    }

    private void finishReady() {
        List<Callback> list;
        synchronized (lock) {
            loading = false;
            loaded = true;
            list = new ArrayList<>(pending);
            pending.clear();
        }
        for (Callback cb : list) {
            if (cb != null) mainHandler.post(() -> cb.onReady(this));
        }
    }

    private void finishReadyWith(Callback extra) {
        synchronized (lock) {
            if (extra != null) pending.add(extra);
        }
        finishReady();
    }

    private void finishError(String msg, Callback extra) {
        List<Callback> list = new ArrayList<>();
        synchronized (lock) {
            loading = false;
            if (extra != null) pending.add(extra);
            list.addAll(pending);
            pending.clear();
        }
        for (Callback cb : list) {
            if (cb != null) mainHandler.post(() -> cb.onError(msg));
        }
    }

    private void finishError(String msg) {
        finishError(msg, null);
    }

    private void parse(String catJson, String varJson) throws Exception {
        JSONObject catRoot = new JSONObject(catJson);
        JSONObject appsObj = catRoot.optJSONObject("apps");
        JSONObject compsObj = catRoot.optJSONObject("components");

        JSONObject varRoot = new JSONObject(varJson);
        JSONObject varObj = varRoot.optJSONObject("variants");
        if (varObj == null) varObj = new JSONObject();

        // 1. 收集所有有效 PNG 文件名对应的 sourceId
        Set<String> validIds = new HashSet<>();
        Map<String, List<String>> vMap = new HashMap<>();
        JSONArray names;
        IteratorKeys it = new IteratorKeys(varObj);
        while (it.hasNext()) {
            String pkg = it.next();
            JSONArray arr = varObj.optJSONArray(pkg);
            if (arr == null) continue;
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                String fn = arr.optString(i, "");
                if (fn.endsWith(".png")) {
                    String sid = fn.substring(0, fn.length() - 4);
                    validIds.add(sid);
                    ids.add(sid);
                }
            }
            vMap.put(pkg, ids);
        }

        Map<String, CatalogApp> appMap = new LinkedHashMap<>();
        Map<String, String> pkgToKey = new HashMap<>();
        List<IconItem> icons = new ArrayList<>();
        Map<String, IconItem> byId = new LinkedHashMap<>();

        if (appsObj != null) {
            it = new IteratorKeys(appsObj);
            while (it.hasNext()) {
                String key = it.next();
                JSONObject a = appsObj.optJSONObject(key);
                if (a == null) continue;
                String name = a.optString("name", key);
                String nameEn = a.optString("nameEn", "");
                String cat = a.optString("category", "other");
                String primary = a.optString("primary", key);
                CatalogApp ca = new CatalogApp(key, name, nameEn, cat, primary);

                // 搜索词集合（名称、英文名、别名、关键词、拼音全拼/简拼、包名）
                StringBuilder terms = new StringBuilder();
                appendTerm(terms, name);
                appendTerm(terms, nameEn);
                appendTerm(terms, key);
                appendTerm(terms, cat);
                appendTerm(terms, categoryLabel(cat));
                JSONArray aliases = a.optJSONArray("aliases");
                if (aliases != null) for (int i = 0; i < aliases.length(); i++) appendTerm(terms, aliases.optString(i));
                JSONArray keywords = a.optJSONArray("keywords");
                if (keywords != null) for (int i = 0; i < keywords.length(); i++) appendTerm(terms, keywords.optString(i));
                JSONObject py = a.optJSONObject("pinyin");
                if (py != null) {
                    IteratorKeys pit = new IteratorKeys(py);
                    while (pit.hasNext()) {
                        JSONArray pv = py.optJSONArray(pit.next());
                        if (pv != null) for (int i = 0; i < pv.length(); i++) appendTerm(terms, pv.optString(i));
                    }
                }
                String termsStr = terms.toString();

                JSONArray pkgs = a.optJSONArray("packages");
                if (pkgs != null) {
                    for (int i = 0; i < pkgs.length(); i++) {
                        String p = pkgs.optString(i, "");
                        if (!p.isEmpty()) {
                            ca.packages.add(p);
                            if (!pkgToKey.containsKey(p)) pkgToKey.put(p, key);
                        }
                    }
                }
                if (!pkgToKey.containsKey(key)) pkgToKey.put(key, key);

                JSONArray ic = a.optJSONArray("icons");
                List<String> iconIds = new ArrayList<>();
                if (ic != null) {
                    for (int i = 0; i < ic.length(); i++) {
                        String sid = ic.optString(i, "");
                        if (sid.isEmpty()) continue;
                        ca.icons.add(sid);
                        iconIds.add(sid);
                        if (!byId.containsKey(sid)) {
                            IconItem item = new IconItem(sid, name, cat, key, termsStr + " " + sid.toLowerCase(Locale.US), sid.equals(primary) || sid.equals(key));
                            byId.put(sid, item);
                            icons.add(item);
                        }
                    }
                }
                // 如果 apps 里未列出但 variants 有额外样式，补充进来
                List<String> extraV = vMap.get(key);
                if (extraV != null) {
                    for (String sid : extraV) {
                        if (!iconIds.contains(sid)) {
                            iconIds.add(sid);
                            if (!ca.icons.contains(sid)) ca.icons.add(sid);
                            if (!byId.containsKey(sid)) {
                                IconItem item = new IconItem(sid, name, cat, key, termsStr + " " + sid.toLowerCase(Locale.US), false);
                                byId.put(sid, item);
                                icons.add(item);
                            }
                        }
                    }
                }
                appMap.put(key, ca);
            }
        }

        // 补充 variants 中存在、但 apps 未覆盖的包（保证 5198 张全部能展示与搜索）
        IteratorKeys vit = new IteratorKeys(varObj);
        while (vit.hasNext()) {
            String pkg = vit.next();
            List<String> ids = vMap.get(pkg);
            if (ids == null) continue;
            String appKey = pkgToKey.containsKey(pkg) ? pkgToKey.get(pkg) : pkg;
            CatalogApp existing = appMap.get(appKey);
            if (existing == null) {
                CatalogApp ca = new CatalogApp(appKey, pkg, "", "other", ids.isEmpty() ? pkg : ids.get(0));
                ca.packages.add(pkg);
                ca.icons.addAll(ids);
                appMap.put(appKey, ca);
                if (!pkgToKey.containsKey(pkg)) pkgToKey.put(pkg, appKey);
                for (String sid : ids) {
                    if (!byId.containsKey(sid)) {
                        String s = (pkg + " " + sid + " " + categoryLabel("other") + " other").toLowerCase(Locale.US);
                        IconItem item = new IconItem(sid, pkg, "other", appKey, s, sid.equals(pkg));
                        byId.put(sid, item);
                        icons.add(item);
                    }
                }
            }
        }

        Map<String, String> cmap = new HashMap<>();
        if (compsObj != null) {
            IteratorKeys cit = new IteratorKeys(compsObj);
            while (cit.hasNext()) {
                String comp = cit.next();
                String mappedPkg = compsObj.optString(comp, "");
                if (!mappedPkg.isEmpty()) {
                    cmap.put(comp, mappedPkg);
                    if (!pkgToKey.containsKey(mappedPkg)) pkgToKey.put(mappedPkg, mappedPkg);
                }
            }
        }

        // 原子替换
        this.allIcons = icons;
        this.bySourceId = byId;
        this.apps = appMap;
        this.packageToAppKey = pkgToKey;
        this.variantsByPkg = vMap;
        this.componentsMap = cmap;
        this.totalIconCount = icons.size();
    }

    private static final class IteratorKeys {
        private final java.util.Iterator<String> it;
        IteratorKeys(JSONObject o) { this.it = o.keys(); }
        boolean hasNext() { return it.hasNext(); }
        String next() { return it.next(); }
    }

    private static void appendTerm(StringBuilder sb, String s) {
        if (s != null && !s.isEmpty() && !"null".equals(s)) {
            sb.append(' ').append(s.toLowerCase(Locale.US));
        }
    }

    /** 在线图库搜索（在后台线程调用）。 */
    public List<IconItem> searchIcons(String query, String categoryCode) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        boolean hasQ = !q.isEmpty();
        boolean allCat = categoryCode == null || "all".equals(categoryCode) || categoryCode.isEmpty();
        List<IconItem> result = new ArrayList<>();
        List<IconItem> src = allIcons;
        for (IconItem item : src) {
            if (!allCat && !categoryCode.equals(item.category)) continue;
            if (hasQ && !item.termsLower.contains(q)) continue;
            result.add(item);
        }
        return result;
    }

    /** 解析已安装应用对应的图库 appKey（精确包名 -> 关联包名 -> 组件映射）。 */
    public String resolveAppKey(String pkg, String activityClassName) {
        if (pkg == null) return null;
        String k = packageToAppKey.get(pkg);
        if (k != null) return k;
        if (activityClassName != null) {
            String compPkg = componentsMap.get(pkg + "/" + activityClassName);
            if (compPkg != null) {
                String k2 = packageToAppKey.get(compPkg);
                if (k2 != null) return k2;
            }
        }
        // 忽略大小写兜底（部分应用包名大小写特殊）
        if (pkg.length() > 3) {
            for (Map.Entry<String, String> e : packageToAppKey.entrySet()) {
                if (e.getKey().equalsIgnoreCase(pkg)) return e.getValue();
            }
        }
        return null;
    }

    /** 获取某应用可选样式的 sourceId 有序列表（主样式排第一）。 */
    public List<String> candidateSourceIds(String pkg, String appKey) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (appKey != null) {
            CatalogApp ca = apps.get(appKey);
            if (ca != null) {
                if (ca.primary != null) set.add(ca.primary);
                set.addAll(ca.icons);
            }
        }
        List<String> v = variantsByPkg.get(pkg);
        if (v != null) set.addAll(v);
        if (appKey != null) {
            List<String> va = variantsByPkg.get(appKey);
            if (va != null) set.addAll(va);
        }
        return new ArrayList<>(set);
    }

    public boolean isAdaptedByCatalog(String pkg, String appKey) {
        return !candidateSourceIds(pkg, appKey).isEmpty();
    }

    /** 计算应用当前应使用的图标引用：显式手动选择 > 本地自定义图 > 手动关联 > 图库主样式；未适配返回 null。 */
    public String effectiveIconRef(Context c, String pkg, String appKey) {
        Prefs p = Prefs.get(c);
        String chosen = p.getChosenSourceId(pkg);
        if (chosen != null && bySourceId.containsKey(chosen)) return chosen;
        String linked = p.getLinkedSourceId(pkg);
        if (linked != null && bySourceId.containsKey(linked)) return linked;
        if (p.hasCustomIcon(pkg)) {
            File f = p.customIconFile(pkg);
            if (f.exists()) return "local:" + f.getAbsolutePath();
        }
        if (appKey != null) {
            CatalogApp ca = apps.get(appKey);
            if (ca != null && ca.primary != null && bySourceId.containsKey(ca.primary)) return ca.primary;
        }
        List<String> cand = candidateSourceIds(pkg, appKey);
        if (!cand.isEmpty()) return cand.get(0);
        return null;
    }
}
