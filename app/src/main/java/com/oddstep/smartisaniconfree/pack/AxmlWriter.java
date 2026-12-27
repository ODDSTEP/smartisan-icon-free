package com.oddstep.smartisaniconfree.pack;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Binary Android XML (AXML) writer. */
public final class AxmlWriter {
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    // android attr resource IDs (from AOSP public.xml / AAPT2 output)
    public static final int ATTR_LABEL = 0x01010001;
    public static final int ATTR_ICON = 0x01010002;
    public static final int ATTR_NAME = 0x01010003;
    public static final int ATTR_EXPORTED = 0x01010010;
    public static final int ATTR_MIN_SDK = 0x0101020C;
    public static final int ATTR_VERSION_CODE = 0x0101021B;
    public static final int ATTR_VERSION_NAME = 0x0101021C;
    public static final int ATTR_TARGET_SDK = 0x01010270;

    private static final String[] POOL_ORDER = {
            "label", "icon", "name", "exported", "minSdkVersion", "versionCode", "versionName", "targetSdkVersion"
    };
    private static final int[] POOL_IDS = {
            ATTR_LABEL, ATTR_ICON, ATTR_NAME, ATTR_EXPORTED, ATTR_MIN_SDK, ATTR_VERSION_CODE, ATTR_VERSION_NAME, ATTR_TARGET_SDK
    };

    public static final class Attr {
        final String ns;
        final String name;
        final String raw;
        final int type;
        final int data;

        private Attr(String ns, String name, String raw, int type, int data) {
            this.ns = ns; this.name = name; this.raw = raw; this.type = type; this.data = data;
        }
    }

    public static Attr str(String name, String value) {
        return new Attr(null, name, value, 0x03, 0);
    }

    public static Attr androidStr(String name, String value) {
        return new Attr(ANDROID_NS, name, value, 0x03, 0);
    }

    public static Attr androidInt(String name, int value) {
        return new Attr(ANDROID_NS, name, null, 0x10, value);
    }

    public static Attr androidBool(String name, boolean value) {
        return new Attr(ANDROID_NS, name, null, 0x12, value ? 0xFFFFFFFF : 0);
    }

    public static Attr androidRef(String name, int resId) {
        return new Attr(ANDROID_NS, name, null, 0x01, resId);
    }

    private static final class Elem {
        String name;
        boolean start;
        List<Attr> attrs;
        Elem(String name, boolean start, List<Attr> attrs) {
            this.name = name; this.start = start; this.attrs = attrs;
        }
    }

    private final StringPoolWriter pool = new StringPoolWriter();
    private final List<Elem> events = new ArrayList<>();
    private boolean hasAndroidAttr = false;

    public AxmlWriter() {
        // Pre-register resource-mapped strings at indices 0..7 in exact POOL_IDS order.
        for (String s : POOL_ORDER) pool.add(s);
        pool.add(ANDROID_NS);
    }

    public void startElement(String name, List<Attr> attrs) {
        events.add(new Elem(name, true, attrs));
        pool.add(name);
        for (Attr a : attrs) {
            pool.add(a.name);
            if (a.raw != null) pool.add(a.raw);
            if (a.ns != null) hasAndroidAttr = true;
        }
    }

    public void endElement(String name) {
        events.add(new Elem(name, false, null));
        pool.add(name);
    }

    public byte[] build() {
        StringPoolWriter localPool = pool;
        byte[] spChunk = localPool.buildChunk();
        List<byte[]> body = new ArrayList<>();
        // Resource map chunk (must immediately follow string pool per AOSP convention)
        if (hasAndroidAttr) {
            ByteBuf rm = new ByteBuf();
            int rmSize = 8 + POOL_IDS.length * 4;
            rm.u16(0x0180);
            rm.u16(8);
            rm.u32(rmSize);
            for (int id : POOL_IDS) rm.u32(id);
            body.add(rm.toByteArray());
        }
        // Start namespace (ResXMLTree_namespaceExt: prefix then uri, relative to node start at +16)
        ByteBuf nsStart = new ByteBuf();
        nsStart.u16(0x0100); nsStart.u16(16); nsStart.u32(24);
        nsStart.u32(1); nsStart.u32(0xFFFFFFFFL);
        nsStart.u32(localPool.indexOf("android")); nsStart.u32(localPool.indexOf(ANDROID_NS));
        body.add(nsStart.toByteArray());

        for (Elem e : events) {
            if (e.start) {
                ByteBuf b = new ByteBuf();
                int size = 36 + e.attrs.size() * 20;
                b.u16(0x0102); b.u16(16); b.u32(size); // headerSize = sizeof(ResXMLTree_node) = 16
                b.u32(1); b.u32(0xFFFFFFFFL); // lineNumber, comment
                b.u32(0xFFFFFFFFL);           // ns = null for element name
                b.u32(localPool.indexOf(e.name));
                b.u16(20);                    // attributeStart from start of attrExt (node + 16)
                b.u16(20);                    // attributeSize
                b.u16(e.attrs.size());
                b.u16(0); b.u16(0); b.u16(0); // idIndex, classIndex, styleIndex
                for (Attr a : e.attrs) {
                    b.u32(a.ns == null ? 0xFFFFFFFFL : localPool.indexOf(ANDROID_NS));
                    b.u32(localPool.indexOf(a.name));
                    int rawIdx = a.raw != null ? localPool.indexOf(a.raw) : 0xFFFFFFFF;
                    b.u32(rawIdx);
                    b.u16(8); b.u8(0); b.u8(a.type);
                    b.u32(a.type == 0x03 && a.raw != null ? localPool.indexOf(a.raw) : a.data);
                }
                body.add(b.toByteArray());
            } else {
                ByteBuf b = new ByteBuf();
                b.u16(0x0103); b.u16(16); b.u32(24);
                b.u32(1); b.u32(0xFFFFFFFFL);
                b.u32(0xFFFFFFFFL);
                b.u32(localPool.indexOf(e.name));
                body.add(b.toByteArray());
            }
        }
        // End namespace
        ByteBuf nsEnd = new ByteBuf();
        nsEnd.u16(0x0101); nsEnd.u16(16); nsEnd.u32(24);
        nsEnd.u32(1); nsEnd.u32(0xFFFFFFFFL);
        nsEnd.u32(localPool.indexOf("android")); nsEnd.u32(localPool.indexOf(ANDROID_NS));
        body.add(nsEnd.toByteArray());

        // CRITICAL: build string pool AFTER all strings have been added.
        spChunk = localPool.buildChunk();

        int totalBody = 0;
        for (byte[] b : body) totalBody += b.length;
        ByteBuf out = new ByteBuf();
        out.u16(0x0003); out.u16(8); out.u32(8 + spChunk.length + totalBody);
        out.bytes(spChunk);
        for (byte[] b : body) out.bytes(b);
        return out.toByteArray();
    }
}
