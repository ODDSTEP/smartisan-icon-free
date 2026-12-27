package com.oddstep.smartisaniconfree.pack;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/** Minimal STORED zip writer with 4-byte aligned data offsets (suitable for APK v2 signing). */
public final class PackZip {
    private static final class Item {
        String name;
        byte[] data;
        long crc;
        int localOffset;
        Item(String n, byte[] d) { name = n; data = d; CRC32 c = new CRC32(); c.update(d); crc = c.getValue(); }
    }

    private final List<Item> items = new ArrayList<>();
    public final ByteBuf body = new ByteBuf();

    public void add(String name, byte[] data) {
        Item it = new Item(name, data);
        it.localOffset = body.size();
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        // Compute alignment padding
        int baseEnd = body.size() + 30 + nameBytes.length;
        int r = (4 - (baseEnd % 4)) % 4;
        int extraTotal = 0;
        if (r != 0) {
            extraTotal = r;
            while (extraTotal < 4) extraTotal += 4;
        }
        int extraDataLen = extraTotal == 0 ? 0 : (extraTotal - 4);

        body.u32(0x04034b50);
        body.u16(20);          // version needed
        body.u16(0x0800);      // UTF-8 flag
        body.u16(0);           // method = STORED
        body.u16(0); body.u16(0x21); // time, date (1980-01-01 -> dos date 0x21)
        body.u32(it.crc);
        body.u32(data.length);
        body.u32(data.length);
        body.u16(nameBytes.length);
        body.u16(extraTotal);
        body.bytes(nameBytes);
        if (extraTotal > 0) {
            body.u16(0xD935); // alignment padding extra field id (arbitrary safe id)
            body.u16(extraDataLen);
            body.zeros(extraDataLen);
        }
        body.bytes(data);
        items.add(it);
    }

    public byte[] buildCentralDirectory() {
        ByteBuf cd = new ByteBuf();
        for (Item it : items) {
            byte[] nameBytes = it.name.getBytes(StandardCharsets.UTF_8);
            cd.u32(0x02014b50);
            cd.u16(20); cd.u16(20); cd.u16(0x0800); cd.u16(0);
            cd.u16(0); cd.u16(0x21);
            cd.u32(it.crc);
            cd.u32(it.data.length); cd.u32(it.data.length);
            cd.u16(nameBytes.length); cd.u16(0); cd.u16(0);
            cd.u16(0); cd.u16(0); cd.u32(0);
            cd.u32(it.localOffset);
            cd.bytes(nameBytes);
        }
        return cd.toByteArray();
    }

    public byte[] buildEocd(int cdSize, int cdOffset) {
        ByteBuf e = new ByteBuf();
        e.u32(0x06054b50);
        e.u16(0); e.u16(0);
        e.u16(items.size()); e.u16(items.size());
        e.u32(cdSize); e.u32(cdOffset);
        e.u16(0);
        return e.toByteArray();
    }

    public byte[] concatAll(byte[] cd, byte[] eocd) {
        ByteBuf all = new ByteBuf();
        all.bytes(body.toByteArray());
        all.bytes(cd);
        all.bytes(eocd);
        return all.toByteArray();
    }
}
