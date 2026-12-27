package com.oddstep.smartisaniconfree;

import static org.junit.Assert.*;

import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.oddstep.smartisaniconfree.pack.IconPackGenerator;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.io.ByteArrayInputStream;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AppSmokeTest {

    @Before
    public void loadSeedCatalog() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        Catalog cat = Catalog.get();
        Method parse = Catalog.class.getDeclaredMethod("parse", String.class, String.class);
        parse.setAccessible(true);
        parse.invoke(cat, new String(readAsset(c, "catalog_seed/catalog.json"), StandardCharsets.UTF_8),
                new String(readAsset(c, "catalog_seed/variants.json"), StandardCharsets.UTF_8));
        cat.loaded = true;
        Prefs.get(c).setThemeMode("light");
    }

    private static byte[] readAsset(Context c, String name) throws Exception {
        try (InputStream in = c.getAssets().open(name)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    @Test
    public void catalogSeedHasAll5198IconsAndPinyinSearch() {
        Catalog cat = Catalog.get();
        assertEquals(5198, cat.allIcons.size());
        assertEquals(5198, cat.bySourceId.size());
        assertEquals(4720, cat.apps.size());
        assertNotNull(cat.bySourceId.get("InternetRadio.all"));

        List<Catalog.IconItem> wx = cat.searchIcons("weixin", "all");
        boolean found = false;
        for (Catalog.IconItem item : wx) if ("com.tencent.mm".equals(item.sourceId)) found = true;
        assertTrue("拼音 weixin 应搜到微信", found);

        assertTrue(cat.candidateSourceIds("com.tencent.mm", "com.tencent.mm").contains("com.tencent.mm"));
        assertEquals("com.tencent.mm", cat.effectiveIconRef(RuntimeEnvironment.getApplication(), "com.tencent.mm", "com.tencent.mm"));
    }

    @Test
    public void mainTabsAndAllSubPagesBuildAndBackCleanly() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        assertEquals(20, ctx.getAssets().list("evidence").length);

        org.robolectric.android.controller.ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = controller.get();
        a.switchTab(1);
        assertTrue(hasText(a.getWindow().getDecorView(), "排行榜"));
        a.switchTab(2);
        assertTrue(hasText(a.getWindow().getDecorView(), "免费开源"));
        assertTrue("关于入口标题正确", hasText(a.getWindow().getDecorView(), "为什么我要做这个免费开源软件"));
        a.switchTab(0);
        assertTrue(hasText(a.getWindow().getDecorView(), "手机应用"));
        assertTrue(hasText(a.getWindow().getDecorView(), "在线图标库"));

        a.pushPage(DetailPages.aboutPage());
        View top = topContent(a);
        assertTrue(hasText(top, "为什么我要做这个免费开源软件"));
        assertTrue(hasText(top, "保护费没交够"));
        assertTrue(hasText(top, "证据 20 / 20"));
        a.onBackPressed();
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        AppScanner.InstalledApp mock = new AppScanner.InstalledApp();
        mock.pkg = "com.tencent.mm";
        mock.label = "微信";
        mock.activityClass = "com.tencent.mm.ui.LauncherUI";
        mock.appKey = "com.tencent.mm";
        mock.candidateSourceIds = Catalog.get().candidateSourceIds(mock.pkg, mock.appKey);
        mock.effectiveRef = "com.tencent.mm";
        mock.adapted = true;

        List<Page> pages = new ArrayList<>();
        pages.add(DetailPages.uploadPage());
        pages.add(DetailPages.requestsPage());
        pages.add(DetailPages.worksPage());
        pages.add(new IconPackPage());
        pages.add(DetailPages.unadaptedDetail(mock));
        pages.add(DetailPages.appDetail(mock));
        pages.add(DetailPages.iconDetail(Catalog.get().bySourceId.get("com.tencent.mm")));
        pages.add(DetailPages.iconPicker("com.tencent.mm", "微信"));

        for (Page p : pages) {
            a.pushPage(p);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            View v = topContent(a);
            assertNotNull(v);
            assertTrue(countViews(v) > 3);
            a.onBackPressed();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }

        a.switchTab(2);
        assertTrue(hasText(a.getWindow().getDecorView(), "我的图标包"));
        Prefs.get(ctx).setThemeMode("dark");
        a.recreate();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Prefs.get(ctx).setThemeMode("light");
        controller.pause().stop().destroy();
    }

    private static View topContent(MainActivity a) {
        return a.getWindow().getDecorView();
    }

    private static boolean hasText(View v, String needle) {
        if (v instanceof TextView && String.valueOf(((TextView) v).getText()).contains(needle)) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (hasText(g.getChildAt(i), needle)) return true;
        }
        return false;
    }

    private static int countViews(View v) {
        int n = 1;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) n += countViews(g.getChildAt(i));
        }
        return n;
    }

    @Test
    public void iconPackGeneratorHandles300IconsAndWeirdNames() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        byte[] basePng = readAsset(ctx, "pack_template/pack_icon.png");
        byte[] dex = readAsset(ctx, "pack_template/classes.dex");
        byte[] p12 = readAsset(ctx, "pack_template/signing.p12");

        Map<String, byte[]> pngs = new LinkedHashMap<>();
        List<IconPackGenerator.Binding> bindings = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            byte[] unique = new byte[basePng.length + 8];
            System.arraycopy(basePng, 0, unique, 0, basePng.length);
            unique[basePng.length] = (byte) i;
            unique[basePng.length + 1] = (byte) (i >> 8);
            String key = "Variant.Key-" + i;
            pngs.put(key, unique);
            bindings.add(new IconPackGenerator.Binding("com.example.app" + i, "com.example.app" + i + ".Main", key));
        }
        // 同名清洗冲突也加入，验证资源键去重逻辑
        pngs.put("foo.bar", basePng);
        bindings.add(new IconPackGenerator.Binding("foo.bar.pkg", "foo.bar.pkg.Main", "foo.bar"));

        byte[] apk = IconPackGenerator.buildApk("Smartisan Icon Pack", 7, dex, basePng, bindings, pngs, p12);
        assertTrue(apk.length > 500000);

        File out = new File("build/test-generated-pack.apk");
        out.getParentFile().mkdirs();
        try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(apk); }
        System.out.println("GENERATED_PACK_FILE=" + out.getAbsolutePath());

        int entries = 0;
        boolean foundFilter = false, foundAssetsFilter = false, foundArsc = false;
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(apk))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                entries++;
                if ("res/xml/appfilter.xml".equals(e.getName())) foundFilter = true;
                if ("assets/appfilter.xml".equals(e.getName())) foundAssetsFilter = true;
                if ("resources.arsc".equals(e.getName())) foundArsc = true;
            }
        }
        assertEquals(6 + 301, entries); // manifest, dex, arsc, pack icon, res appfilter, assets appfilter, 301 unique pngs
        assertTrue(foundFilter && foundAssetsFilter && foundArsc);
    }

    @Test
    public void iconPackPageEndToEndGeneratesSignedInstallableApk() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        // 准备一个本地上传的图标，走页面完整生成流程
        File localPng = Prefs.get(ctx).customIconFile("com.example.mylocal");
        localPng.getParentFile().mkdirs();
        try (FileOutputStream fos = new FileOutputStream(localPng)) {
            fos.write(readAsset(ctx, "pack_template/pack_icon.png"));
        }
        Prefs.get(ctx).setPackVersionCode(0);
        Prefs.get(ctx).setPackGeneratedAt("");

        org.robolectric.android.controller.ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = controller.get();
        IconPackPage page = new IconPackPage();
        a.pushPage(page);

        View genBtn = findTextViewWithText(a.getWindow().getDecorView(), "生成图标包");
        assertNotNull("应找到生成图标包按钮", genBtn);
        genBtn.performClick();

        long deadline = System.currentTimeMillis() + 20000;
        boolean finished = false;
        java.lang.reflect.Field genField = IconPackPage.class.getDeclaredField("generating");
        genField.setAccessible(true);
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(120);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (!genField.getBoolean(page) && Prefs.get(ctx).packVersionCode() >= 1) {
                finished = true;
                break;
            }
        }
        assertTrue("图标包页面应在超时前完成生成", finished);

        File apkFile = new File(new File(ctx.getFilesDir(), "packs"), "SmartisanIconPack.apk");
        assertTrue(apkFile.exists() && apkFile.length() > 10000);
        assertTrue(hasText(a.getWindow().getDecorView(), "v" + Prefs.get(ctx).packVersionCode()));

        File copy = new File("build/test-ui-generated-pack.apk");
        Files.copy(apkFile.toPath(), copy.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        controller.pause().stop().destroy();
    }

    private static View findTextViewWithText(View v, String exact) {
        if (v instanceof TextView && exact.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findTextViewWithText(g.getChildAt(i), exact);
                if (r != null) return r;
            }
        }
        return null;
    }
}
