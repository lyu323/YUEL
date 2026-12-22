package com.yuel.app.data;

import android.content.ContentValues;
import android.content.Context;

import com.yuel.app.core.yec.YecCrypto;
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
    private final Context c;
    private final YuelDb db;
    private static volatile String ACTIVE_CONV = "";
    public static void setActiveConv(String id) { ACTIVE_CONV = id == null ? "" : id; }
    public static String activeConv() { return ACTIVE_CONV; }

    private YuelRepo(Context ctx) { c = ctx; db = YuelDb.get(ctx); ensureAccount(); }

    private void ensureAccount() {
        if (db.activeAccount() == null) {
            ContentValues v = new ContentValues();
            v.put("id", "y_" + YuelDb.newId()); v.put("name", "林囚宇");
            v.put("avatar", 0); v.put("active", 1); v.put("ts", System.currentTimeMillis());
            db.put("accounts", v);
        }
    }
    public String selfId() {
        YuelModels.Account a = db.activeAccount();
        return a == null ? "y_unknown" : a.id;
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
    public boolean send(String convId, String text, int type) {
        if (text == null || text.trim().isEmpty()) return false;
        String body = YecStabilityGuard.limitText(text.trim());
        long ts = System.currentTimeMillis();
        String mid = insertMessage(convId, selfId(), selfName(), body, ts, 1, type);
        touchConv(convId, type == 1 ? "[图片] " + body : type == 3 ? "[文件] " + body : body, 0);
        String token = YecCrypto.sealLan(c, "msg", selfId(), "broadcast", body);
        if (token == null) return false;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "msg"); j.put("id", "p" + YuelDb.newId());
            j.put("from", selfId()); j.put("name", selfName());
            j.put("conv", convId); j.put("c", token); j.put("ts", ts); j.put("type", type);
            j.put("pid", mid);
            YuelModels.Conv cv = conv(convId);
            j.put("ckind", cv == null ? 0 : cv.kind);
            j.put("cname", cv == null ? selfName() : cv.name);
            // 全通道发送：UDP 广播 + 所有已知对端单播 + 蓝牙链路；不再只打一个可能过期的 IP
            String packet = j.toString();
            db.savePacket(mid, packet);
            YuelTransport.get().send(packet);
        } catch (Exception e) { return false; }
        YuelBus.get().post("message");
        return true;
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
    public void wakeLink() {
        try {
            YuelTransport.get().sendHello(true, null);
            retryUndelivered();
            YuelBus.get().post("peer");
        } catch (Throwable ignored) {}
    }

    private String insertMessage(String convId, String fromId, String fromName, String body,
                               long ts, int mine, int type) {
        String id = "m_" + YuelDb.newId();
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("conv_id", convId);
        v.put("from_id", fromId); v.put("from_name", fromName); v.put("body", body);
        v.put("ts", ts); v.put("mine", mine); v.put("type", type);
        v.put("delivered", mine == 0 ? 1 : 0);
        db.put("messages", v);
        return id;
    }
    public void insertLocalMessage(String convId, String body, int type) {
        insertMessage(convId, selfId(), selfName(), body, System.currentTimeMillis(), 1, type);
        touchConv(convId, body, 0);
        YuelBus.get().post("message");
    }
    public void favoriteMessage(String msgId) {
        android.database.Cursor cu = db.raw("SELECT from_name,body FROM messages WHERE id=?", new String[]{msgId});
        try {
            if (cu.moveToFirst()) addFavorite("msg", msgId, cu.getString(0), cu.getString(1));
        } finally { cu.close(); }
    }

    /** 网络收包统一入口（UDP / TCP / 蓝牙线程共用），自带对端 IP 自愈与 ack。 */
    public void onPacket(String json, String ip) {
        try {
            JSONObject j = new JSONObject(json);
            String t = j.optString("t", "");
            String from = j.optString("from", "");
            if (from.equals(selfId())) return; // 忽略本机回环
            // 任意包都刷新对端 IP：WiFi 重连/换 IP 后无需等 HELLO 即可自愈
            if (!from.isEmpty() && ip != null && !ip.isEmpty() && !ip.startsWith("bt:"))
                refreshPeerIp(from, j.optString("name", ""), ip);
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
                db.put("peers", v);
                if (j.optInt("reply", 0) == 1 && !bt) YuelTransport.get().sendHello(false, ip);
                // 2.9.0：任意 HELLO 都视为"对端上线"信号，定向 + 全通道立即补发，
                // 覆盖对方离线 / 后台被杀 / 滑掉后台后再上线仍收不到消息的场景
                try { retryUndelivered(effIp); } catch (Throwable ignored) {}
                YuelBus.get().post("peer");
                return;
            }
            if ("msg".equals(t)) {
                String plain = YecCrypto.openLan(c, "msg", "broadcast", from, j.optString("c", ""));
                String pid = j.optString("pid", "");
                if (plain == null) {
                    // 幂等重发命中重复窗口：只补 ack，不再插入消息
                    if (YecCrypto.lastLanOpen() == YecCrypto.OPEN_DUP && !pid.isEmpty())
                        YuelTransport.get().sendAck(from, pid, ip);
                    return;
                }
                String cid = j.optString("conv", "");
                String name = j.optString("name", "YUEL 用户");
                int kind = j.optInt("ckind", 0);
                YuelModels.Conv cv = conv(cid);
                if (cv == null || (cv.kind == 0 && !from.equals(cv.peerId)))
                    cid = ensureConv(cid, name, kind, from);
                insertMessage(cid, from, name, plain,
                        j.optLong("ts", System.currentTimeMillis()), 0, j.optInt("type", 0));
                boolean open = cid.equals(activeConv());
                touchConv(cid, plain, open ? 0 : 1);
                if (open) clearBadge(cid);
                if (!pid.isEmpty()) YuelTransport.get().sendAck(from, pid, ip);
                com.yuel.app.net.YuelNotify.show(c, cid, name, plain);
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
        db.put("peers", v);
        YuelBus.get().post("peer");
    }

    /** 收到对端会话标识但本地没有时，按对端声明的类型重建同一个 conv id */
    public String ensureConv(String cid, String name, int kind, String peerId) {
        if (cid == null || cid.isEmpty()) return findOrCreateConv(peerId, name, kind);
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
        String cid = findOrCreateConv("u_filehelper", "文件传输助手", 0);
        insertMessage(cid, "peer", "局域网对端", display + " → " + path,
                System.currentTimeMillis(), 0, 3);
        touchConv(cid, display, activeConv().equals(cid) ? 0 : 1);
        YuelBus.get().post("file");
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
        db.exec("UPDATE accounts SET active=0");
        db.exec("UPDATE accounts SET active=1 WHERE id=?", id);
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
        boolean ok = receive("充值 · " + ch, amount, "充值渠道：" + ch + "（本地账本）");
        if (ok) {
            insertLocalMessage(findOrCreateConv("u_wallet", "收付款记录", 0),
                    "充值 ¥" + amount + "（" + ch + "）", 0);
        }
        return ok;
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
