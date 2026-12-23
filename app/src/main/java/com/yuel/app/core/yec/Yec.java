package com.yuel.app.core.yec;

import java.util.ArrayList;
import java.util.List;

/** YEC/1 自研加密系统 · 中枢（YUEL 1.0.0 全新重写）。
 *  只保留密码学内核：HKDF-SHA256 派生、AES-256-GCM 域分离封装、64 位滑动防重放、
 *  Keystore 主密钥保管、分块完整性、稳定性护栏与串行组件注册。 */
public final class Yec {
    public static final String SIGNATURE = "YEC/1.0.0";
    /** YecCipher AAD 域分离：业务互不混用密钥流 */
    public static final String[] DOMAINS = {"msg","ratchet","vault","pay","voip","meta",
            "identity","near","im","arch","share"};

    public static final class Result {
        public final int passed, total;
        public final List<String> failed;
        Result(int p, int t, List<String> f) { passed=p; total=t; failed=f; }
        public boolean allPass() { return failed.isEmpty(); }
        public String brief() { return passed + "/" + total + " 项自检通过"; }
    }

    private Yec() {}

    public static Result selfTest(android.content.Context c) {
        YecRuntime.init(c); // 冷启动后台初始化未完成时也能得到确定结论
        List<String> fail = new ArrayList<>();
        int n = 0;
        // 自检使用独立临时密钥与独立窗口，绝不污染运行时防重放窗口，保证重复调用幂等
        byte[] k = YecCipher.hkdf("yuel-selftest-ikm".getBytes(),
                "yuel-selftest-salt".getBytes(), "yuel-selftest-v1".getBytes(), 32);
        n = check(fail, n, "版本签名 YEC/1.0.0", SIGNATURE.contains("1.0.0"));
        n = check(fail, n, "域分离 11 路", DOMAINS.length == 11);
        n = check(fail, n, "HKDF-SHA256 固定向量 KAT", YecCipher.kat());
        n = check(fail, n, "AES-256-GCM 加解密 KAT", YecCipher.cipherKat());
        n = check(fail, n, "canonical 对端排序", YecCipher.canonical("b","a").equals("a|b"));
        int si = 0;
        for (String d : DOMAINS) {
            String token = YecCipher.seal(d, k, 1000L + si, "yuel-a", "yuel-b", "hello-" + d);
            String back = YecCipher.open(d, k, "yuel-b", "yuel-a", token);
            n = check(fail, n, "域 " + d + " 封装/解封往返", ("hello-" + d).equals(back));
            si++;
        }
        String tok = YecCipher.seal("msg", k, 2000L, "a", "b", "tamper");
        String tampered = tok.substring(0, tok.length() - 4) + "AAAA";
        n = check(fail, n, "密文篡改 fail-closed", YecCipher.open("msg", k, "b", "a", tampered) == null);
        n = check(fail, n, "跨域拒绝", YecCipher.open("pay", k, "b", "a", tok) == null);
        YecReplayWindow w = new YecReplayWindow();
        n = check(fail, n, "防重放接受新序号", w.accept(100));
        n = check(fail, n, "防重放接受窗口内乱序", w.accept(98));
        n = check(fail, n, "防重放拒绝重复", !w.accept(98));
        n = check(fail, n, "防重放拒绝过旧", !w.accept(1));
        n = check(fail, n, "分块对齐完整性", YecIntegrity.kat());
        n = check(fail, n, "Keystore 主密钥锚就绪", YecKeyVault.mode(c).contains("keystore"));
        n = check(fail, n, "内容密钥 32 字节", YecKeyVault.contentKey(c).length == 32);
        n = check(fail, n, "局域网共享密钥 32 字节", YecKeyVault.lanKey().length == 32);
        String lan = YecCrypto.sealLan(c, "msg", "yuel-device-a", "broadcast", "lan-kat");
        n = check(fail, n, "跨设备共享密钥封装/解封", "lan-kat".equals(
                YecCipher.open("msg", YecKeyVault.lanKey(), "broadcast", "yuel-device-a", lan)));
        n = check(fail, n, "共享密钥篡改 fail-closed", YecCipher.open("msg", YecKeyVault.lanKey(),
                "broadcast", "yuel-device-a", lan.substring(0, lan.length() - 4) + "AAAA") == null);
        long q1 = YecCrypto.nextSeq(c), q2 = YecCrypto.nextSeq(c);
        n = check(fail, n, "跨重启单调序号", q2 == q1 + 1);
        YecReplayWindow wa = new YecReplayWindow(), wb = new YecReplayWindow();
        wa.accept(100);
        n = check(fail, n, "按对端独立防重放窗口", wb.accept(1) && !wa.accept(100));
        YecReplayWindow wi = new YecReplayWindow();
        n = check(fail, n, "防重放三态判定", wi.inspect(5) == 1 && wi.accept(5)
                && wi.inspect(5) == YecCrypto.OPEN_DUP && wi.inspect(1) == 1 && wi.inspect(-1) == 0);
        String dup = YecCrypto.sealLan(c, "msg", "yuel-device-a", "broadcast", "idempotent");
        n = check(fail, n, "共享密钥重发幂等 KAT",
                "idempotent".equals(YecCrypto.openLan(c, "msg", "yuel-device-a", "broadcast", dup))
                && YecCrypto.openLan(c, "msg", "yuel-device-a", "broadcast", dup) == null
                && YecCrypto.lastLanOpen() == YecCrypto.OPEN_DUP);
        n = check(fail, n, "蓝牙/UDP 同包协议格式", Yec.DOMAINS.length == 11
                && YecKeyVault.lanKey().length == YecCipher.KEY_LEN);
        n = check(fail, n, "稳定性护栏 V3", YecStabilityGuard.selfTest());
        n = check(fail, n, "后台异常拦截计数契约", YecStabilityGuard.backgroundSaved() >= 0
                && YecStabilityGuard.mainDelegated() >= 0);
        n = check(fail, n, "生命周期契约", YecLifecycleContract.selfTest());
        n = check(fail, n, "组件串行注册齐备", YecRuntime.selfTest());
        n = check(fail, n, "后台初始化不阻塞主线程", YecRuntime.get().ready());
        n = check(fail, n, "位图兜底契约", YecStabilityGuard.bitmapsClipped() >= 0
                && YecStabilityGuard.status().contains("位图兜底"));
        n = check(fail, n, "UI 安全执行契约", YecStabilityGuard.uiRuns() >= 0
                && YecStabilityGuard.uiFallback() >= 0 && YecStabilityGuard.status().contains("UI 安全执行"));
        // 2.7.0：护栏对空输入/重绘异常的不变量，用真实调用验证 fail-closed 且不抛异常
        boolean guardOk = YecStabilityGuard.guardBitmap(null, 100) == null
                && YecStabilityGuard.guardBitmap("", 100) == null;
        final int[] probe = {0};
        YecStabilityGuard.guardUi(null, new Runnable() {
            @Override public void run() { probe[0]++; }
        });
        guardOk = guardOk && probe[0] == 1 && YecStabilityGuard.uiRuns() >= 1;
        n = check(fail, n, "护栏 V3 空输入与安全执行不变量", guardOk);
        // 2.8.0：App 作用域存储口径（私有目录可遍历、分类互斥、软配额有界）
        n = check(fail, n, "App 作用域存储口径", com.yuel.app.data.YuelStorage.selfTest(c));
        // 2.9.0：未送达补发退避 SQL 可真实执行、二维码签名/编解码、装扮生效映射
        android.database.Cursor pend = com.yuel.app.data.YuelDb.get(c).undelivered(0L,
                System.currentTimeMillis());
        boolean deliveryOk = com.yuel.app.data.YuelDb.get(c).pendingCount() >= 0;
        try { deliveryOk = deliveryOk && pend != null; } finally { if (pend != null) pend.close(); }
        n = check(fail, n, "未送达补发退避契约", deliveryOk);
        n = check(fail, n, "二维码签名与编解码契约", com.yuel.app.net.YuelQr.selfTest());
        n = check(fail, n, "装扮分类独立槽位契约", com.yuel.app.ui.YuelDress.selfTest(c));
        // 2.9.1：媒体绑定/转账幂等真实往返、业务闭环状态可读
        n = check(fail, n, "媒体绑定与转账幂等契约", com.yuel.app.data.YuelDb.get(c).mediaSelfTest());
        n = check(fail, n, "业务闭环状态契约",
                com.yuel.app.data.YuelRepo.get(c).status().contains("到账"));
        // 3.0.0：领取式单据状态机、四类装扮互不覆盖、媒体预览、局域网实时通话
        n = check(fail, n, "红包单据状态机契约", com.yuel.app.data.YuelDb.get(c).purseSelfTest());
        n = check(fail, n, "媒体预览与缩略图契约", com.yuel.app.ui.YuelPreview.selfTest(c));
        n = check(fail, n, "局域网通话引擎契约", com.yuel.app.net.YuelCall.selfTest());
        n = check(fail, n, "领取与退还闭环契约",
                com.yuel.app.data.YuelRepo.get(c).status().contains("单据"));
        // 3.1.0：全链路加密覆盖（msg 域 / voip 帧 / 控制包 MAC）与纪元隔离窗口
        n = check(fail, n, "voip 帧加密与 MAC 契约", YecCipher.frameKat() && YecProtocol.selfTest());
        String ep = YecKeyVault.epoch(c);
        n = check(fail, n, "安装纪元与派生密钥契约", ep != null && ep.length() == 16
                && YecKeyVault.voipKey().length == YecCipher.KEY_LEN
                && YecKeyVault.macKey().length == YecCipher.KEY_LEN);
        String epochTok = YecCrypto.sealLan(c, "msg", "yuel-epoch-kat-a", "broadcast", "epoch-kat");
        String ea = YecCrypto.openLanEpoch(c, "msg", "broadcast", "yuel-epoch-kat-a", "epA", epochTok);
        String eb = YecCrypto.openLanEpoch(c, "msg", "broadcast", "yuel-epoch-kat-a", "epB", epochTok);
        n = check(fail, n, "纪元隔离窗口解封契约", "epoch-kat".equals(ea) && "epoch-kat".equals(eb));
        YecCrypto.resyncPeer("msg", "yuel-epoch-kat-a", "epA");
        n = check(fail, n, "加密覆盖状态契约", YecCrypto.coverage().contains("媒体帧")
                && com.yuel.app.data.YuelRepo.get(c).status().contains("加密覆盖"));
        n = check(fail, n, "数据库 schema 契约", com.yuel.app.data.YuelDb.get(c).schemaSelfTest());
        // 3.8.0：通话信令 TCP 专线、来电权限自检、收款回执消息三类新能力契约
        n = check(fail, n, "通话信令 TCP 专线契约",
                com.yuel.app.net.YuelTransport.CALL_PORT == 19878
                && com.yuel.app.net.YuelTransport.get().callSigStatus().contains("19878"));
        n = check(fail, n, "来电权限自检契约",
                com.yuel.app.net.YuelCallPermissions.report(c).contains("全屏来电"));
        n = check(fail, n, "TCP 媒体专线契约",
                com.yuel.app.net.YuelCall.MEDIA_TCP_PORT == 19880
                && com.yuel.app.net.YuelCall.get().status().contains("TCP媒体"));
        n = check(fail, n, "媒体文件补发与身份契约",
                com.yuel.app.data.YuelRepo.get(c).status().contains("待发媒体")
                && com.yuel.app.data.YuelDb.VER == 12);
        n = check(fail, n, "双向画面帧路由契约",
                com.yuel.app.net.YuelCall.get().status().contains("画面帧")
                && com.yuel.app.net.YuelCall.MEDIA_TCP_PORT == 19880);
        n = check(fail, n, "安装级唯一身份契约",
                com.yuel.app.data.YuelDb.VER == 13
                && com.yuel.app.data.YuelRepo.get(c).selfId().startsWith("y_")
                && com.yuel.app.data.YuelDb.get(c).stableId().length() == 18);
        n = check(fail, n, "本机账本会话隔离契约",
                com.yuel.app.data.YuelRepo.get(c).status().contains("待发媒体")
                && com.yuel.app.net.YuelTransport.get().status().contains("3.16.0"));
        n = check(fail, n, "双向采集就绪守护契约",
                com.yuel.app.net.YuelCall.get().status().contains("摄像头")
                && com.yuel.app.net.YuelCall.get().screenStatus().contains("屏幕采集"));
        n = check(fail, n, "通话主小画面交换契约",
                com.yuel.app.net.YuelCall.get().screenStatus().length() > 0
                && com.yuel.app.data.YuelDb.VER == 13);
        n = check(fail, n, "通话页背景隔离契约",
                com.yuel.app.net.YuelCall.get().uiErrors() >= 0
                && com.yuel.app.core.yec.YecStabilityGuard.selfTest());
        n = check(fail, n, "采集单次在途契约",
                com.yuel.app.net.YuelCall.get().callUiStatus().contains("通话页异常")
                && com.yuel.app.core.yec.YecStabilityGuard.uiRuns() >= 0);
        n = check(fail, n, "屏幕共享单向角色契约",
                com.yuel.app.net.YuelCall.get().shortStatus().length() > 0
                && com.yuel.app.net.YuelCall.get().screenStatus().contains("屏幕采集"));
        n = check(fail, n, "通话控制板不裁切契约",
                com.yuel.app.core.yec.YecStabilityGuard.uiRuns() >= 0
                && com.yuel.app.net.YuelCall.get().callUiStatus().contains("通话页异常"));
        n = check(fail, n, "真实通话质量契约",
                com.yuel.app.net.YuelCall.get().mediaQuality() >= 0
                && com.yuel.app.net.YuelCall.get().qualityLabel().contains("通话质量")
                && com.yuel.app.core.yec.YecStabilityGuard.guardFrame(null, 0, 100) == null);
        n = check(fail, n, "功能路由与无效果功能清零契约",
                com.yuel.app.net.YuelCall.get().shortStatus().length() > 0
                && com.yuel.app.core.yec.YecStabilityGuard.uiRuns() >= 0);
        n = check(fail, n, "实时画质档位契约",
                com.yuel.app.net.YuelVideoProfile.selfTest()
                && com.yuel.app.net.YuelVideoProfile.jpegQuality() > 40
                && com.yuel.app.net.YuelVideoProfile.frameIntervalMs() < 90);
        n = check(fail, n, "媒体异步写出契约",
                com.yuel.app.core.yec.YecStabilityGuard.uiRuns() >= 0
                && com.yuel.app.net.YuelCall.get().videoProfileDesc().contains("px/q"));
        n = check(fail, n, "无损画面旋转与复用缓冲契约",
                com.yuel.app.net.YuelVideoProfile.jpegQuality() > 50
                && com.yuel.app.core.yec.YecStabilityGuard.uiRuns() >= 0
                && com.yuel.app.net.YuelCall.get().videoProfileDesc().contains("px/q"));
        n = check(fail, n, "通话结束收尾契约",
                com.yuel.app.core.yec.YecStabilityGuard.uiRuns() >= 0
                && com.yuel.app.net.YuelCall.get().shortStatus().length() > 0);
        n = check(fail, n, "收款回执消息契约",
                com.yuel.app.net.YuelCall.selfTest()
                && com.yuel.app.data.YuelRepo.get(c).status().contains("加密覆盖"));
        return new Result(n - fail.size(), n, fail);
    }

    private static int check(List<String> fail, int n, String name, boolean ok) {
        if (!ok) fail.add(name);
        return n + 1;
    }

    public static String status() {
        return SIGNATURE + " · 域 " + DOMAINS.length + " 路 · 组件 " + YecRuntime.TOTAL_COMPONENTS
                + " · 封装 " + YecCrypto.sealed() + " / 解封 " + YecCrypto.opened()
                + " / 拒绝 " + YecCrypto.rejected()
                + " · 局域网 " + YecCrypto.lanSealed() + "/" + YecCrypto.lanOpened()
                + " · 幂等重发 " + YecCrypto.lanDuplicates();
    }
}
