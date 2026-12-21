package com.yuel.app.data;

import android.content.ContentValues;
import android.content.Context;

import com.yuel.app.core.yec.YecCrypto;
import com.yuel.app.core.yec.YecKeyVault;
import com.yuel.app.net.YuelTransport;

import org.json.JSONObject;

/** YUEL 2.0.0 真实业务门面：页面只从这里读写 SQLite / 发送局域网包。 */
public final class YuelRepo {
    private static YuelRepo I;
    public static synchronized YuelRepo get(Context c) {
        if (I == null) I = new YuelRepo(c.getApplicationContext());
        return I;
    }
    private final Context c;
    private final YuelDb db;
    private final String selfId, selfName;

    private YuelRepo(Context ctx) {
        c = ctx; db = YuelDb.get(ctx);
        selfId = "y_" + YecKeyVault.identity(ctx);
        selfName = db.setting("nickname", "YUEL 用户");
    }
    public String selfId() { return selfId; }
    public String selfName() { return db.setting("nickname", "YUEL 用户"); }
    public YuelDb db() { return db; }

    public String setting(String k, String d) { return db.setting(k, d); }
    public void setSetting(String k, String v) { db.setSetting(k, v); }

    // ---------- 会话 ----------
    public YuelModels.Conv conv(String id) {
        for (YuelModels.Conv x : db.convs(-1)) if (x.id.equals(id)) return x;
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
        v.put("id", id); v.put("name", name); v.put("summary", kind == 2 ? "# 频道 · 新建频道" : "新会话，打个招呼吧");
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
        return id;
    }
    public void touchConv(String id, String summary, int badgeDelta) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA);
        db.exec("UPDATE conversations SET summary=?, time=?, updated=?, badge=MAX(0,badge+?) WHERE id=?",
                summary, f.format(new java.util.Date()), System.currentTimeMillis(), badgeDelta, id);
    }
    public void clearBadge(String id) { db.exec("UPDATE conversations SET badge=0 WHERE id=?", id); }
    public void deleteConv(String id) {
        db.exec("DELETE FROM conversations WHERE id=?", id);
        db.exec("DELETE FROM messages WHERE conv_id=?", id);
        YuelBus.get().post("conversation");
    }

    // ---------- 消息：真实加密 + 真实局域网发送 ----------
    public boolean sendText(String convId, String text) {
        if (text == null || text.trim().isEmpty()) return false;
        String body = com.yuel.app.core.yec.YecStabilityGuard.limitText(text.trim());
        long ts = System.currentTimeMillis();
        insertMessage(convId, selfId, selfName, body, ts, 1, 0);
        touchConv(convId, body, 0);
        // YEC/1 真实加密：AES-256-GCM 域 msg，AAD 绑定 canonical(selfId, broadcast)
        String token = YecCrypto.seal(c, "msg", ts, selfId, "broadcast", body);
        if (token == null) return false;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "msg"); j.put("id", "p" + YuelDb.newId());
            j.put("from", selfId); j.put("name", selfName);
            j.put("conv", convId); j.put("c", token); j.put("ts", ts);
            YuelTransport.get().send(j.toString());
        } catch (Exception e) { return false; }
        YuelBus.get().post("message");
        return true;
    }
    private void insertMessage(String convId, String fromId, String fromName, String body,
                               long ts, int mine, int type) {
        ContentValues v = new ContentValues();
        v.put("id", "m_" + YuelDb.newId()); v.put("conv_id", convId);
        v.put("from_id", fromId); v.put("from_name", fromName); v.put("body", body);
        v.put("ts", ts); v.put("mine", mine); v.put("type", type);
        db.put("messages", v);
    }
    public void insertLocalMessage(String convId, String body, int type) {
        insertMessage(convId, selfId, selfName, body, System.currentTimeMillis(), 1, type);
        touchConv(convId, body, 0);
        YuelBus.get().post("message");
    }

    /** 网络收包统一入口（Transport 线程调用） */
    public void onPacket(String json, String ip) {
        try {
            JSONObject j = new JSONObject(json);
            String t = j.optString("t", "");
            if ("hello".equals(t)) {
                String pid = j.optString("id", "");
                if (pid.isEmpty() || pid.equals(selfId)) return;
                ContentValues v = new ContentValues();
                v.put("id", pid); v.put("name", j.optString("name", "YUEL 用户"));
                v.put("ip", ip); v.put("last_seen", System.currentTimeMillis());
                db.put("peers", v);
                if (j.optInt("reply", 0) == 1) YuelTransport.get().sendHello(false, ip);
                YuelBus.get().post("peer");
                return;
            }
            if ("msg".equals(t)) {
                String from = j.optString("from", "");
                if (from.isEmpty() || from.equals(selfId)) return; // 忽略本机广播回环
                String plain = YecCrypto.open(c, "msg", "broadcast", from, j.optString("c", ""));
                if (plain == null) return; // 篡改/重放/跨域 fail-closed
                String cid = findOrCreateConv(from, j.optString("name", "YUEL 用户"), 0);
                insertMessage(cid, from, j.optString("name", "YUEL 用户"), plain,
                        j.optLong("ts", System.currentTimeMillis()), 0, 0);
                touchConv(cid, plain, 1);
                YuelBus.get().post("message");
            }
        } catch (Exception ignored) {}
    }
    public void onFileReceived(String display, String path, String ip) {
        String cid = findOrCreateConv("u_filehelper", "文件传输助手", 0);
        insertMessage(cid, "peer", "局域网对端", display + " → " + path,
                System.currentTimeMillis(), 0, 3);
        touchConv(cid, display, 1);
        YuelBus.get().post("file");
    }

    // ---------- 联系人 / 频道 / 动态 / 钱包 ----------
    public boolean addContact(String id, String name) {
        if (id == null || id.trim().isEmpty()) return false;
        String cid = id.trim();
        ContentValues v = new ContentValues();
        v.put("id", cid); v.put("name", name == null || name.isEmpty() ? cid : name);
        v.put("avatar", (int) (Math.random() * 6)); v.put("online", 0);
        String first = (name == null || name.isEmpty() ? cid : name).substring(0, 1).toUpperCase();
        v.put("letter", first.matches("[A-Z]") ? first : "#");
        db.put("contacts", v);
        YuelBus.get().post("contact");
        return true;
    }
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
    public double balance() {
        android.database.Cursor c = db.raw("SELECT COALESCE(SUM(amount),0) FROM wallet", null);
        double r = 0; try { if (c.moveToFirst()) r = c.getDouble(0); } finally { c.close(); }
        return r;
    }
}
