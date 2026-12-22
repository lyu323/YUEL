package com.yuel.app.data;

import android.content.ContentValues;
import android.content.Context;

import com.yuel.app.core.yec.YecCrypto;
import com.yuel.app.core.yec.YecKeyVault;
import com.yuel.app.core.yec.YecProtocol;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.net.YuelRouter;
import com.yuel.app.net.YuelTransport;

import org.json.JSONObject;

/** YUEL 2.1.0 真实业务门面：页面只从这里读写 SQLite / 发送局域网包。 */
public final class YuelRepo {
    private static YuelRepo I;
    public static synchronized YuelRepo get(Context c) {
        if (I == null) I = new YuelRepo(c.getApplicationContext());
        return I;
    }
    public static Context appContext() { return I == null ? null : I.c; }
    private final Context c;
    private final YuelDb db;
    private static volatile String ACTIVE_CONV = "";
    /** 3.9.0 索引消息已发但 TCP 文件没送达的任务：key -> "真实路径|wire"，对端上线/唤醒时补发 */
    private final java.util.Map<String, String> pendingMedia =
            java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, String>());
    public static void setActiveConv(String id) { ACTIVE_CONV = id == null ? "" : id; }
    public static String activeConv() { return ACTIVE_CONV; }

    private YuelRepo(Context ctx) { c = ctx; db = YuelDb.get(ctx); ensureAccount(); }

    private void ensureAccount() {
        // 3.11.0：保证 accounts 里一定有一行 id == selfId()，否则昵称/头像更新会落空。
        String aid = selfId();
        android.database.Cursor cu = db.raw("SELECT COUNT(*) FROM accounts WHERE id=?", new String[]{aid});
        int n = 0; try { if (cu.moveToFirst()) n = cu.getInt(0); } finally { cu.close(); }
        if (n > 0) return;
        ContentValues v = new ContentValues();
        v.put("id", aid); v.put("name", "林囚宇");
        v.put("avatar", 0); v.put("active", 1); v.put("ts", System.currentTimeMillis());
        db.put("accounts", v);
    }
    /** 3.11.0 网络协议身份唯一来源：安装级 yuel_id，绝不随 accounts 表内容或 DB 重建变化。
     *  旧实现取 activeAccount().id，而该 id 由 seed 里的随机 UUID 派生（另一套身份源），
     *  覆盖升级/备份恢复后 DB 重建就换 id，对端把本机当新好友、每次更新冒出新账号。 */
    public String selfId() {
        String id = db.setting("yuel_id", "");
        if (id == null || !id.startsWith("y_") || id.length() < 8) {
            id = db.stableId();
            db.setSetting("yuel_id", id);
        }
        return id;
    }
    /** 本地账本/系统会话：绝不参与网络收发，两台设备 id 相同会串台 */
    private static boolean isLocalConv(String cid) {
        return cid == null || cid.isEmpty() || cid.startsWith("u_");
    }
    public String selfName() {
        YuelModels.Account a = db.activeAccount();
        return a == null ? "YUEL 用户" : a.name;
    }
    public int selfAvatar() {
        YuelModels.Account a = db.activeAccount();
        return a == null ? 0 : a.avatar;
    }
    public YuelDb db() { return db; }
    public String setting(String k, String d) { return db.setting(k, d); }
    public void setSetting(String k, String v) { db.setSetting(k, v); }

    // ---------- 会话 ----------
    public YuelModels.Conv conv(String id) {
        android.database.Cursor cu = db.raw("SELECT id,name,summary,time,avatar,badge,pinned,kind,peer_id,updated FROM conversations WHERE id=?", new String[]{id});
        try {
            if (cu.moveToFirst()) {
                YuelModels.Conv x = new YuelModels.Conv();
                x.id=cu.getString(0); x.name=cu.getString(1); x.summary=cu.getString(2); x.time=cu.getString(3);
                x.avatar=cu.getInt(4); x.badge=cu.getInt(5); x.pinned=cu.getInt(6); x.kind=cu.getInt(7);
                x.peerId=cu.getString(8); x.updated=cu.getLong(9);
                return x;
            }
        } finally { cu.close(); }
        return null;
    }
    public String createConv(String name, int kind) {
        String id = "c_" + YuelDb.newId();
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("name", name);
        v.put("summary", kind == 2 ? "# 频道 · 新建频道" : "新会话，打个招呼吧");
        v.put("time", ""); v.put("avatar", (int) (Math.random() * 6)); v.put("badge", 0);
        v.put("pinned", 0); v.put("kind", kind); v.put("peer_id", ""); v.put("updated", System.currentTimeMillis());
        db.put("conversations", v);
        YuelBus.get().post("conversation");
        return id;
    }
    public String findOrCreateConv(String peerId, String peerName, int kind) {
        YuelModels.Conv c0 = null;
        android.database.Cursor cu = db.raw("SELECT id,name,summary,time,avatar,badge,pinned,kind,peer_id,updated FROM conversations WHERE peer_id=?", new String[]{peerId});
        try {
            if (cu.moveToFirst()) {
                c0 = new YuelModels.Conv();
                c0.id=cu.getString(0); c0.name=cu.getString(1); c0.summary=cu.getString(2); c0.time=cu.getString(3);
                c0.avatar=cu.getInt(4); c0.badge=cu.getInt(5); c0.pinned=cu.getInt(6); c0.kind=cu.getInt(7);
                c0.peerId=cu.getString(8); c0.updated=cu.getLong(9);
            }
        } finally { cu.close(); }
        if (c0 != null) return c0.id;
        String id = "c_" + YuelDb.newId();
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("name", peerName); v.put("summary", ""); v.put("time", "");
        v.put("avatar", (int) (Math.random() * 6)); v.put("badge", 0); v.put("pinned", 0);
        v.put("kind", kind); v.put("peer_id", peerId); v.put("updated", System.currentTimeMillis());
        db.put("conversations", v);
        YuelBus.get().post("conversation");
        return id;
    }
    public void touchConv(String id, String summary, int badgeDelta) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA);
        db.exec("UPDATE conversations SET summary=?, time=?, updated=?, badge=MAX(0,badge+?) WHERE id=?",
                summary, f.format(new java.util.Date()), System.currentTimeMillis(), badgeDelta, id);
    }
    public void clearBadge(String id) {
        db.exec("UPDATE conversations SET badge=0 WHERE id=?", id);
        YuelBus.get().post("conversation");
    }
    public void deleteConv(String id) {
        db.exec("DELETE FROM conversations WHERE id=?", id);
        db.exec("DELETE FROM messages WHERE conv_id=?", id);
        YuelBus.get().post("conversation");
    }
    public void renameConv(String id, String name) {
        db.exec("UPDATE conversations SET name=? WHERE id=?", name, id);
        YuelBus.get().post("conversation");
    }

    // ---------- 消息：真实加密 + 定向局域网发送 ----------
    public boolean sendText(String convId, String text) { return send(convId, text, 0); }
    public boolean send(String convId, String text, int type) { return sendEx(convId, text, type) != null; }
    /** 返回本地消息 id，供红包/转账单据与消息体绑定 */
    public String sendEx(String convId, String text, int type) {
        if (text == null || text.trim().isEmpty()) return null;
        // 3.11.0 u_ 前缀是本机账本/系统会话（两台设备 id 相同），
        // 旧实现把 conv 原样发到网络，对端命中自己的 u_wallet，好友消息全落进「收付款记录」。
        // 这类会话只允许本地记录，绝不网络化。
        if (isLocalConv(convId)) return null;
        String body = YecStabilityGuard.limitText(text.trim());
        long ts = System.currentTimeMillis();
        String mid = insertMessage(convId, selfId(), selfName(), body, ts, 1, type);
        touchConv(convId, summaryFor(type, body), 0);
        String token = YecCrypto.sealLan(c, "msg", selfId(), "broadcast", body);
        if (token == null) return null;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "msg"); j.put("id", "p" + YuelDb.newId());
            j.put("from", selfId()); j.put("name", selfName());
            j.put("conv", convId); j.put("c", token); j.put("ts", ts); j.put("type", type);
            j.put("pid", mid);
            YuelModels.Conv cv = conv(convId);
            j.put("ckind", cv == null ? 0 : cv.kind);
            j.put("cname", cv == null ? selfName() : cv.name);
            j.put("ep", YecKeyVault.epoch(c));
            // 全通道发送：UDP 广播 + 所有已知对端单播 + 蓝牙链路；不再只打一个可能过期的 IP
            String packet = j.toString();
            db.savePacket(mid, packet);
            YuelTransport.get().send(packet);
        } catch (Exception e) { return null; }
        YuelBus.get().post("message");
        return mid;
    }

    /** 聊天列表摘要：结构化消息不把 JSON/索引串直接暴露出来 */
    private String summaryFor(int type, String body) {
        if (type == 1) return "[图片] " + mediaDisplay(body);
        if (type == 2) return "[语音] " + mediaDisplay(body);
        if (type == 3) return "[文件] " + mediaDisplay(body);
        if (type == 4) return "[位置] " + locationBrief(body);
        if (type == 5) return "[转账] ¥" + jsonDouble(body, "amt", 0);
        if (type == 6) return "[红包] ¥" + jsonDouble(body, "amt", 0);
        if (type == 7) return "[已收款] ¥" + jsonDouble(body, "amt", 0);
        return body;
    }
    private String mediaDisplay(String body) {
        String[] p = (body == null ? "" : body).split("\\|", 4);
        return p.length > 2 ? p[2] : "媒体文件";
    }
    private double jsonDouble(String j, String k, double d) {
        try { return new JSONObject(j).optDouble(k, d); } catch (Exception e) { return d; }
    }
    private String locationBrief(String j) {
        try {
            JSONObject o = new JSONObject(j);
            return String.format(java.util.Locale.CHINA, "%.5f, %.5f",
                    o.optDouble("lat", 0), o.optDouble("lng", 0));
        } catch (Exception e) { return "位置"; }
    }

    // ---------- 2.9.1 真实媒体：私有目录文件 + TCP 字节流 + YEC 索引消息（ack/补发/防重放全继承） ----------
    /** 发送图片/视频/文件：真实字节经 TCP 到对端，索引消息走 YEC 加密链路。
     *  对端按 key 绑定收件箱里的真实本地路径，不再是"对端没有这个绝对路径"的占位图。 */
    public boolean sendMedia(String convId, java.io.File file, int kind, String display) {
        if (file == null || !file.exists() || file.length() <= 0) return false;
        if (isLocalConv(convId)) return false; // 3.11.0 本机账本会话不发网络媒体
        String key = "f_" + YuelDb.newId();
        String name = (display == null || display.isEmpty()) ? file.getName() : display;
        name = name.replace('|', '_').replace('/', '_');
        // 本机消息 body 带真实本地路径，UiKit 直接解码出真实缩略图
        String localBody = "YUELF|" + key + "|" + name + "|" + file.getAbsolutePath();
        String mid = insertMessage(convId, selfId(), selfName(), localBody,
                System.currentTimeMillis(), 1, kind);
        touchConv(convId, kind == 1 ? "[图片] " + name : kind == 2 ? "[语音] " + name
                : "[文件] " + name, 0);
        // 索引消息（不含本机路径）走加密链路，保证送达状态与离线补发
        String index = "YUELF|" + key + "|" + name;
        String token = YecCrypto.sealLan(c, "msg", selfId(), "broadcast", index);
        if (token == null) return false;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "msg"); j.put("id", "p" + YuelDb.newId());
            j.put("from", selfId()); j.put("name", selfName());
            j.put("conv", convId); j.put("c", token);
            j.put("ts", System.currentTimeMillis()); j.put("type", kind); j.put("pid", mid);
            YuelModels.Conv cv = conv(convId);
            j.put("ckind", cv == null ? 0 : cv.kind);
            j.put("cname", cv == null ? selfName() : cv.name);
            j.put("ep", YecKeyVault.epoch(c));
            db.savePacket(mid, j.toString());
            YuelTransport.get().send(j.toString());
        } catch (Exception e) { return false; }
        // wireName: YUELF|key|conv|kind|display —— 接收端据此落库，不依赖发送方路径
        String wire = "YUELF|" + key + "|" + convId + "|" + kind + "|" + name;
        // 3.9.0 文件未投递成功时进补发队列，不再出现「已送达」但对面永远收不到文件
        if (YuelTransport.get().sendMediaFile(file, wire) == 0)
            pendingMedia.put(key, file.getAbsolutePath() + "|" + wire);
        YuelBus.get().post("message");
        return true;
    }
    /** 结构化位置：真实经纬度 + 精度，对端渲染成可打开地图的位置卡片 */
    public boolean sendLocationMsg(String convId, double lat, double lng, float acc) {
        try {
            JSONObject o = new JSONObject();
            o.put("lat", lat); o.put("lng", lng); o.put("acc", (double) acc);
            return send(convId, o.toString(), 4);
        } catch (Exception e) { return false; }
    }
    // ---------- 3.0.0 红包/转账：发出→对方领取才到账，24 小时未领自动退还（QQ/微信式） ----------
    /** 发出方：本机先扣款形成待领取单据，对端只有点「领取」才入账；24h 未领由 checkRefunds 自动退还。 */
    public boolean transfer(String convId, double amount, String note, boolean gift) {
        if (amount <= 0 || isLocalConv(convId)) return false; // 3.11.0 账本会话不发起转账
        String n = note == null ? "" : note.trim();
        String tid = "t_" + YuelDb.newId();
        String tag = gift ? "红包 · " : "转账 · ";
        long now = System.currentTimeMillis();
        if (!pay(tag + (n.isEmpty() ? "未备注" : n), amount, n + "｜tid=" + tid + "｜待领取"))
            return false;
        insertLocalMessage(findOrCreateConv("u_wallet", "收付款记录", 0),
                (gift ? "发红包" : "转账") + " ¥" + amount + "（等待对方领取）", 0);
        try {
            JSONObject o = new JSONObject();
            o.put("tid", tid); o.put("amt", amount); o.put("note", n);
            o.put("gift", gift ? 1 : 0); o.put("from", selfName());
            o.put("expire", now + YuelDb.PURSE_EXPIRE_MS);
            String mid = sendEx(convId, o.toString(), gift ? 6 : 5);
            if (mid == null) { refundOut(tid, amount, gift, "发送失败"); return false; }
            YuelModels.Conv cv = conv(convId);
            YuelModels.Purse p = new YuelModels.Purse();
            p.tid=tid; p.direction="out"; p.amt=amount; p.note=n; p.gift=gift ? 1 : 0;
            p.peer=cv == null ? "" : (cv.peerId == null ? "" : cv.peerId);
            p.conv=convId; p.mid=mid; p.ts=now; p.expire=now + YuelDb.PURSE_EXPIRE_MS;
            p.state=YuelDb.P_PENDING; p.claimTs=0;
            db.putPurse(p);
            YuelBus.get().post("wallet"); YuelBus.get().post("message");
            return true;
        } catch (Exception e) {
            refundOut(tid, amount, gift, "发送异常");
            return false;
        }
    }
    private void refundOut(String tid, double amount, boolean gift, String why) {
        receive((gift ? "红包退还 · " : "转账退还 · ") + why, amount,
                "tid=" + tid + "｜原扣款已原路退回");
        insertLocalMessage(findOrCreateConv("u_wallet", "收付款记录", 0),
                (gift ? "红包" : "转账") + " ¥" + amount + " 已退还（" + why + "）", 0);
        YuelModels.Purse p = db.purse(tid);
        if (p != null) db.setPurseState(tid, YuelDb.P_REFUNDED);
        YuelBus.get().post("wallet"); YuelBus.get().post("message");
    }
    /** 接收方点「领取」：幂等入账 + 回送 claim 控制包（纳入未送达补发，丢弃也能补达） */
    public boolean claimTransfer(String tid) {
        YuelModels.Purse p = db.purse(tid);
        if (p == null || !"in".equals(p.direction)) return false;
        if (System.currentTimeMillis() > p.expire) { checkRefunds(); return false; }
        if (!db.setPurseState(tid, YuelDb.P_CLAIMED)) return false;
        receive((p.gift == 1 ? "红包收款 · " : "转账收款 · ") + (p.peer == null ? "好友" : p.peer),
                p.amt, p.note + "｜来自 " + (p.peer == null ? "" : p.peer) + "｜tid=" + tid);
        insertLocalMessage(findOrCreateConv("u_wallet", "收付款记录", 0),
                "已领取" + (p.gift == 1 ? "红包" : "转账") + " ¥" + p.amt, 0);
        sendControl(tid, "claim", p.amt, "对方已领取 ¥" + p.amt);
        // 3.8.0：领取后由本端真实「发一条消息回来」，对端聊天里出现「已收款」卡片，
        // 走 YEC 加密 + ack + 退避补发，离线也不丢；不只是静默改卡片状态。
        sendReceipt(p);
        YuelBus.get().post("wallet"); YuelBus.get().post("message");
        return true;
    }
    /** 3.8.0 收款回执消息（type=7）：QQ/微信式「已收款」卡片，作为真实网络消息发回发出方 */
    private void sendReceipt(YuelModels.Purse p) {
        try {
            // 3.11.0 回执必须发回真实好友会话，绝不回退到 u_wallet 本机账本会话
            String cid = isLocalConv(p.conv)
                    ? findOrCreateConv(p.peer == null ? "" : p.peer, "局域网好友", 0)
                    : p.conv;
            if (conv(cid) == null || isLocalConv(cid)) return;
            JSONObject o = new JSONObject();
            o.put("tid", p.tid); o.put("amt", p.amt); o.put("gift", p.gift);
            o.put("label", "已收款");
            sendEx(cid, o.toString(), 7);
        } catch (Throwable ignored) {}
    }
    /** 控制包先到、回执消息晚到或丢失时的兜底：按 tid 幂等插入一条对端「已收款」卡片 */
    private void insertReceiptIfAbsent(YuelModels.Purse p, double amt) {
        if (p == null || isLocalConv(p.conv)) return;
        try {
            android.database.Cursor c0 = db.raw("SELECT COUNT(*) FROM messages WHERE conv_id=? AND type=7"
                    + " AND body LIKE ?", new String[]{p.conv, "%" + p.tid + "%"});
            int n = 0; try { if (c0.moveToFirst()) n = c0.getInt(0); } finally { c0.close(); }
            if (n > 0) return;
            JSONObject o = new JSONObject();
            o.put("tid", p.tid); o.put("amt", amt); o.put("gift", p.gift); o.put("label", "已收款");
            insertMessage(p.conv, p.peer == null ? "" : p.peer, "对方", o.toString(),
                    System.currentTimeMillis(), 0, 7, 1);
            touchConv(p.conv, "[已收款] ¥" + String.format(java.util.Locale.CHINA, "%.2f", amt), 0);
        } catch (Throwable ignored) {}
    }

    /** 发出方主动撤回：未领取时原路退还并通知对端 */
    public boolean cancelTransfer(String tid) {
        YuelModels.Purse p = db.purse(tid);
        if (p == null || !"out".equals(p.direction) || !YuelDb.P_PENDING.equals(p.state)) return false;
        if (!db.setPurseState(tid, YuelDb.P_REFUNDED)) return false;
        receive((p.gift == 1 ? "红包退还 · " : "转账退还 · ") + "主动撤回", p.amt,
                "tid=" + tid + "｜原扣款已原路退回");
        insertLocalMessage(findOrCreateConv("u_wallet", "收付款记录", 0),
                "已撤回" + (p.gift == 1 ? "红包" : "转账") + " ¥" + p.amt, 0);
        sendControl(tid, "expire", p.amt, "已撤回并退还 ¥" + p.amt);
        YuelBus.get().post("wallet"); YuelBus.get().post("message");
        return true;
    }
    /** 3.1.0 收到 resync 后重封装：用当前纪元/新序号重新 seal 同一条消息并替换待补发密文，
     *  同时立即补发 + 宣告上线，彻底解开"旧密文永远解不开→永远不回 ack"的死锁。 */
    public synchronized void resendPacket(String pid, String peerEp) {
        if (pid == null || pid.isEmpty()) return;
        // 3.4.0：只重封装"原本就是网络消息"的记录；本地账本通知（local=1/无 packet）一律拒绝
        android.database.Cursor cu = db.raw(
                "SELECT conv_id,body,type,delivered FROM messages WHERE id=? AND mine=1"
                + " AND COALESCE(local,0)=0 AND packet IS NOT NULL", new String[]{pid});
        String cid = "", body = ""; int type = 0, delivered = 1;
        try {
            if (cu.moveToFirst()) { cid = cu.getString(0); body = cu.getString(1);
                type = cu.getInt(2); delivered = cu.getInt(3); }
        } finally { cu.close(); }
        if (delivered == 1 || body.isEmpty()) return;
        // 双保险：本地系统会话永不外发
        YuelModels.Conv lcv = conv(cid);
        if (lcv != null && "u_wallet".equals(lcv.peerId)) return;
        // 媒体包只重发索引串，不带本机绝对路径
        if (type == 1 || type == 3) {
            String[] p = body.split("\\|", 4);
            if (p.length > 2) body = "YUELF|" + p[1] + "|" + p[2];
        }
        String token = YecCrypto.sealLan(c, "msg", selfId(), "broadcast", body);
        if (token == null) return;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "msg"); j.put("id", "p" + YuelDb.newId());
            j.put("from", selfId()); j.put("name", selfName());
            j.put("conv", cid); j.put("c", token);
            j.put("ts", System.currentTimeMillis()); j.put("type", type); j.put("pid", pid);
            j.put("ep", YecKeyVault.epoch(c));
            YuelModels.Conv cv = conv(cid);
            j.put("ckind", cv == null ? 0 : cv.kind);
            j.put("cname", cv == null ? selfName() : cv.name);
            db.savePacket(pid, j.toString());
            db.exec("UPDATE messages SET last_attempt=0 WHERE id=?", pid);
            YuelTransport.get().send(j.toString());
            YuelTransport.get().sendHello(true, null);
            YuelBus.get().post("message");
        } catch (Exception ignored) {}
    }

    /** 24h 到期扫描：发出方自动退款、接收方标记已过期。由服务补发循环 + 页面回前台共同驱动。 */
    public synchronized int checkRefunds() {
        int n = 0;
        for (YuelModels.Purse p : db.expiredPurses(System.currentTimeMillis())) {
            if (!db.setPurseState(p.tid, "out".equals(p.direction) ? YuelDb.P_REFUNDED : YuelDb.P_EXPIRED)) continue;
            if ("out".equals(p.direction)) {
                receive((p.gift == 1 ? "红包退还 · " : "转账退还 · ") + "24小时未领取", p.amt,
                        "tid=" + p.tid + "｜超时自动原路退回");
                insertLocalMessage(findOrCreateConv("u_wallet", "收付款记录", 0),
                        (p.gift == 1 ? "红包" : "转账") + " ¥" + p.amt + " 超时未领取，已退还", 0);
                sendControl(p.tid, "expire", p.amt, "超时未领取，已退还 ¥" + p.amt);
            } else {
                insertLocalMessage(findOrCreateConv("u_wallet", "收付款记录", 0),
                        (p.gift == 1 ? "红包" : "转账") + " ¥" + p.amt + " 已过期，未入账", 0);
            }
            n++;
        }
        if (n > 0) { YuelBus.get().post("wallet"); YuelBus.get().post("message"); }
        return n;
    }
    /** 控制包挂在本地系统消息上，复用 delivered/ack/指数退避补发，确保领取与退还回执不丢 */
    private void sendControl(String tid, String action, double amt, String memo) {
        try {
            // local=2：控制包挂本地系统消息以复用 ack/退避补发，但不是聊天送达状态
            String cid = findOrCreateConv("u_wallet", "收付款记录", 0);
            String mid = insertMessage(cid, selfId(), selfName(), memo,
                    System.currentTimeMillis(), 1, 0, 2);
            touchConv(cid, memo, 0);
            JSONObject j = new JSONObject();
            j.put("t", "purse"); j.put("id", mid); j.put("from", selfId());
            j.put("action", action); j.put("tid", tid); j.put("amt", amt);
            YecProtocol.sign(j);
            String packet = j.toString();
            db.savePacket(mid, packet);
            YuelTransport.get().send(packet);
            YuelBus.get().post("message");
        } catch (Exception ignored) {}
    }
    /** 收到 claim / expire 控制包：只改单据状态与记账通知，绝不重复入账 */
    private void onPurseControl(JSONObject j, String ip) {
        String tid = j.optString("tid", ""), action = j.optString("action", "");
        double amt = j.optDouble("amt", 0);
        YuelModels.Purse p = db.purse(tid);
        if (p != null && "out".equals(p.direction)) {
            if ("claim".equals(action) && db.setPurseState(tid, YuelDb.P_CLAIMED)) {
                insertLocalMessage(findOrCreateConv("u_wallet", "收付款记录", 0),
                        "已领取 · 对方" + (p.gift == 1 ? "红包" : "转账") + " ¥" + amt + "（已回送）", 0);
                insertReceiptIfAbsent(p, amt);
            } else if ("expire".equals(action)) {
                db.setPurseState(tid, YuelDb.P_REFUNDED);
            }
            YuelBus.get().post("message"); YuelBus.get().post("wallet");
        } else if (p != null && "in".equals(p.direction) && "expire".equals(action)) {
            db.setPurseState(tid, YuelDb.P_EXPIRED);
            YuelBus.get().post("message"); YuelBus.get().post("wallet");
        }
        String id = j.optString("id", "");
        if (!id.isEmpty()) YuelTransport.get().sendAck(j.optString("from", ""), id, ip);
    }

    /** 2.9.0 送达契约：24h 内未确认包按 3s→10s→60s 指数退避持续补发，永不因固定次数上限丢失。
     *  序号写在密文里，对端防重放窗口自动去重，重复补发只会补 ack 不会插入重复消息。 */
    public synchronized int retryUndelivered() { return retryUndelivered(null); }

    /** 对端上线时定向补发：全通道之外再向刚上线的 IP 单播一遍，规避广播被 AP 隔离丢弃 */
    public synchronized int retryUndelivered(String targetIp) {
        if (c == null) return 0;
        long now = System.currentTimeMillis();
        long since = now - 24 * 60 * 60 * 1000L;
        if (targetIp != null && !targetIp.isEmpty()) db.resetBackoff();
        android.database.Cursor cu = db.undelivered(since, now);
        int n = 0;
        java.util.List<String> packets = new java.util.ArrayList<>();
        java.util.List<String> ids = new java.util.ArrayList<>();
        try {
            while (cu.moveToNext()) { ids.add(cu.getString(0)); packets.add(cu.getString(2)); }
        } finally { cu.close(); }
        for (int i = 0; i < packets.size(); i++) {
            YuelTransport.get().send(packets.get(i));
            if (targetIp != null && !targetIp.isEmpty() && !targetIp.startsWith("bt:"))
                YuelTransport.get().sendTo(packets.get(i), targetIp);
            db.markAttempt(ids.get(i));
            n++;
        }
        return n;
    }
    /** 任意页面回到前台都唤醒一次链路：发 HELLO + 立即补发待送达包 */
    /** 3.9.0 对端上线 / 页面回前台 / 补发周期触发：把未送达的真实媒体文件再投递一次 */
    public synchronized int flushPendingMedia() {
        if (pendingMedia.isEmpty()) return 0;
        int sent = 0;
        java.util.List<String> done = new java.util.ArrayList<>();
        for (java.util.Map.Entry<String, String> e
                : new java.util.ArrayList<>(pendingMedia.entrySet())) {
            String[] parts = e.getValue().split("\\|", 2);
            java.io.File f = new java.io.File(parts[0]);
            if (!f.exists()) { done.add(e.getKey()); continue; }
            try {
                if (YuelTransport.get().sendMediaFile(f, parts[1]) > 0) { done.add(e.getKey()); sent++; }
            } catch (Throwable ignored) {}
        }
        for (String k : done) pendingMedia.remove(k);
        return sent;
    }
    public int pendingMediaCount() { return pendingMedia.size(); }

    public void wakeLink() {
        try {
            checkRefunds();
            YuelTransport.get().sendHello(true, null);
            flushPendingMedia();
            retryUndelivered();
            YuelBus.get().post("peer");
        } catch (Throwable ignored) {}
    }

    private String insertMessage(String convId, String fromId, String fromName, String body,
                               long ts, int mine, int type) { return insertMessage(convId, fromId, fromName, body, ts, mine, type, 0); }
    private String insertMessage(String convId, String fromId, String fromName, String body,
                               long ts, int mine, int type, int local) {
        String id = "m_" + YuelDb.newId();
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("conv_id", convId);
        v.put("from_id", fromId); v.put("from_name", fromName); v.put("body", body);
        v.put("ts", ts); v.put("mine", mine); v.put("type", type);
        v.put("delivered", mine == 0 || local == 1 ? 1 : 0);
        v.put("local", local);
        db.put("messages", v);
        return id;
    }
    public void insertLocalMessage(String convId, String body, int type) {
        insertLocalMessageEx(convId, body, type);
    }
    public String insertLocalMessageEx(String convId, String body, int type) {
        String id = insertMessage(convId, selfId(), selfName(), body,
                System.currentTimeMillis(), 1, type, 1);
        touchConv(convId, body, 0);
        YuelBus.get().post("message");
        return id;
    }
    public void favoriteMessage(String msgId) {
        android.database.Cursor cu = db.raw("SELECT from_name,body FROM messages WHERE id=?", new String[]{msgId});
        try {
            if (cu.moveToFirst()) addFavorite("msg", msgId, cu.getString(0), cu.getString(1));
        } finally { cu.close(); }
    }

    /** 3.5.0 刷新局域网发现：清僵尸对端 → 立即 HELLO → 通知页面重绘 */
    public int refreshDiscovery() {
        int n = db.prunePeers();
        try { YuelTransport.get().wake(); } catch (Throwable ignored) {}
        YuelBus.get().post("peer");
        return n;
    }
    public java.util.List<YuelModels.Peer> activePeers() { return db.activePeers(); }

    /** 3.9.0 按昵称把旧会话迁移到当前在线的真实对端 id；唯一匹配才动，避免误并两个好友 */
    private void healConversationPeer(String liveId, String name) {
        if (liveId == null || liveId.isEmpty() || name == null || name.isEmpty()) return;
        try {
            android.database.Cursor same = db.raw("SELECT COUNT(*) FROM conversations WHERE peer_id=?",
                    new String[]{liveId});
            int n = 0; try { if (same.moveToFirst()) n = same.getInt(0); } finally { same.close(); }
            if (n > 0) return;
            android.database.Cursor old = db.raw("SELECT id,peer_id FROM conversations"
                    + " WHERE kind=0 AND name=? AND peer_id IS NOT NULL AND substr(peer_id,1,2)<>'u_'"
                    + " AND peer_id<>''", new String[]{name});
            String cid = "", oldPeer = ""; int cnt = 0;
            try { while (old.moveToNext()) { cnt++; if (cnt == 1) { cid = old.getString(0); oldPeer = old.getString(1); } } }
            finally { old.close(); }
            if (cnt != 1 || cid.isEmpty() || oldPeer.isEmpty()) return;
            // 3.11.0 旧对端仍在心跳窗口内说明它其实在线，不做迁移，避免两台真好友互相抢会话
            android.database.Cursor live = db.raw("SELECT COUNT(*) FROM peers WHERE id=? AND last_seen>=?",
                    new String[]{oldPeer, String.valueOf(System.currentTimeMillis() - YuelDb.PEER_WINDOW_MS)});
            int ln = 0; try { if (live.moveToFirst()) ln = live.getInt(0); } finally { live.close(); }
            if (ln > 0) return;
            db.exec("UPDATE conversations SET peer_id=? WHERE id=?", liveId, cid);
            // 单据里的 peer 字段同步，保证领取/退还回执能找到正确对端
            db.exec("UPDATE purses SET peer=? WHERE peer=?", liveId, oldPeer);
            YuelBus.get().post("conversation"); YuelBus.get().post("peer");
        } catch (Throwable ignored) {}
    }

    /** 网络收包统一入口（UDP / TCP / 蓝牙线程共用），自带对端 IP 自愈与 ack。 */
    public void onPacket(String json, String ip) {
        try {
            JSONObject j = new JSONObject(json);
            String t = j.optString("t", "");
            String from = j.optString("from", "");
            if (from.equals(selfId())) return; // 忽略本机回环
            // 3.1.0 控制包统一 HMAC 防篡改准入；msg 域本体已由 AES-256-GCM 保护，不重复签名
            if (("hello".equals(t) || "ack".equals(t) || "purse".equals(t)
                    || "call".equals(t) || "resync".equals(t)) && !YecProtocol.accept(j)) return;
            // 任意包都刷新对端 IP：WiFi 重连/换 IP 后无需等 HELLO 即可自愈
            if (!from.isEmpty() && ip != null && !ip.isEmpty() && !ip.startsWith("bt:"))
                refreshPeerIp(from, j.optString("name", ""), ip);
            if ("resync".equals(t)) {
                if (j.optString("to", "").equals(selfId()))
                    resendPacket(j.optString("pid", ""), j.optString("ep", ""));
                return;
            }
            if ("purse".equals(t)) { onPurseControl(j, ip); return; }
            if ("call".equals(t)) { com.yuel.app.net.YuelCall.get().onSignal(j, ip); return; }
            if ("hello".equals(t)) {
                String pid = j.optString("id", "");
                if (pid.isEmpty()) return;
                String via = j.optString("via", "");
                boolean bt = "bt".equals(via) || (ip != null && ip.startsWith("bt:"));
                String effIp = ip == null ? "" : ip;
                if (bt) {
                    String mac = ip != null && ip.startsWith("bt:") ? ip.substring(3) : "";
                    if (!mac.isEmpty()) com.yuel.app.net.YuelBt.get().bind(pid, mac);
                    // 蓝牙发现不覆盖 WiFi 已学到的真实 IP，避免 UDP 单播被 bt: 地址毒化
                    android.database.Cursor old = db.raw("SELECT ip FROM peers WHERE id=?", new String[]{pid});
                    String keep = null;
                    try { if (old.moveToFirst()) keep = old.getString(0); } finally { old.close(); }
                    if (keep != null && !keep.startsWith("bt:")) effIp = keep;
                    else if (mac.isEmpty()) effIp = "";
                }
                ContentValues v = new ContentValues();
                v.put("id", pid); v.put("name", j.optString("name", "YUEL 用户"));
                v.put("ip", effIp); v.put("last_seen", System.currentTimeMillis());
                // 3.7.0：对端在线状态与城市真实落库，不再只发不收
                v.put("status", j.optString("status", "在线"));
                v.put("city", j.optString("city", ""));
                db.put("peers", v);
                // 3.9.0 身份漂移自愈：对端换了 id（升级/重装/切账号）但昵称没变时，
                // 把旧会话的 peer_id 迁移到新 id，旧聊天记录与好友名原样保留、重新在线
                healConversationPeer(pid, j.optString("name", ""));
                try { YecCrypto.resyncPeer("msg", pid, j.optString("ep", "")); } catch (Throwable ignored) {}
                if (j.optInt("reply", 0) == 1 && !bt) YuelTransport.get().sendHello(false, ip);
                // 2.9.0：任意 HELLO 都视为"对端上线"信号，定向 + 全通道立即补发，
                // 覆盖对方离线 / 后台被杀 / 滑掉后台后再上线仍收不到消息的场景
                try { retryUndelivered(effIp); } catch (Throwable ignored) {}
                // 3.9.0 任意 HELLO 都视为对端上线，顺带补发此前没送到的语音/图片文件
                try { flushPendingMedia(); } catch (Throwable ignored) {}
                YuelBus.get().post("peer");
                return;
            }
            if ("msg".equals(t)) {
                String ep = j.optString("ep", "");
                String plain = YecCrypto.openLanEpoch(c, "msg", "broadcast", from, ep, j.optString("c", ""));
                String pid = j.optString("pid", "");
                if (plain == null) {
                    // 幂等重发命中重复窗口：只补 ack，不再插入消息
                    if (YecCrypto.lastLanOpen() == YecCrypto.OPEN_DUP && !pid.isEmpty())
                        YuelTransport.get().sendAck(from, pid, ip);
                    else if (!pid.isEmpty())
                        // 解密/窗口失败：主动要求发送方用新纪元重新封装，打破"一直发送中"死锁
                        YuelTransport.get().sendResync(from, pid, ep, ip);
                    return;
                }
                String cid = j.optString("conv", "");
                String name = j.optString("name", "YUEL 用户");
                String cname = j.optString("cname", "");
                if (cname.isEmpty()) cname = name;
                int kind = j.optInt("ckind", 0);
                // 3.11.0 网络消息绝不落进本机账本会话：conv 为 u_ 前缀或空时，
                // 按真实对端 id 找/建聊天会话；已有会话若 peer_id 是 u_ 也视为污染，重建。
                if (isLocalConv(cid)) {
                    cid = findOrCreateConv(from, cname, 0);
                } else {
                    YuelModels.Conv cv = conv(cid);
                    if (cv == null || isLocalConv(cv.peerId)
                            || (cv.kind == 0 && !from.equals(cv.peerId)))
                        cid = ensureConv(cid, cname, kind, from);
                }
                int mtype = j.optInt("type", 0);
                String stored = plain, summary = summaryFor(mtype, plain);
                if (mtype == 1 || mtype == 2 || mtype == 3) {
                    // 索引串 → 绑定收件箱里已落盘的真实文件；文件晚到时由 onFileReceived 回填
                    String[] seg = plain.split("\\|", 4);
                    String key = seg.length > 1 ? seg[1] : "";
                    String disp = seg.length > 2 ? seg[2] : "媒体文件";
                    String path = db.inboxPath(key);
                    stored = "YUELF|" + key + "|" + disp + "|" + (path == null ? "" : path);
                    summary = (mtype == 1 ? "[图片] " : mtype == 2 ? "[语音] " : "[文件] ") + disp;
                } else if (mtype == 5 || mtype == 6) {
                    // 3.0.0：只建「待领取」单据，绝不在收包时自动入账；领取由 claimTransfer 驱动
                    try {
                        JSONObject o = new JSONObject(plain);
                        String tid = o.optString("tid", "");
                        double amt = o.optDouble("amt", 0);
                        if (amt > 0 && db.recordTransfer(tid)) {
                            YuelModels.Purse p = new YuelModels.Purse();
                            p.tid=tid; p.direction="in"; p.amt=amt;
                            p.note=o.optString("note", ""); p.gift=o.optInt("gift", 0);
                            p.peer=name; p.conv=cid; p.mid="";
                            p.ts=j.optLong("ts", System.currentTimeMillis());
                            p.expire=o.optLong("expire", p.ts + YuelDb.PURSE_EXPIRE_MS);
                            p.state=YuelDb.P_PENDING; p.claimTs=0;
                            db.putPurse(p);
                        }
                    } catch (Exception ignored) {}
                }
                String msgId = insertMessage(cid, from, name, stored,
                        j.optLong("ts", System.currentTimeMillis()), 0, mtype);
                if (mtype == 5 || mtype == 6) {
                    try { db.updatePurseMid(new JSONObject(plain).optString("tid", ""), msgId); }
                    catch (Exception ignored) {}
                }
                boolean open = cid.equals(activeConv());
                touchConv(cid, summary, open ? 0 : 1);
                if (open) clearBadge(cid);
                if (!pid.isEmpty()) YuelTransport.get().sendAck(from, pid, ip);
                com.yuel.app.net.YuelNotify.show(c, cid, name, summary);
                YuelBus.get().post("message");
                return;
            }
            if ("ack".equals(t)) {
                String pid = j.optString("id", "");
                if (!pid.isEmpty() && j.optString("to", "").equals(selfId())) {
                    db.exec("UPDATE messages SET delivered=1 WHERE id=? AND mine=1", pid);
                    YuelTransport.get().onAckReceived();
                    YuelBus.get().post("message");
                }
            }
        } catch (Exception ignored) {}
    }

    private void refreshPeerIp(String id, String name, String ip) {
        if (id.isEmpty() || ip == null || ip.isEmpty()) return;
        android.database.Cursor c0 = db.raw("SELECT ip FROM peers WHERE id=?", new String[]{id});
        String old = null;
        try { if (c0.moveToFirst()) old = c0.getString(0); } finally { c0.close(); }
        if (ip.equals(old)) return;
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("name", name.isEmpty() ? id : name);
        v.put("ip", ip); v.put("last_seen", System.currentTimeMillis());
        // 保留已学到的状态/城市，避免 IP 自愈把它们清掉
        android.database.Cursor s0 = db.raw("SELECT COALESCE(status,''),COALESCE(city,'') FROM peers WHERE id=?", new String[]{id});
        String st = "", ct = "";
        try { if (s0.moveToFirst()) { st = s0.getString(0); ct = s0.getString(1); } } finally { s0.close(); }
        v.put("status", st); v.put("city", ct);
        db.put("peers", v);
        YuelBus.get().post("peer");
    }

    /** 收到对端会话标识但本地没有时，按对端声明的类型重建同一个 conv id */
    public String ensureConv(String cid, String name, int kind, String peerId) {
        if (isLocalConv(cid)) return findOrCreateConv(peerId, name, kind);
        YuelModels.Conv cv = conv(cid);
        if (cv != null) return cv.id;
        ContentValues v = new ContentValues();
        v.put("id", cid); v.put("name", name); v.put("summary", ""); v.put("time", "");
        v.put("avatar", (int) (Math.random() * 6)); v.put("badge", 0); v.put("pinned", 0);
        v.put("kind", kind); v.put("peer_id", kind == 0 ? peerId : "");
        v.put("updated", System.currentTimeMillis());
        db.put("conversations", v);
        YuelBus.get().post("conversation");
        return cid;
    }

    public void onFileReceived(String display, String path, String ip) {
        // 2.9.1 新协议：YUELF|key|conv|kind|name
        if (display != null && display.startsWith("YUELF|")) {
            String[] p = display.split("\\|", 6);
            String key = p.length > 1 ? p[1] : "";
            String cid = p.length > 2 ? p[2] : "";
            int kind = 3; try { kind = Integer.parseInt(p.length > 3 ? p[3] : "3"); } catch (Exception ignored) {}
            String nm = p.length > 4 ? p[4] : "媒体文件";
            if (!key.isEmpty()) {
                db.putInbox(key, path);
                boolean bound = db.bindMediaBody(key, path); // 索引消息已到 → 立即回填真实路径
                if (!cid.isEmpty() && conv(cid) != null)
                    touchConv(cid, (kind == 1 ? "[图片] " : kind == 2 ? "[语音] " : "[文件] ") + nm, 0);
                YuelBus.get().post("message");
                YuelBus.get().post("file");
                // 通知由索引消息统一发，文件到达只做真实路径回填与重绘，避免重复提醒
            }
            return;
        }
        // 旧协议（TransferActivity 手动传文件）：按真实路径落库到文件传输助手
        String cid = findOrCreateConv("u_filehelper", "文件传输助手", 0);
        insertMessage(cid, "peer", "局域网对端", "📎 " + display + " | " + path,
                System.currentTimeMillis(), 0, 3);
        touchConv(cid, "[文件] " + display, activeConv().equals(cid) ? 0 : 1);
        YuelBus.get().post("message");
        YuelBus.get().post("file");
    }
    /** 业务闭环状态：供链路诊断与 YU盾 报告展示真实数据 */
    public String status() {
        return "待送达 " + db.pendingCount() + " 包 · 待发媒体 " + pendingMediaCount()
                + " 个 · 媒体收件箱 " + db.inboxCount()
                + " 个 · 到账 " + db.transferCount() + " 笔 · 单据 " + db.purseCount(null)
                + " 张（待领取 " + db.purseCount(YuelDb.P_PENDING) + " / 已领取 "
                + db.purseCount(YuelDb.P_CLAIMED) + " / 已退还 " + db.purseCount(YuelDb.P_REFUNDED)
                + "） · 账本 " + walletCount() + " 笔 · 余额 ¥"
                + String.format(java.util.Locale.CHINA, "%.2f", balance())
                + " · 通话 " + com.yuel.app.net.YuelCall.get().status()
                + " · 活跃对端 " + db.activePeers().size() + " 台"
                + " · 来电守护 " + (com.yuel.app.net.YuelService.up() ? "前台服务在线" : "前台服务未启动")
                + " · 加密覆盖 " + YecCrypto.coverage();
    }

    // ---------- 联系人 ----------
    public boolean addContact(String id, String name) {
        if (id == null || id.trim().isEmpty()) return false;
        String cid = id.trim();
        if (cid.equals(selfId())) return false;
        String n = name == null || name.isEmpty() ? cid : name;
        ContentValues v = new ContentValues();
        v.put("id", cid); v.put("name", n);
        v.put("avatar", (int) (Math.random() * 6)); v.put("online", 1);
        String first = n.substring(0, 1).toUpperCase();
        v.put("letter", first.matches("[A-Z]") ? first : "#");
        db.put("contacts", v);
        YuelBus.get().post("contact");
        return true;
    }
    public void deleteContact(String id) {
        db.exec("DELETE FROM contacts WHERE id=?", id);
        android.database.Cursor cu = db.raw("SELECT id FROM conversations WHERE peer_id=?", new String[]{id});
        try { while (cu.moveToNext()) deleteConv(cu.getString(0)); } finally { cu.close(); }
        YuelBus.get().post("contact");
    }
    /** 从局域网已发现对端一键加好友（修复「加好友找不到人」） */
    public boolean addPeerAsContact(String peerId) {
        for (YuelModels.Peer p : db.peers())
            if (p.id.equals(peerId)) return addContact(p.id, p.name);
        return false;
    }

    // ---------- 收藏 ----------
    public String addFavorite(String kind, String refId, String title, String content) {
        String id = "f_" + YuelDb.newId();
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("kind", kind); v.put("ref_id", refId);
        v.put("title", title == null ? "" : title); v.put("content", content == null ? "" : content);
        v.put("ts", System.currentTimeMillis());
        db.put("favorites", v);
        YuelBus.get().post("favorite");
        return id;
    }
    public void deleteFavorite(String id) {
        db.exec("DELETE FROM favorites WHERE id=?", id);
        YuelBus.get().post("favorite");
    }

    // ---------- 卡包 ----------
    public String addCard(String title, String no, String note) {
        String id = "k_" + YuelDb.newId();
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("title", title); v.put("no", no);
        v.put("note", note == null ? "" : note); v.put("ts", System.currentTimeMillis());
        db.put("cards", v);
        YuelBus.get().post("card");
        return id;
    }
    public void deleteCard(String id) {
        db.exec("DELETE FROM cards WHERE id=?", id);
        YuelBus.get().post("card");
    }

    // ---------- 账号 / 资料 / 装扮 ----------
    public boolean addAccount(String name) {
        if (name == null || name.trim().isEmpty()) return false;
        ContentValues v = new ContentValues();
        v.put("id", "y_" + YuelDb.newId()); v.put("name", name.trim());
        v.put("avatar", 0); v.put("active", 0); v.put("ts", System.currentTimeMillis());
        db.put("accounts", v);
        YuelBus.get().post("account");
        return true;
    }
    public void switchAccount(String id) {
        if (id == null || id.isEmpty()) return;
        db.exec("UPDATE accounts SET active=0");
        db.exec("UPDATE accounts SET active=1 WHERE id=?", id);
        // 3.11.0 只有用户主动切换账号才改变网络身份，覆盖升级绝不自动换
        setSetting("yuel_id", id);
        setSetting("nickname", selfName());
        YuelTransport.get().sendHello(true, null);
        YuelBus.get().post("account");
    }
    public void removeAccount(String id) {
        if (id.equals(selfId())) return;
        db.exec("DELETE FROM accounts WHERE id=?", id);
        YuelBus.get().post("account");
    }
    public void updateProfile(String name, String signature, int avatar) {
        db.exec("UPDATE accounts SET name=?, avatar=? WHERE id=?", name, avatar, selfId());
        setSetting("nickname", name);
        setSetting("signature", signature);
        setSetting("avatar", String.valueOf(avatar));
        YuelTransport.get().sendHello(true, null);
        YuelBus.get().post("profile");
    }

    // ---------- 动态 / 钱包 ----------
    public void addMoment(String text) {
        if (text == null || text.trim().isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("id", "mo_" + YuelDb.newId()); v.put("author", selfName()); v.put("text", text.trim());
        v.put("image", 0); v.put("likes", 0); v.put("ts", System.currentTimeMillis());
        db.put("moments", v);
        YuelBus.get().post("moment");
    }
    public void likeMoment(String id) {
        db.exec("UPDATE moments SET likes=likes+1 WHERE id=?", id);
        YuelBus.get().post("moment");
    }
    public boolean pay(String title, double amount, String note) {
        if (amount <= 0) return false;
        // 3.1.1：本地账本不允许透支；余额不足时引导先充值，避免出现 -6.00 这类负资产
        if (balance() + 1e-6 < amount) return false;
        ContentValues v = new ContentValues();
        v.put("id", "w_" + YuelDb.newId()); v.put("title", title);
        v.put("amount", -Math.abs(amount)); v.put("ts", System.currentTimeMillis()); v.put("note", note);
        db.put("wallet", v);
        YuelBus.get().post("wallet");
        return true;
    }
    public boolean receive(String title, double amount, String note) {
        if (amount <= 0) return false;
        ContentValues v = new ContentValues();
        v.put("id", "w_" + YuelDb.newId()); v.put("title", title);
        v.put("amount", Math.abs(amount)); v.put("ts", System.currentTimeMillis()); v.put("note", note);
        db.put("wallet", v);
        YuelBus.get().post("wallet");
        return true;
    }
    /** 充值：本地账本真实入账（渠道只作记账备注，不产生真实资金往来） */
    public boolean recharge(double amount, String channel) {
        if (amount <= 0) return false;
        String ch = channel == null || channel.trim().isEmpty() ? "本地零钱" : channel.trim();
        // 3.4.0：充值纯属本机账本记账，绝不写会话、绝不上网络。
        // 旧版在此 insertLocalMessage 生成 mine=1 的系统消息，被"点按重试"重封装广播给对端。
        return receive("充值 · " + ch, amount, "充值渠道：" + ch + "（本地账本）");
    }
    /** 2.9.0 钱包真实统计：本月支出、卡包张数、近 N 笔流水（全部走 SQLite 聚合） */
    public double monthExpense() {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1);
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0);
        android.database.Cursor c = db.raw(
            "SELECT COALESCE(SUM(-amount),0) FROM wallet WHERE amount<0 AND ts>=?",
                new String[]{String.valueOf(cal.getTimeInMillis())});
        double v = 0; try { if (c.moveToFirst()) v = c.getDouble(0); } finally { c.close(); }
        return v;
    }
    public int cardCount() {
        android.database.Cursor c = db.raw("SELECT COUNT(*) FROM cards", null);
        int n = 0; try { if (c.moveToFirst()) n = c.getInt(0); } finally { c.close(); }
        return n;
    }
    public int walletCount() {
        android.database.Cursor c = db.raw("SELECT COUNT(*) FROM wallet", null);
        int n = 0; try { if (c.moveToFirst()) n = c.getInt(0); } finally { c.close(); }
        return n;
    }

    /** 充值累计与笔数（SQL 聚合，供钱包页统计） */
    public double rechargeTotal() {
        android.database.Cursor c = db.raw(
            "SELECT COALESCE(SUM(amount),0), COUNT(*) FROM wallet WHERE title LIKE '充值 · %'", null);
        double v = 0;
        try { if (c.moveToFirst()) v = c.getDouble(0); } finally { c.close(); }
        return v;
    }
    public int walletRechargeCount() {
        android.database.Cursor c = db.raw("SELECT COUNT(*) FROM wallet WHERE title LIKE '充值 · %'", null);
        int n = 0; try { if (c.moveToFirst()) n = c.getInt(0); } finally { c.close(); }
        return n;
    }
    public double balance() {
        android.database.Cursor c = db.raw("SELECT COALESCE(SUM(amount),0) FROM wallet", null);
        double r = 0; try { if (c.moveToFirst()) r = c.getDouble(0); } finally { c.close(); }
        return r;
    }

    /** 二维码协议统一执行（相机扫码 / 相册扫码 / 外部链接共用） */
    public String applyQr(String payload) { return YuelRouter.apply(c, payload); }
}
