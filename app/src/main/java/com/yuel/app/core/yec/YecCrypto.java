package com.yuel.app.core.yec;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.Map;

/** YEC 加密门面：本地封装 / 局域网跨设备封装 / 单调序号 / 按对端独立防重放窗口。 */
public final class YecCrypto {
    private static volatile long sealed = 0, opened = 0, rejected = 0;
    private static volatile long lanSealed = 0, lanOpened = 0, lanRejected = 0, lanDuplicates = 0;
    private static volatile long seq = 0;
    private static final String PREF = "yuel_yec_seq", K_SEQ = "seq";

    /** 运行时窗口：按 (域|发送者) 独立，避免多对端序号互相挤压导致丢消息 */
    private static final Map<String, YecReplayWindow> WINDOWS = new HashMap<>();
    private static final YecReplayWindow LOCAL_WINDOW = new YecReplayWindow();

    private YecCrypto() {}

    private static YecReplayWindow windowFor(String key) {
        synchronized (WINDOWS) {
            YecReplayWindow w = WINDOWS.get(key);
            if (w == null) { w = new YecReplayWindow(); WINDOWS.put(key, w); }
            return w;
        }
    }

    /** 跨重启单调递增序号（步长 1，64 位滑动窗口才真正有效） */
    public static synchronized long nextSeq(Context c) {
        SharedPreferences p = c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        long s = p.getLong(K_SEQ, 0L) + 1L;
        p.edit().putLong(K_SEQ, s).apply();
        return s;
    }

    /** 设备本地封装（Keystore 内容密钥），用于自检与本地数据 */
    public static synchronized String seal(Context c, String domain, long seqNo,
                                           String from, String to, String plain) {
        String t = YecCipher.seal(domain, YecKeyVault.contentKey(c), seqNo, from, to, plain);
        if (t == null) { rejected++; return null; }
        sealed++; YecMetrics.get().event();
        return t;
    }
    public static synchronized String open(Context c, String domain, String from, String to, String token) {
        long s = YecCipher.openSeq(domain, YecKeyVault.contentKey(c), from, to, token);
        if (s < 0 || !LOCAL_WINDOW.accept(s)) { rejected++; return null; }
        opened++; YecMetrics.get().event();
        return YecCipher.lastOpen();
    }

    /** 局域网跨设备封装：共享协议密钥 + 单调序号 + 域分离 AAD + 每包随机 nonce */
    public static synchronized String sealLan(Context c, String domain, String from, String to, String plain) {
        String t = YecCipher.seal(domain, YecKeyVault.lanKey(), nextSeq(c), from, to, plain);
        if (t == null) { lanRejected++; rejected++; return null; }
        lanSealed++; sealed++; YecMetrics.get().event();
        return t;
    }
    public static final int OPEN_FAIL = 0, OPEN_OK = 1, OPEN_DUP = 2;
    private static volatile int lastLanOpen = OPEN_FAIL;
    public static int lastLanOpen() { return lastLanOpen; }

    public static synchronized String openLan(Context c, String domain, String from, String to, String token) {
        long s = YecCipher.openSeq(domain, YecKeyVault.lanKey(), from, to, token);
        YecReplayWindow w = windowFor(domain + "|" + from);
        int st = s < 0 ? OPEN_FAIL : w.inspect(s);
        if (st == OPEN_OK) w.accept(s);          // 提交窗口
        else if (st == OPEN_DUP) { lanDuplicates++; lanRejected++; }
        else { lanRejected++; rejected++; }
        lastLanOpen = st;
        if (st != OPEN_OK) return null;
        lanOpened++; opened++; YecMetrics.get().event();
        return YecCipher.lastOpen();
    }

    /** 本地自检回环：明文→密文→明文，计数全链路真实增长（不污染运行时窗口） */
    public static String loopback(Context c, String plain) {
        long s = ++seq;
        String t = seal(c, "msg", s, "yuel-me", "yuel-peer", plain);
        if (t == null) return null;
        return YecCipher.open("msg", YecKeyVault.contentKey(c), "yuel-peer", "yuel-me", t);
    }

    public static long sealed() { return sealed; }
    public static long opened() { return opened; }
    public static long rejected() { return rejected; }
    public static long lanSealed() { return lanSealed; }
    public static long lanOpened() { return lanOpened; }
    public static long lanRejected() { return lanRejected; }
    public static long lanDuplicates() { return lanDuplicates; }
    public static int lanWindows() { synchronized (WINDOWS) { return WINDOWS.size(); } }
    /** 供组件注册/自检使用的独立窗口，绝不污染运行时防重放 */
    public static YecReplayWindow window() { return new YecReplayWindow(); }
    public static String status() {
        return "YecCrypto · 封装 " + sealed + " / 解封 " + opened + " / 拒绝 " + rejected
                + " · 局域网封装 " + lanSealed + " / 解封 " + lanOpened + " / 拒绝 " + lanRejected
                + " · 防重放窗口 " + lanWindows() + " 路 · 幂等重发 " + lanDuplicates();
    }
}
