package com.yuel.app.core.yec;

import java.nio.charset.StandardCharsets;

/** 分块对齐完整性摘要：4KB 分块逐块 SHA-256，fail-closed 校验。 */
public final class YecIntegrity {
    public static final int CHUNK = 4096;

    private YecIntegrity() {}

    public static String digest(byte[] data) {
        if (data == null) return "";
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (int off = 0; off < data.length; off += CHUNK) {
            int end = Math.min(data.length, off + CHUNK);
            byte[] part = new byte[end - off];
            System.arraycopy(data, off, part, 0, part.length);
            sb.append(YecCipher.hex(YecCipher.sha256(part)));
            n++;
        }
        return n + ":" + YecCipher.hex(YecCipher.sha256(sb.toString().getBytes(StandardCharsets.UTF_8)));
    }

    public static boolean verify(byte[] data, String digest) {
        if (data == null || digest == null || digest.isEmpty()) return false;
        String d = digest(data);
        return d.equals(digest);
    }

    public static boolean kat() {
        byte[] a = new byte[CHUNK + 17];
        for (int i = 0; i < a.length; i++) a[i] = (byte) (i % 251);
        String d = digest(a);
        if (!verify(a, d) || verify(a, d + "0")) return false;
        a[a.length - 1] ^= 1;
        return !verify(a, d);
    }

    public static String status() { return "YecIntegrity · 分块 " + CHUNK + "B · SHA-256 逐块 + 总摘要"; }
}
