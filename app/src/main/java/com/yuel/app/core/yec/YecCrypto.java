package com.yuel.app.core.yec;

import android.content.Context;

/** YEC 加密门面：封装/解封/拒绝计数 + 防重放窗口接入。 */
public final class YecCrypto {
    private static volatile long sealed = 0, opened = 0, rejected = 0;
    private static final YecReplayWindow WINDOW = new YecReplayWindow();
    private static volatile long seq = 0;

    private YecCrypto() {}

    public static synchronized String seal(Context c, String domain, long seqNo,
                                           String from, String to, String plain) {
        String t = YecCipher.seal(domain, YecKeyVault.contentKey(c), seqNo, from, to, plain);
        if (t == null) { rejected++; return null; }
        sealed++; YecMetrics.get().event();
        return t;
    }

    /** 业务侧收包入口：解封 + 防重放 + 方向反转（from/to 互换） */
    public static synchronized String open(Context c, String domain, String from, String to, String token) {
        long s = YecCipher.openSeq(domain, YecKeyVault.contentKey(c), from, to, token);
        if (s < 0 || !WINDOW.accept(s)) { rejected++; return null; }
        opened++; YecMetrics.get().event();
        return YecCipher.lastOpen();
    }

    /** 本地演示回环：明文→密文→明文，计数全链路真实增长 */
    public static String loopback(Context c, String plain) {
        long s = ++seq;
        String t = seal(c, "msg", s, "yuel-me", "yuel-peer", plain);
        if (t == null) return null;
        return open(c, "msg", "yuel-peer", "yuel-me", t);
    }

    public static long sealed() { return sealed; }
    public static long opened() { return opened; }
    public static long rejected() { return rejected; }
    public static YecReplayWindow window() { return WINDOW; }
    public static String status() {
        return "YecCrypto · 封装 " + sealed + " / 解封 " + opened + " / 拒绝 " + rejected
                + " · 防重放 highest=" + WINDOW.highest();
    }
}
