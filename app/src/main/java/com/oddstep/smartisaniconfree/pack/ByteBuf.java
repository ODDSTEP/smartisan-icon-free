package com.oddstep.smartisaniconfree.pack;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Little-endian byte buffer helper. Pure Java (no Android deps). */
public final class ByteBuf {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    public int size() {
        return out.size();
    }

    public ByteBuf u8(int v) {
        out.write(v & 0xFF);
        return this;
    }

    public ByteBuf u16(int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        return this;
    }

    public ByteBuf u32(long v) {
        out.write((int) (v & 0xFF));
        out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF));
        out.write((int) ((v >>> 24) & 0xFF));
        return this;
    }

    public ByteBuf bytes(byte[] b) {
        out.write(b, 0, b.length);
        return this;
    }

    public ByteBuf zeros(int n) {
        for (int i = 0; i < n; i++) out.write(0);
        return this;
    }

    public ByteBuf utf16leFixed(String s, int byteLen) {
        byte[] raw = s.getBytes(StandardCharsets.UTF_16LE);
        int n = Math.min(raw.length, byteLen - 2);
        out.write(raw, 0, n);
        zeros(byteLen - n);
        return this;
    }

    public ByteBuf align4() {
        while ((out.size() % 4) != 0) out.write(0);
        return this;
    }

    public byte[] toByteArray() {
        return out.toByteArray();
    }
}
