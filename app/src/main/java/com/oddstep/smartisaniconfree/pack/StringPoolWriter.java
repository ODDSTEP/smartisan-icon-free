package com.oddstep.smartisaniconfree.pack;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** UTF-16LE Android ResStringPool writer. */
public final class StringPoolWriter {
    private final List<String> strings = new ArrayList<>();
    private final Map<String, Integer> indexMap = new LinkedHashMap<>();

    public int indexOf(String s) {
        Integer i = indexMap.get(s);
        if (i != null) return i;
        int idx = strings.size();
        strings.add(s);
        indexMap.put(s, idx);
        return idx;
    }

    public int add(String s) {
        return indexOf(s);
    }

    public int count() {
        return strings.size();
    }

    public List<String> all() {
        return strings;
    }

    public byte[] buildChunk() {
        byte[][] encoded = new byte[strings.size()][];
        int offsetsPos = 28;
        int offsetsSize = strings.size() * 4;
        ByteArrayOutputStream strData = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < strings.size(); i++) {
            offsets.add(strData.size());
            String s = strings.get(i);
            byte[] raw = s.getBytes(StandardCharsets.UTF_16LE);
            ByteBuf bb = new ByteBuf();
            int charLen = s.length();
            if (charLen < 0x8000) {
                bb.u16(charLen);
            } else {
                bb.u16(0x8000 | (charLen >>> 16));
                bb.u16(charLen & 0xFFFF);
            }
            bb.bytes(raw);
            bb.u16(0);
            byte[] b = bb.toByteArray();
            strData.write(b, 0, b.length);
        }
        int strStart = offsetsPos + offsetsSize;
        int unpadded = strStart + strData.size();
        int totalSize = (unpadded + 3) & ~3;

        ByteBuf head = new ByteBuf();
        head.u16(0x0001); // RES_STRING_POOL_TYPE
        head.u16(28);     // headerSize
        head.u32(totalSize);
        head.u32(strings.size());
        head.u32(0);      // styleCount
        head.u32(0);      // flags = UTF-16
        head.u32(strStart);
        head.u32(0);      // stylesStart
        for (int o : offsets) head.u32(o);
        byte[] data = strData.toByteArray();
        head.bytes(data);
        head.zeros(totalSize - unpadded);
        return head.toByteArray();
    }
}
