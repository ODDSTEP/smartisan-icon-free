package com.oddstep.smartisaniconfree.pack;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds a complete, self-contained, v2-signed icon pack APK on the fly. Pure Java (JCA only). */
public final class IconPackGenerator {

    public static final String PACK_PACKAGE = "com.oddstep.smartisaniconfree.pack";
    public static final String KEYSTORE_PASSWORD = "iconfree123";
    public static final String KEY_ALIAS = "iconpack";

    public static final class Binding {
        public final String packageName;
        public final String className;
        public final String drawableKey;
        public Binding(String pkg, String cls, String drawableKey) {
            this.packageName = pkg; this.className = cls; this.drawableKey = drawableKey;
        }
    }

    public static String sanitizeResourceName(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_') {
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append('_');
            }
        }
        String r = sb.toString();
        if (r.length() == 0) r = "icon";
        if (Character.isDigit(r.charAt(0))) r = "i_" + r;
        return r;
    }

    public static String drawableKeyFor(String sourceId) {
        return sanitizeResourceName(sourceId);
    }

    public static byte[] buildApk(
            String appLabel,
            int versionCode,
            byte[] dexBytes,
            byte[] iconPngBytes,
            List<Binding> bindings,
            Map<String, byte[]> drawablePngs,
            byte[] p12Bytes
    ) throws Exception {
        // 1. Load signing key
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(new ByteArrayInputStream(p12Bytes), KEYSTORE_PASSWORD.toCharArray());
        PrivateKey privateKey = (PrivateKey) ks.getKey(KEY_ALIAS, KEYSTORE_PASSWORD.toCharArray());
        Certificate cert = ks.getCertificate(KEY_ALIAS);
        byte[] certDer = cert.getEncoded();
        byte[] publicKeyDer = cert.getPublicKey().getEncoded();

        // 2. Map bindings -> resource-safe drawable keys; deduplicate PNGs by original key
        Map<String, String> sourceToResKey = new LinkedHashMap<>();
        Map<String, byte[]> resKeyToPng = new LinkedHashMap<>();
        // Always put pack_icon first
        int launcherIconRes = 0x7F010000; // drawable typeId=1, entry 0 reserved for ic_launcher

        List<String> orderedResKeys = new ArrayList<>();
        for (String srcKey : drawablePngs.keySet()) {
            String base = drawableKeyFor(srcKey);
            String rk = base;
            int suffix = 2;
            while (resKeyToPng.containsKey(rk) && !Arrays.equals(resKeyToPng.get(rk), drawablePngs.get(srcKey))) {
                rk = base + "_" + (suffix++);
            }
            if (!resKeyToPng.containsKey(rk)) {
                resKeyToPng.put(rk, drawablePngs.get(srcKey));
                orderedResKeys.add(rk);
            }
            sourceToResKey.put(srcKey, rk);
        }

        // 3. Build appfilter AXML + plain assets/appfilter.xml
        AxmlWriter filterXml = new AxmlWriter();
        filterXml.startElement("appfilter", new ArrayList<AxmlWriter.Attr>());
        StringBuilder plainXml = new StringBuilder();
        plainXml.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<appfilter>\n");

        for (Binding b : bindings) {
            String resKey = sourceToResKey.get(b.drawableKey);
            if (resKey == null) continue;
            String cls = (b.className == null || b.className.length() == 0) ? b.packageName : b.className;
            String comp = "ComponentInfo{" + b.packageName + "/" + cls + "}";
            List<AxmlWriter.Attr> attrs = new ArrayList<>();
            attrs.add(AxmlWriter.str("component", comp));
            attrs.add(AxmlWriter.str("drawable", resKey));
            filterXml.startElement("item", attrs);
            filterXml.endElement("item");
            plainXml.append("  <item component=\"").append(escapeXml(comp)).append("\" drawable=\"").append(resKey).append("\" />\n");
        }
        filterXml.endElement("appfilter");
        plainXml.append("</appfilter>\n");
        byte[] filterAxmlBytes = filterXml.build();
        byte[] plainXmlBytes = plainXml.toString().getBytes(StandardCharsets.UTF_8);

        // 4. Build AndroidManifest.xml AXML
        AxmlWriter manifest = new AxmlWriter();
        List<AxmlWriter.Attr> manAttrs = new ArrayList<>();
        manAttrs.add(AxmlWriter.androidInt("versionCode", versionCode));
        manAttrs.add(AxmlWriter.androidStr("versionName", "1.0." + versionCode));
        manAttrs.add(AxmlWriter.str("package", PACK_PACKAGE));
        manifest.startElement("manifest", manAttrs);

        List<AxmlWriter.Attr> sdkAttrs = new ArrayList<>();
        sdkAttrs.add(AxmlWriter.androidInt("minSdkVersion", 24));
        sdkAttrs.add(AxmlWriter.androidInt("targetSdkVersion", 28));
        manifest.startElement("uses-sdk", sdkAttrs);
        manifest.endElement("uses-sdk");

        List<AxmlWriter.Attr> appAttrs = new ArrayList<>();
        int stringAppNameResId = 0x7F030000; // string typeId=3, entry 0 app_name
        appAttrs.add(AxmlWriter.androidRef("label", stringAppNameResId));
        appAttrs.add(AxmlWriter.androidRef("icon", launcherIconRes));
        manifest.startElement("application", appAttrs);

        List<AxmlWriter.Attr> actAttrs = new ArrayList<>();
        actAttrs.add(AxmlWriter.androidStr("name", PACK_PACKAGE + ".MainActivity"));
        actAttrs.add(AxmlWriter.androidBool("exported", true));
        manifest.startElement("activity", actAttrs);

        String[][] filters = {
                {"android.intent.action.MAIN", "android.intent.category.LAUNCHER"},
                {"org.adw.launcher.THEMES", "android.intent.category.DEFAULT"},
                {"com.gau.go.launcherex.theme", "android.intent.category.DEFAULT"},
                {"com.novalauncher.THEME", "android.intent.category.DEFAULT"},
                {"com.novalauncher.THEME", "android.intent.category.LAUNCHER"},
                {"ch.deletescape.lawnchair.ICONPACK", "android.intent.category.DEFAULT"},
                {"app.lawnchair.icons.THEMED_ICON", "android.intent.category.DEFAULT"},
                {"com.motorola.launcher.ACTION_ICON_PACK", "android.intent.category.DEFAULT"},
                {"com.motorola.launcher3.ICON_PACK_CHANGED", "android.intent.category.DEFAULT"},
                {"com.anddoes.launcher.THEME", "android.intent.category.DEFAULT"}
        };
        for (String[] f : filters) {
            List<AxmlWriter.Attr> ai = new ArrayList<>();
            ai.add(AxmlWriter.androidStr("name", f[0]));
            manifest.startElement("intent-filter", new ArrayList<AxmlWriter.Attr>());
            manifest.startElement("action", ai);
            manifest.endElement("action");
            List<AxmlWriter.Attr> ci = new ArrayList<>();
            ci.add(AxmlWriter.androidStr("name", f[1]));
            manifest.startElement("category", ci);
            manifest.endElement("category");
            manifest.endElement("intent-filter");
        }
        manifest.endElement("activity");
        manifest.endElement("application");
        manifest.endElement("manifest");
        byte[] manifestBytes = manifest.build();

        // 5. Build resources.arsc
        ArscWriter arsc = new ArscWriter();
        arsc.addType(1, "drawable");
        arsc.addType(2, "xml");
        arsc.addType(3, "string");
        arsc.addEntry(1, new ArscWriter.Entry("ic_launcher", "res/drawable/ic_launcher.png", 0x03));
        for (String rk : orderedResKeys) {
            arsc.addEntry(1, new ArscWriter.Entry(rk, "res/drawable/" + rk + ".png", 0x03));
        }
        arsc.addEntry(2, new ArscWriter.Entry("appfilter", "res/xml/appfilter.xml", 0x03));
        arsc.addEntry(3, new ArscWriter.Entry("app_name", appLabel, 0x03));
        byte[] arscBytes = arsc.build(PACK_PACKAGE);

        // Verify our assumed fixed resource IDs match
        if (arsc.resId(1, "ic_launcher") != launcherIconRes) {
            throw new IllegalStateException("Unexpected launcher icon resId: " + Integer.toHexString(arsc.resId(1, "ic_launcher")));
        }
        if (arsc.resId(3, "app_name") != stringAppNameResId) {
            throw new IllegalStateException("Unexpected app_name resId");
        }

        // 6. Pack zip (all STORED, 4-byte aligned)
        PackZip zip = new PackZip();
        zip.add("AndroidManifest.xml", manifestBytes);
        zip.add("classes.dex", dexBytes);
        zip.add("resources.arsc", arscBytes);
        zip.add("res/drawable/ic_launcher.png", iconPngBytes);
        zip.add("res/xml/appfilter.xml", filterAxmlBytes);
        for (String rk : orderedResKeys) {
            zip.add("res/drawable/" + rk + ".png", resKeyToPng.get(rk));
        }
        zip.add("assets/appfilter.xml", plainXmlBytes);

        byte[] body = zip.body.toByteArray();
        byte[] cd = zip.buildCentralDirectory();
        byte[] eocd = zip.buildEocd(cd.length, body.length);
        return V2Signer.buildSignedApk(body, cd, eocd, privateKey, certDer, publicKeyDer);
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
