package com.oddstep.smartisaniconfree.pack;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal binary resources.arsc writer for drawable, xml and string types. */
public final class ArscWriter {

    public static final class Entry {
        public final String key;
        public final String valuePath; // e.g. res/drawable/xxx.png, or literal text for string type
        public final int valueType;    // 0x03 string (valuePath is global pool str idx), 0x01 ref
        public Entry(String key, String valuePath, int valueType) {
            this.key = key; this.valuePath = valuePath; this.valueType = valueType;
        }
    }

    private static final class TypeGroup {
        int typeId;
        String typeName;
        List<Entry> entries = new ArrayList<>();
        TypeGroup(int id, String name) { this.typeId = id; this.typeName = name; }
    }

    private final List<TypeGroup> groups = new ArrayList<>();

    public int addType(int typeId, String typeName) {
        groups.add(new TypeGroup(typeId, typeName));
        return typeId;
    }

    public void addEntry(int typeId, Entry e) {
        for (TypeGroup g : groups) {
            if (g.typeId == typeId) { g.entries.add(e); return; }
        }
        throw new IllegalArgumentException("Unknown typeId " + typeId);
    }

    public int entryIndex(int typeId, String key) {
        for (TypeGroup g : groups) {
            if (g.typeId == typeId) {
                for (int i = 0; i < g.entries.size(); i++) {
                    if (g.entries.get(i).key.equals(key)) return i;
                }
            }
        }
        return -1;
    }

    public int resId(int typeId, String key) {
        int idx = entryIndex(typeId, key);
        return 0x7F000000 | (typeId << 16) | idx;
    }

    public byte[] build(String packageName) {
        // Global value string pool: label text, file paths, string values
        StringPoolWriter globalPool = new StringPoolWriter();
        StringPoolWriter typePool = new StringPoolWriter();
        for (TypeGroup g : groups) typePool.add(g.typeName);

        StringPoolWriter keyPool = new StringPoolWriter();
        Map<String, Integer> keyIndex = new LinkedHashMap<>();
        for (TypeGroup g : groups) {
            for (Entry e : g.entries) {
                if (!keyIndex.containsKey(e.key)) {
                    keyIndex.put(e.key, keyPool.add(e.key));
                }
            }
        }

        List<byte[]> typeChunks = new ArrayList<>();
        for (TypeGroup g : groups) {
            int n = g.entries.size();
            // typeSpec
            ByteBuf spec = new ByteBuf();
            int specSize = 16 + n * 4;
            spec.u16(0x0202); spec.u16(16); spec.u32(specSize);
            spec.u8(g.typeId); spec.u8(0); spec.u16(0); spec.u32(n);
            for (int i = 0; i < n; i++) spec.u32(0);
            typeChunks.add(spec.toByteArray());

            // ResTable_type with headerSize = 84 (config size 64)
            int headerSize = 84;
            int offsetsSize = n * 4;
            int entriesStart = headerSize + offsetsSize;
            int chunkSize = entriesStart + n * 16;
            ByteBuf t = new ByteBuf();
            t.u16(0x0201); t.u16(headerSize); t.u32(chunkSize);
            t.u8(g.typeId); t.u8(0); t.u16(0);
            t.u32(n);
            t.u32(entriesStart);
            // config: size=64, rest zeros
            t.u32(64);
            t.zeros(60);
            // offsets
            for (int i = 0; i < n; i++) t.u32(i * 16);
            // entries + values
            for (Entry e : g.entries) {
                t.u16(8); t.u16(0); t.u32(keyPool.indexOf(e.key));
                t.u16(8); t.u8(0); t.u8(e.valueType);
                if (e.valueType == 0x03) {
                    t.u32(globalPool.indexOf(e.valuePath));
                } else {
                    t.u32(Integer.parseInt(e.valuePath) & 0xFFFFFFFFL);
                }
            }
            typeChunks.add(t.toByteArray());
        }

        byte[] globalChunk = globalPool.buildChunk();
        byte[] typeChunkBytes = typePool.buildChunk();
        byte[] keyChunkBytes = keyPool.buildChunk();

        int innerSize = typeChunkBytes.length + keyChunkBytes.length;
        for (byte[] b : typeChunks) innerSize += b.length;
        int pkgHeaderSize = 288;
        int pkgSize = pkgHeaderSize + innerSize;

        ByteBuf pkg = new ByteBuf();
        pkg.u16(0x0200); pkg.u16(pkgHeaderSize); pkg.u32(pkgSize);
        pkg.u32(0x7F); // package id
        pkg.utf16leFixed(packageName, 256); // +12..+268
        pkg.u32(pkgHeaderSize);             // typeStrings offset (+268)
        pkg.u32(groups.size());             // lastPublicType (+272)
        pkg.u32(pkgHeaderSize + typeChunkBytes.length); // keyStrings offset (+276)
        pkg.u32(keyPool.count());           // lastPublicKey (+280)
        pkg.u32(0);                         // typeIdOffset (+284)
        pkg.bytes(typeChunkBytes);
        pkg.bytes(keyChunkBytes);
        for (byte[] b : typeChunks) pkg.bytes(b);

        byte[] pkgBytes = pkg.toByteArray();
        int totalSize = 12 + globalChunk.length + pkgBytes.length;
        ByteBuf out = new ByteBuf();
        out.u16(0x0002); out.u16(12); out.u32(totalSize);
        out.u32(1); // packageCount
        out.bytes(globalChunk);
        out.bytes(pkgBytes);
        return out.toByteArray();
    }
}
