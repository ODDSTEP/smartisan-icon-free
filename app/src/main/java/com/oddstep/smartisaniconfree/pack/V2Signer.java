package com.oddstep.smartisaniconfree.pack;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.ArrayList;
import java.util.List;

/** APK Signature Scheme v2 signer (RSASSA-PKCS1-v1_5 with SHA-256, ID 0x0103). */
public final class V2Signer {
    private static final int SIG_ALG_RSA_PKCS1_SHA256 = 0x0103;
    private static final int V2_BLOCK_ID = 0x7109871a;
    private static final int CHUNK_SIZE = 1024 * 1024;

    private static byte[] lengthPrefixed(byte[]... parts) {
        ByteBuf b = new ByteBuf();
        int len = 0;
        for (byte[] p : parts) len += p.length;
        b.u32(len);
        for (byte[] p : parts) b.bytes(p);
        return b.toByteArray();
    }

    private static byte[] le32(int v) {
        ByteBuf b = new ByteBuf();
        b.u32(v);
        return b.toByteArray();
    }

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static byte[] concat(byte[]... parts) {
        ByteBuf b = new ByteBuf();
        for (byte[] p : parts) b.bytes(p);
        return b.toByteArray();
    }

    private static byte[] computeTopDigest(List<byte[]> sections) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        List<byte[]> chunkDigests = new ArrayList<>();
        for (byte[] section : sections) {
            int pos = 0;
            while (pos < section.length) {
                int len = Math.min(CHUNK_SIZE, section.length - pos);
                md.reset();
                md.update((byte) 0xA5);
                md.update(le32(len));
                md.update(section, pos, len);
                chunkDigests.add(md.digest());
                pos += len;
            }
        }
        md.reset();
        md.update((byte) 0x5A);
        md.update(le32(chunkDigests.size()));
        for (byte[] d : chunkDigests) md.update(d);
        return md.digest();
    }

    /**
     * @param bodyBeforeCd all zip bytes before Central Directory
     * @param centralDir central directory bytes
     * @param eocdTemplate 22-byte EOCD (its cdOffset field will be patched)
     */
    public static byte[] buildSignedApk(byte[] bodyBeforeCd, byte[] centralDir, byte[] eocdTemplate,
                                        PrivateKey privateKey, byte[] certDer, byte[] publicKeyDer) throws Exception {
        // First estimate signing block size to compute final CD offset inside EOCD (chicken-and-egg fixed by size iteration).
        byte[] eocdGuess = eocdTemplate.clone();
        int eocdOffsetPos = 16;
        int cdOffsetUnsigned = bodyBeforeCd.length;

        byte[] publicKey = publicKeyDer;

        byte[] signedData;
        byte[] signatures;
        byte[] signerBlock;
        int prevBlockLen = -1;
        int cdOffsetFinal = cdOffsetUnsigned;

        for (int iter = 0; iter < 4; iter++) {
            // Per APK Signature Scheme v2: when hashing EOCD, its CD start offset field points to start of APK Signing Block.
            eocdGuess = eocdTemplate.clone();
            putU32Le(eocdGuess, eocdOffsetPos, cdOffsetUnsigned);
            byte[] topDigest = computeTopDigest(java.util.Arrays.asList(bodyBeforeCd, centralDir, eocdGuess));

            // digests sequence: lp( lp( algId(4) + lp(digest) ) )
            byte[] digestElem = concat(le32(SIG_ALG_RSA_PKCS1_SHA256), lengthPrefixed(topDigest));
            byte[] digestsSeq = lengthPrefixed(digestElem);
            byte[] certSeq = lengthPrefixed(certDer);
            byte[] addAttrsSeq = new byte[0]; // 0 additional attributes -> u32(0)
            signedData = concat(
                    lengthPrefixed(digestsSeq),
                    lengthPrefixed(certSeq),
                    lengthPrefixed(addAttrsSeq)
            );

            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(privateKey);
            signer.update(signedData);
            byte[] sigBytes = signer.sign();

            byte[] sigElem = concat(le32(SIG_ALG_RSA_PKCS1_SHA256), lengthPrefixed(sigBytes));
            signatures = lengthPrefixed(sigElem);
            signerBlock = concat(
                    lengthPrefixed(signedData),
                    lengthPrefixed(signatures),
                    lengthPrefixed(publicKey)
            );

            // APK Signing Block: uint64 size (= pairs + trailing size(8) + magic(16), EXCLUDING leading uint64)
            byte[] v2PairValue = lengthPrefixed(lengthPrefixed(signerBlock)); // lp( sequence of lp(signer) )
            ByteBuf entryBuf = new ByteBuf();
            entryBuf.u32(4 + v2PairValue.length); // uint64 entry length low = ID(4) + value length
            entryBuf.u32(0);
            entryBuf.u32(V2_BLOCK_ID);
            entryBuf.bytes(v2PairValue);
            byte[] entryBytes = entryBuf.toByteArray();
            int sizeValue = entryBytes.length + 8 + 16;
            ByteBuf block = new ByteBuf();
            block.u32(sizeValue); block.u32(0);
            block.bytes(entryBytes);
            block.u32(sizeValue); block.u32(0);
            block.bytes("APK Sig Block 42".getBytes("US-ASCII"));
            byte[] blockBytes = block.toByteArray();

            if (blockBytes.length == prevBlockLen) {
                ByteBuf out = new ByteBuf();
                out.bytes(bodyBeforeCd);
                out.bytes(blockBytes);
                out.bytes(centralDir);
                byte[] finalEocd = eocdTemplate.clone();
                putU32Le(finalEocd, eocdOffsetPos, bodyBeforeCd.length + blockBytes.length);
                out.bytes(finalEocd);
                return out.toByteArray();
            }
            prevBlockLen = blockBytes.length;
            cdOffsetFinal = bodyBeforeCd.length + blockBytes.length;
        }
        throw new IllegalStateException("Failed to converge APK signing block size");
    }

    private static byte[] getPublicKeyDer(PrivateKey privateKey) throws Exception {
        if (privateKey instanceof java.security.interfaces.RSAPrivateCrtKey) {
            java.security.interfaces.RSAPrivateCrtKey rk = (java.security.interfaces.RSAPrivateCrtKey) privateKey;
            java.security.KeyFactory kf = java.security.KeyFactory.getInstance("RSA");
            java.security.spec.RSAPublicKeySpec spec = new java.security.spec.RSAPublicKeySpec(rk.getModulus(), rk.getPublicExponent());
            return kf.generatePublic(spec).getEncoded();
        }
        throw new IllegalArgumentException("Only RSA keys supported for icon pack signing");
    }

    private static void putU32Le(byte[] arr, int pos, int val) {
        arr[pos] = (byte) (val & 0xFF);
        arr[pos + 1] = (byte) ((val >>> 8) & 0xFF);
        arr[pos + 2] = (byte) ((val >>> 16) & 0xFF);
        arr[pos + 3] = (byte) ((val >>> 24) & 0xFF);
    }
}
