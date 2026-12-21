package com.yuel.app.net;

import android.content.Context;
import android.content.Intent;

import com.yuel.app.data.YuelRepo;
import com.yuel.app.ui.ChatActivity;
import com.yuel.app.ui.ChannelActivity;

/** YUEL 二维码协议执行器：ADD / PAY / JOIN / MSG，相机与相册扫码共用。 */
public final class YuelRouter {
    private YuelRouter() {}

    public static String apply(Context c, String payload) {
        if (payload == null || payload.trim().isEmpty()) return "空二维码";
        String s = payload.trim();
        YuelRepo r = YuelRepo.get(c);
        if (s.startsWith("YUEL:ADD:")) {
            String[] p = s.split(":", 4);
            String id = p.length > 2 ? p[2] : "", name = p.length > 3 ? p[3] : id;
            if (id.isEmpty()) return "二维码缺少 ID";
            boolean ok = r.addContact(id, name);
            if (!ok) return "不能添加自己 / ID 无效";
            String cid = r.findOrCreateConv(id, name, 0);
            Intent i = new Intent(c, ChatActivity.class); i.putExtra("conv", cid);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);
            return "已添加好友 " + name;
        }
        if (s.startsWith("YUEL:PAY:")) {
            String[] p = s.split(":", 4);
            double a = 0; try { a = Double.parseDouble(p.length > 2 ? p[2] : "0"); } catch (Exception ignored) {}
            if (a <= 0) return "收款码金额无效";
            r.receive("扫码收款", a, p.length > 3 ? p[3] : "");
            r.insertLocalMessage(r.findOrCreateConv("u_wallet", "收付款记录", 0), "扫码收款 ¥" + a, 0);
            return "已收款 ¥" + a + "（记入账本）";
        }
        if (s.startsWith("YUEL:JOIN:")) {
            String[] p = s.split(":", 4);
            String name = p.length > 2 ? p[2] : "新频道";
            String cid = r.createConv(name, 2);
            Intent i = new Intent(c, ChannelActivity.class); i.putExtra("conv", cid);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);
            return "已加入频道 " + name;
        }
        if (s.startsWith("YUEL:MSG:")) {
            String[] p = s.split(":", 4);
            String txt = p.length > 2 ? p[2] : "";
            String cid = r.findOrCreateConv("u_wallet", "扫码消息", 0);
            if (!txt.isEmpty()) r.insertLocalMessage(cid, txt, 0);
            return "已收录扫码消息";
        }
        return "已识别：" + s;
    }
}
