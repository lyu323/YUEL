package com.yuel.app.core.yec;

import org.json.JSONObject;

/** YUEL 3.1.0 协议防篡改层：hello / ack / resync / purse / call 控制包统一 HMAC-SHA256 签名。
 *  消息本体仍走 AES-256-GCM 的 msg 域，媒体帧走 voip 域帧加密，三者构成完整加密覆盖。 */
public final class YecProtocol {
    private YecProtocol() {}

    /** 参与签名的规范字段串：只包含业务关键字段，不随 JSON 键顺序或额外字段变化 */
    public static String payload(JSONObject j) {
        String t = j.optString("t", "");
        if ("hello".equals(t)) return "hello|" + j.optString("id", "") + "|" + j.optString("name", "")
                + "|" + j.optInt("reply", 0) + "|" + j.optString("ep", "");
        if ("ack".equals(t)) return "ack|" + j.optString("from", "") + "|" + j.optString("to", "")
                + "|" + j.optString("id", "");
        if ("resync".equals(t)) return "resync|" + j.optString("from", "") + "|" + j.optString("to", "")
                + "|" + j.optString("pid", "") + "|" + j.optString("ep", "");
        if ("purse".equals(t)) return "purse|" + j.optString("from", "") + "|" + j.optString("action", "")
                + "|" + j.optString("tid", "") + "|" + j.optDouble("amt", 0);
        if ("call".equals(t)) return "call|" + j.optString("from", "") + "|" + j.optString("to", "")
                + "|" + j.optString("action", "") + "|" + j.optString("id", "")
                + "|" + j.optString("kind", "");
        return t + "|" + j.optString("from", "") + "|" + j.optString("id", "");
    }
    /** 签名写入 mac 字段；发送控制包前调用 */
    public static void sign(JSONObject j) {
        try { j.put("mac", YecCipher.mac(YecKeyVault.macKey(), payload(j))); }
        catch (Throwable ignored) {}
    }
    /** fail-closed：无签名或签名不符一律拒绝，并计入 YEC 拒绝统计 */
    public static boolean verify(JSONObject j) {
        boolean ok = YecCipher.verifyMac(YecKeyVault.macKey(), payload(j), j.optString("mac", ""));
        if (ok) YecCrypto.macPass(); else YecCrypto.macFail();
        return ok;
    }
    /** 收包准入：带签名走严格校验；3.0.0 及更早的无签名 hello/ack 放行以保链路兼容，
     *  但涉及金额与通话状态的 purse/call/resync 一律 fail-closed 拒绝。 */
    public static boolean accept(JSONObject j) {
        String sig = j.optString("mac", "");
        if (!sig.isEmpty()) return verify(j);
        String t = j.optString("t", "");
        if ("hello".equals(t) || "ack".equals(t)) return true; // 旧版兼容，不计入拒绝
        YecCrypto.macFail();
        return false;
    }
    public static boolean selfTest() {
        try {
            JSONObject j = new JSONObject();
            j.put("t", "hello"); j.put("id", "y_a"); j.put("name", "A"); j.put("reply", 1); j.put("ep", "e1");
            sign(j);
            boolean ok = verify(j) && j.optString("mac").length() == 64;
            j.put("reply", 0);
            ok = ok && !verify(j);
            JSONObject p = new JSONObject();
            p.put("t", "purse"); p.put("from", "y_a"); p.put("action", "claim");
            p.put("tid", "t_1"); p.put("amt", 50.0);
            sign(p);
            return ok && verify(p) && payload(p).contains("claim");
        } catch (Throwable t) { return false; }
    }
}
