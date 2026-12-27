package com.oddstep.smartisaniconfree;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 扫描本机带桌面入口的应用，并结合在线目录计算适配状态。 */
public final class AppScanner {

    public static final class InstalledApp {
        public String pkg;
        public String label;
        public String activityClass;
        public String appKey;
        public List<String> candidateSourceIds = new ArrayList<>();
        public boolean catalogAdapted;
        public boolean adapted;
        public String effectiveRef;
    }

    public static List<InstalledApp> loadInstalledApps(Context context) {
        Context c = context.getApplicationContext();
        PackageManager pm = c.getPackageManager();
        Catalog cat = Catalog.get();
        Prefs prefs = Prefs.get(c);

        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(intent, 0);
        Map<String, ResolveInfo> byPkg = new LinkedHashMap<>();
        if (ris != null) {
            for (ResolveInfo ri : ris) {
                if (ri == null || ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(c.getPackageName())) continue;
                if (!byPkg.containsKey(pkg)) byPkg.put(pkg, ri);
            }
        }

        List<InstalledApp> out = new ArrayList<>();
        for (ResolveInfo ri : byPkg.values()) {
            String pkg = ri.activityInfo.packageName;
            String cls = ri.activityInfo.name;
            CharSequence cs = ri.loadLabel(pm);
            String label = cs != null ? cs.toString() : pkg;

            InstalledApp app = new InstalledApp();
            app.pkg = pkg;
            app.label = label;
            app.activityClass = cls;
            app.appKey = cat.resolveAppKey(pkg, cls);
            app.candidateSourceIds = cat.candidateSourceIds(pkg, app.appKey);
            app.catalogAdapted = !app.candidateSourceIds.isEmpty();
            app.effectiveRef = cat.effectiveIconRef(c, pkg, app.appKey);
            app.adapted = app.effectiveRef != null;
            out.add(app);
        }

        final Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(out, (a, b) -> collator.compare(a.label, b.label));
        return out;
    }
}
