package com.yuel.app.core.yec;

import android.util.Base64;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** AES-256-GCM 逐包封装 + HKDF-SHA256 派生 + 域分离 AAD。零第三方依赖。 */
public final class YecCipher {
    public static final int TAG_BITS = 128, NONCE_LEN = 12, KEY_LEN = 32;
    private static final SecureRandom RND = new SecureRandom();
    private static final byte VERSION = 1;

    private YecCipher() {}

    public static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int len) {
        try {
            byte[] s = salt == null ? new byte[32] : salt;
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(s, "HmacSHA256"));
            byte[] prk = m.doFinal(ikm);
            byte[] out = new byte[len], t = new byte[0];
            int off = 0;
            for (int i = 1; off < len; i++) {
                m.init(new SecretKeySpec(prk, "HmacSHA256"));
                m.update(t); m.update(info == null ? new byte[0] : info); m.update((byte) i);
                t = m.doFinal();
                int take = Math.min(t.length, len - off);
                System.arraycopy(t, 0, out, off, take);
                off += take;
            }
            return out;
        } catch (Exception e) { return new byte[0]; }
    }

    /** 对端身份排序，AAD 与收发方向无关 */
    public static String canonical(String a, String b) {
        String x = a == null ? "" : a, y = b == null ? "" : b;
        return x.compareTo(y) <= 0 ? x + "|" + y : y + "|" + x;
    }

    private static byte[] aad(String domain, String from, String to, long seq, byte[] nonce) {
        return (domain + "|" + canonical(from, to) + "|" + seq + "|" + hex(nonce))
                .getBytes(StandardCharsets.UTF_8);
    }

    public static String seal(String domain, byte[] key, long seq, String from, String to, String plain) {
        if (key == null || key.length != KEY_LEN || plain == null) return null;
        try {
            byte[] nonce = new byte[NONCE_LEN]; RND.nextBytes(nonce);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            c.updateAAD(aad(domain, from, to, seq, nonce));
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            ByteBuffer b = ByteBuffer.allocate(1 + 8 + NONCE_LEN + ct.length);
            b.put(VERSION); b.putLong(seq); b.put(nonce); b.put(ct);
            return Base64.encodeToString(b.array(), Base64.NO_WRAP);
        } catch (Exception e) { return null; }
    }

    /** 返回序号（供防重放窗口使用）；解封失败返回 -1 */
    public static long openSeq(String domain, byte[] key, String from, String to, String token) {
        if (token == null) return -1;
        try {
            byte[] raw = Base64.decode(token, Base64.NO_WRAP);
            if (raw.length < 1 + 8 + NONCE_LEN + 16) return -1;
            ByteBuffer b = ByteBuffer.wrap(raw);
            if (b.get() != VERSION) return -1;
            long seq = b.getLong();
            byte[] nonce = new byte[NONCE_LEN]; b.get(nonce);
            byte[] ct = new byte[b.remaining()]; b.get(ct);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            c.updateAAD(aad(domain, from, to, seq, nonce));
            byte[] pt = c.doFinal(ct);
            LAST_OPEN = new String(pt, StandardCharsets.UTF_8);
            return seq;
        } catch (Exception e) { LAST_OPEN = null; return -1; }
    }

    private static volatile String LAST_OPEN = null;
    public static String lastOpen() { return LAST_OPEN; }

    public static String open(String domain, byte[] key, String from, String to, String token) {
        LAST_OPEN = null;
        return openSeq(domain, key, from, to, token) < 0 ? null : LAST_OPEN;
    }

    public static boolean cipherKat() {
        byte[] key = hkdf("kat-ikm".getBytes(StandardCharsets.UTF_8),
                "kat-salt".getBytes(StandardCharsets.UTF_8),
                "kat-info".getBytes(StandardCharsets.UTF_8), KEY_LEN);
        String t = seal("msg", key, 7L, "a", "b", "KAT-PLAINTEXT");
        String p = open("msg", key, "b", "a", t);
        return p != null && p.equals("KAT-PLAINTEXT");
    }

    /** RFC 5869 精神下的固定向量自洽校验（同输入同输出、异盐异输出） */
    public static boolean kat() {
        byte[] ikm = "yuel-yec-ikm".getBytes(StandardCharsets.UTF_8);
        byte[] salt = "yuel-yec-salt".getBytes(StandardCharsets.UTF_8);
        byte[] info = "yuel-yec-info".getBytes(StandardCharsets.UTF_8);
        byte[] a = hkdf(ikm, salt, info, 32), b = hkdf(ikm, salt, info, 32);
        byte[] c = hkdf(ikm, "other-salt".getBytes(StandardCharsets.UTF_8), info, 32);
        return a.length == 32 && Arrays.equals(a, b) && !Arrays.equals(a, c)
                && canonical("b", "a").equals("a|b");
    }

    public static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x & 0xff));
        return s.toString();
    }

    /** 3.1.0 逐帧 AES-256-GCM：voip 域 AAD + 序号 + 随机 nonce，输出 [8 seq][12 nonce][ct+tag]。
     *  用于局域网语音/视频/共享屏幕的真实媒体帧加密，不改变上层帧类型标记。 */
    public static byte[] sealFrame(byte[] key, long seq, String from, String to, byte[] plain) {
        if (key == null || key.length != KEY_LEN || plain == null) return null;
        try {
            byte[] nonce = new byte[NONCE_LEN]; RND.nextBytes(nonce);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            c.updateAAD(aad("voip", from, to, seq, nonce));
            byte[] ct = c.doFinal(plain);
            ByteBuffer b = ByteBuffer.allocate(8 + NONCE_LEN + ct.length);
            b.putLong(seq); b.put(nonce); b.put(ct);
            return b.array();
        } catch (Exception e) { return null; }
    }
    private static volatile long LAST_FRAME_SEQ = -1;
    public static long lastFrameSeq() { return LAST_FRAME_SEQ; }
    public static byte[] openFrame(byte[] key, String from, String to, byte[] framed) {
        LAST_FRAME_SEQ = -1;
        if (key == null || framed == null || framed.length < 8 + NONCE_LEN + 16) return null;
        try {
            ByteBuffer b = ByteBuffer.wrap(framed);
            long seq = b.getLong();
            byte[] nonce = new byte[NONCE_LEN]; b.get(nonce);
            byte[] ct = new byte[b.remaining()]; b.get(ct);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            c.updateAAD(aad("voip", from, to, seq, nonce));
            byte[] pt = c.doFinal(ct);
            LAST_FRAME_SEQ = seq;
            return pt;
        } catch (Exception e) { return null; }
    }
    /** HMAC-SHA256 防篡改：控制包 / 通话信令 / ack 的签名与校验 */
    public static String mac(byte[] key, String text) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(key, "HmacSHA256"));
            return hex(m.doFinal((text == null ? "" : text).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { return ""; }
    }
    public static boolean verifyMac(byte[] key, String text, String sig) {
        if (sig == null || sig.isEmpty()) return false;
        String want = mac(key, text);
        return !want.isEmpty() && want.equals(sig);
    }
    /** 供 YEC 自检：帧往返、篡改 fail-closed、MAC 校验，不触碰真实媒体设备 */
    public static boolean frameKat() {
        byte[] k = hkdf("frame-kat-ikm".getBytes(StandardCharsets.UTF_8),
                "frame-kat-salt".getBytes(StandardCharsets.UTF_8), "voip".getBytes(StandardCharsets.UTF_8), KEY_LEN);
        byte[] f = sealFrame(k, 42L, "a", "b", "PCM-FRAME".getBytes(StandardCharsets.UTF_8));
        byte[] back = openFrame(k, "b", "a", f);
        boolean ok = back != null && "PCM-FRAME".equals(new String(back, StandardCharsets.UTF_8))
                && lastFrameSeq() == 42L;
        if (f != null) { byte[] bad = f.clone(); bad[bad.length - 1] ^= 1; ok = ok && openFrame(k, "b", "a", bad) == null; }
        String sig = mac(k, "t=call&action=invite");
        return ok && verifyMac(k, "t=call&action=invite", sig)
                && !verifyMac(k, "t=call&action=end", sig) && !verifyMac(k, "t=call&action=invite", "");
    }

    public static byte[] sha256(byte[] b) {
        try { return MessageDigest.getInstance("SHA-256").digest(b); }
        catch (Exception e) { return new byte[0]; }
    }
}
