package com.yuel.app.net;

import android.content.Context;
import android.content.Intent;

import com.yuel.app.data.YuelRepo;
import com.yuel.app.ui.ChatActivity;
import com.yuel.app.ui.ChannelActivity;

/** YUEL 二维码协议执行器：ADD / PAY / JOIN / MSG / CARD 与通用文本，
 *  相机扫码、相册识别、手动输入共用；每条识别真实记入 scans 表。 */
public final class YuelRouter {
    private YuelRouter() {}

    public static String apply(Context c, String payload) { return apply(c, payload, "scan"); }

    public static String apply(Context c, String payload, String source) {
        if (payload == null || payload.trim().isEmpty()) return "空二维码";
        final String s = payload.trim();
        final YuelRepo r = YuelRepo.get(c);
        String result;
        String kind = "text";
        if (s.startsWith("YUEL:ADD:")) {
            kind = "add";
            String[] p = s.split(":", 4);
            String id = p.length > 2 ? p[2] : "", name = p.length > 3 ? p[3] : id;
            if (id.isEmpty()) result = "二维码缺少 ID";
            else if (id.equals(r.selfId())) result = "这是自己的名片";
            else if (!r.addContact(id, name)) result = "ID 无效，添加失败";
            else {
                String cid = r.findOrCreateConv(id, name, 0);
                Intent i = new Intent(c, ChatActivity.class); i.putExtra("conv", cid);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);
                result = "已添加好友 " + name + "，会话已建立";
            }
        } else if (s.startsWith("YUEL:PAY:")) {
            kind = "pay";
            String[] p = s.split(":", 4);
            double a = 0; try { a = Double.parseDouble(p.length > 2 ? p[2] : "0"); } catch (Exception ignored) {}
            if (a <= 0) result = "收款码金额无效";
            else {
                String from = p.length > 3 ? p[3] : "扫码";
                r.receive("扫码收款 · " + from, a, from);
                r.insertLocalMessage(r.findOrCreateConv("u_wallet", "收付款记录", 0),
                        "扫码收款 ¥" + a + "（来自 " + from + "）", 0);
                result = "已收款 ¥" + a + "，记入账本";
            }
        } else if (s.startsWith("YUEL:JOIN:")) {
            kind = "join";
            String[] p = s.split(":", 4);
            String name = p.length > 2 ? p[2] : "新频道";
            String cid = r.createConv(name, 2);
            Intent i = new Intent(c, ChannelActivity.class); i.putExtra("conv", cid);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);
            result = "已加入频道 " + name;
        } else if (s.startsWith("YUEL:MSG:")) {
            kind = "msg";
            String[] p = s.split(":", 4);
            String txt = p.length > 2 ? p[2] : "";
            if (txt.isEmpty()) result = "空的文本码";
            else {
                String cid = r.findOrCreateConv("u_scan", "扫码收录", 0);
                r.insertLocalMessage(cid, txt, 0);
                r.addFavorite("scan", "", "扫码文本", txt);
                result = "已收录扫码文本并加入收藏";
            }
        } else if (s.startsWith("YUEL:CARD:")) {
            kind = "card";
            String[] p = s.split(":", 4);
            String title = p.length > 2 ? p[2] : "扫码卡券";
            String no = p.length > 3 ? p[3] : "YUEL" + System.currentTimeMillis();
            r.addCard(title, no, "扫码添加");
            result = "卡券「" + title + "」已存入卡包";
        } else {
            // 通用二维码：真实识别并收录，可复制/收藏，不强假装成 YUEL 协议
            result = "已识别：" + s;
            r.addFavorite("scan", "", "通用二维码", s);
        }
        try { r.db().addScan(s, source + "/" + kind, result); } catch (Throwable ignored) {}
        return result;
    }
}
