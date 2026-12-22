package com.yuel.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.yuel.app.core.yec.YecKeyVault;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** YUEL 2.0.0 真实持久化：7 张 SQLite 表 + 首次启动落库初始数据。 */
public final class YuelDb extends SQLiteOpenHelper {
    private static final String PURSE_SQL = "CREATE TABLE purses(tid TEXT PRIMARY KEY, direction TEXT, amt REAL, note TEXT, gift INTEGER, peer TEXT, conv TEXT, mid TEXT, ts INTEGER, expire INTEGER, state TEXT, claim_ts INTEGER)";
    public static final String NAME = "yuel.db";
    public static final int VER = 13;
    private static YuelDb I;

    public static synchronized YuelDb get(Context c) {
        if (I == null) I = new YuelDb(c.getApplicationContext());
        return I;
    }

    private final Context ctx;
    private YuelDb(Context c) { super(c, NAME, null, VER); ctx = c.getApplicationContext(); }
    /** 3.11.0 唯一身份源：安装级固定 salt（SharedPreferences）派生，覆盖升级/备份恢复都不变。
     *  此前 yuel_salt 是 onCreate 里随机 UUID 存 SQLite，DB 一重建 id 就换，对端看到「新账号」。 */
    public String stableId() { return "y_" + YecKeyVault.identity(ctx); }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE conversations(id TEXT PRIMARY KEY, name TEXT, summary TEXT, time TEXT, avatar INTEGER, badge INTEGER, pinned INTEGER, kind INTEGER, peer_id TEXT, updated INTEGER)");
        d.execSQL("CREATE TABLE contacts(id TEXT PRIMARY KEY, name TEXT, avatar INTEGER, online INTEGER, letter TEXT)");
        d.execSQL("CREATE TABLE messages(id TEXT PRIMARY KEY, conv_id TEXT, from_id TEXT, from_name TEXT, body TEXT, ts INTEGER, mine INTEGER, type INTEGER, delivered INTEGER DEFAULT 0, packet TEXT, attempts INTEGER DEFAULT 0, last_attempt INTEGER DEFAULT 0, local INTEGER DEFAULT 0)");
        d.execSQL("CREATE TABLE moments(id TEXT PRIMARY KEY, author TEXT, text TEXT, image INTEGER, likes INTEGER, ts INTEGER)");
        d.execSQL("CREATE TABLE wallet(id TEXT PRIMARY KEY, title TEXT, amount REAL, ts INTEGER, note TEXT)");
        d.execSQL("CREATE TABLE peers(id TEXT PRIMARY KEY, name TEXT, ip TEXT, last_seen INTEGER, status TEXT DEFAULT '', city TEXT DEFAULT '')");
        d.execSQL("CREATE TABLE settings(k TEXT PRIMARY KEY, v TEXT)");
        d.execSQL("CREATE TABLE favorites(id TEXT PRIMARY KEY, kind TEXT, ref_id TEXT, title TEXT, content TEXT, ts INTEGER)");
        d.execSQL("CREATE TABLE cards(id TEXT PRIMARY KEY, title TEXT, no TEXT, note TEXT, ts INTEGER)");
        d.execSQL("CREATE TABLE accounts(id TEXT PRIMARY KEY, name TEXT, avatar INTEGER, active INTEGER, ts INTEGER)");
        d.execSQL("CREATE TABLE scans(id TEXT PRIMARY KEY, content TEXT, kind TEXT, result TEXT, ts INTEGER)");
        d.execSQL("CREATE TABLE inbox(key TEXT PRIMARY KEY, path TEXT, ts INTEGER)");
        d.execSQL("CREATE TABLE transfers(tid TEXT PRIMARY KEY, ts INTEGER)");
        d.execSQL(PURSE_SQL);
        seed(d);
    }
    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) {
        if (a < 13) {
            // 3.11.0 身份归一 + 会话串台清理
            final String sid = stableId();
            try {
                Cursor cu = d.rawQuery("SELECT id,name,avatar,ts FROM accounts WHERE active=1 LIMIT 1", null);
                String cur = "", nm = "林囚宇"; int av = 0; long ts = System.currentTimeMillis();
                try { if (cu.moveToFirst()) { cur=cu.getString(0); nm=cu.getString(1); av=cu.getInt(2); ts=cu.getLong(3); } }
                finally { cu.close(); }
                if (!sid.equals(cur)) {
                    // 账号行换到稳定 id，昵称/头像/时间原样保留；旧 id 行删除，避免多账号列表出现幽灵账号
                    d.delete("accounts", "id=?", new String[]{sid});
                    if (!cur.isEmpty()) d.delete("accounts", "id=?", new String[]{cur});
                    ContentValues v = new ContentValues();
                    v.put("id", sid); v.put("name", nm == null ? "林囚宇" : nm);
                    v.put("avatar", av); v.put("active", 1); v.put("ts", ts);
                    d.insertWithOnConflict("accounts", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);
                    // 会话与单据里指向旧本机 id 的引用同步（极少见，但避免自指）
                    if (!cur.isEmpty()) {
                        d.execSQL("UPDATE conversations SET peer_id=? WHERE peer_id=?", new Object[]{sid, cur});
                        d.execSQL("UPDATE purses SET peer=? WHERE peer=?", new Object[]{sid, cur});
                    }
                }
                setRaw(d, "yuel_id", sid);
                setRaw(d, "yuel_salt", sid.substring(2));
            } catch (Throwable ignored) {}
            // u_wallet 是硬编码的本地账本会话，两台设备 id 相同。此前 sendEx 会把该 conv 原样
            // 发到网络，对端 ensureConv 直接命中自己的 u_wallet，好友消息被塞进「收付款记录」。
            // 清掉被串台污染的网络消息（local=0），只保留本机账本记录。
            try {
                d.execSQL("DELETE FROM messages WHERE conv_id IN "
                        + "(SELECT id FROM conversations WHERE peer_id='u_wallet') AND local=0");
                d.execSQL("UPDATE conversations SET badge=0 WHERE peer_id='u_wallet'");
            } catch (Throwable ignored) {}
        }
        if (a < 12) {
            // 3.9.0 身份漂移修复：覆盖升级/备份恢复后 accounts 可能与安装级 yuel_id 不一致，
            // 导致 selfId 变化、对端把本机当新好友、旧会话显示「等待对方上线」、名字全变。
            // 这里把活跃账号对齐回 yuel_id，只补身份、不动任何外观设置与聊天数据。
            try {
                Cursor y = d.rawQuery("SELECT v FROM settings WHERE k='yuel_id'", null);
                String aid = "";
                try { if (y.moveToFirst()) aid = y.getString(0); } finally { y.close(); }
                if (aid != null && aid.startsWith("y_")) {
                    Cursor ac = d.rawQuery("SELECT COUNT(*) FROM accounts WHERE active=1", null);
                    int n = 0; try { if (ac.moveToFirst()) n = ac.getInt(0); } finally { ac.close(); }
                    if (n == 0) {
                        ContentValues v = new ContentValues();
                        v.put("id", aid); v.put("name", "林囚宇");
                        v.put("avatar", 0); v.put("active", 1);
                        v.put("ts", System.currentTimeMillis());
                        d.insertWithOnConflict("accounts", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);
                    } else {
                        Cursor idc = d.rawQuery("SELECT id FROM accounts WHERE active=1 LIMIT 1", null);
                        String cur = "";
                        try { if (idc.moveToFirst()) cur = idc.getString(0); } finally { idc.close(); }
                        if (cur != null && !cur.isEmpty() && !cur.equals(aid))
                            setRaw(d, "yuel_id", cur); // 账号为准，保持现有会话引用不变
                    }
                }
            } catch (Throwable ignored) {}
        }
        // 2.1.0：增量建新表，旧数据（会话/联系人/消息/账本）完整保留
        if (a < 2) {
            d.execSQL("CREATE TABLE IF NOT EXISTS favorites(id TEXT PRIMARY KEY, kind TEXT, ref_id TEXT, title TEXT, content TEXT, ts INTEGER)");
            d.execSQL("CREATE TABLE IF NOT EXISTS cards(id TEXT PRIMARY KEY, title TEXT, no TEXT, note TEXT, ts INTEGER)");
            d.execSQL("CREATE TABLE IF NOT EXISTS accounts(id TEXT PRIMARY KEY, name TEXT, avatar INTEGER, active INTEGER, ts INTEGER)");
        }
        if (a < 2) {
            d.execSQL("CREATE TABLE IF NOT EXISTS scans(id TEXT PRIMARY KEY, content TEXT, kind TEXT, result TEXT, ts INTEGER)");
        }
        if (a < 3) {
            // 2.2.0：精准清除 1.x/2.x 的本地演示行，保留用户自己产生的真实数据
            d.execSQL("DELETE FROM conversations WHERE id IN ('c_lin','c_news','c_group','c_game','c_team','c_sec','c_pc','ch_game','ch_king')");
            d.execSQL("DELETE FROM contacts WHERE id IN ('u_lin','u_news','u_game','u_team','u_sec','u_pc','u_id')");
            d.execSQL("DELETE FROM messages WHERE id LIKE 'm_seed_%' OR conv_id IN ('c_lin','c_news','c_group','c_game','c_team','c_sec','c_pc','ch_game','ch_king')");
            d.execSQL("DELETE FROM moments WHERE id IN ('mo_0','mo_1','mo_2')");
            try { d.execSQL("ALTER TABLE messages ADD COLUMN delivered INTEGER DEFAULT 0"); }
            catch (Exception ignored) {}
            setRaw(d, "signature", "");
            setRaw(d, "member", "0");
            setRaw(d, "status", "在线");
            // 演示 YUEL 号改为真实账号身份
            Cursor cu = d.rawQuery("SELECT id FROM accounts WHERE active=1 LIMIT 1", null);
            String aid = "";
            try { if (cu.moveToFirst()) aid = cu.getString(0); } finally { cu.close(); }
            if (!aid.isEmpty()) setRaw(d, "yuel_id", aid);
        }
        if (a < 4) {
            try { d.execSQL("ALTER TABLE messages ADD COLUMN packet TEXT"); } catch (Exception ignored) {}
            try { d.execSQL("ALTER TABLE messages ADD COLUMN attempts INTEGER DEFAULT 0"); } catch (Exception ignored) {}
            d.execSQL("CREATE TABLE IF NOT EXISTS scans(id TEXT PRIMARY KEY, content TEXT, kind TEXT, result TEXT, ts INTEGER)");
        }
        if (a < 7) {
            d.execSQL("CREATE TABLE IF NOT EXISTS " + PURSE_SQL.substring("CREATE TABLE ".length()));
        }
        if (a < 11) {
            // 3.7.0：HELLO 里的在线状态/城市此前发了也不落库（状态甚至只发 status 不收），
            // 对端永远看不到。补两列承载真实对端资料。
            try { d.execSQL("ALTER TABLE peers ADD COLUMN status TEXT DEFAULT ''"); }
            catch (Exception ignored) {}
            try { d.execSQL("ALTER TABLE peers ADD COLUMN city TEXT DEFAULT ''"); }
            catch (Exception ignored) {}
        }
        if (a < 10) {
            // 3.5.0：长期累积的过时对端（重装/切账号/IP 变更后旧 id 不再上报）会让
            // 加好友页在不同设备上显示不同列表，也会让通话 invite 打到过期 IP / 过期 selfId。
            // 迁移时清掉 60 秒无心跳且未被任何会话引用的僵尸行。
            d.execSQL("DELETE FROM peers WHERE last_seen < " + (System.currentTimeMillis() - 60000L)
                    + " AND id NOT IN (SELECT COALESCE(peer_id,'') FROM conversations)");
        }
        if (a < 9) {
            // 3.4.0：本地账本通知与真实网络消息分列。此前 insertLocalMessage 落 mine=1/delivered=0，
            // 点「未送达·点按重试」会经 resendPacket 把充值通知广播给对端，造成"本地充值却发消息"。
            try { d.execSQL("ALTER TABLE messages ADD COLUMN local INTEGER DEFAULT 0"); }
            catch (Exception ignored) {}
            // 系统会话（peer_id=u_wallet）里的消息一律标为本地，永不进补发/重封装链路
            d.execSQL("UPDATE messages SET local=1 WHERE conv_id IN "
                    + "(SELECT id FROM conversations WHERE peer_id='u_wallet')");
            // local=2：claim/expire 控制包，仍需走 ack/补发，但不参与 msg 重封装、不显示聊天送达状态
            d.execSQL("UPDATE messages SET local=2 WHERE local=1 AND packet LIKE '%\"t\":\"purse\"%'");
            // 清掉历史误发的充值通知及其待送达密文
            d.execSQL("DELETE FROM messages WHERE local=1 AND body LIKE '充值 ¥%'");
            d.execSQL("UPDATE messages SET packet=NULL, delivered=1 WHERE local=1");
        }
        if (a < 8) {
            // 3.1.1：onCreate 早期版本漏建 last_attempt，新装/清数据后 undelivered() 直接抛
            // SQLiteException，导致 YEC 自检与 YU盾 报告双双异常、安全中心只剩骨架、补发链路瘫痪。
            try { d.execSQL("ALTER TABLE messages ADD COLUMN last_attempt INTEGER DEFAULT 0"); }
            catch (Exception ignored) {}
        }
        if (a < 6) {
            // 2.9.1：真实媒体跨设备落盘绑定 + 转账到账幂等
            d.execSQL("CREATE TABLE IF NOT EXISTS inbox(key TEXT PRIMARY KEY, path TEXT, ts INTEGER)");
            d.execSQL("CREATE TABLE IF NOT EXISTS transfers(tid TEXT PRIMARY KEY, ts INTEGER)");
        }
        if (a < 5) {
            // 2.9.0：退避时间戳，补发不再因固定 attempts 上限被永久丢弃
            try { d.execSQL("ALTER TABLE messages ADD COLUMN last_attempt INTEGER DEFAULT 0"); }
            catch (Exception ignored) {}
            d.execSQL("CREATE TABLE IF NOT EXISTS scans(id TEXT PRIMARY KEY, content TEXT, kind TEXT, result TEXT, ts INTEGER)");
        }
    }

    private void seed(SQLiteDatabase d) {
        long now = System.currentTimeMillis();
        // 2.2.0：不再写入任何演示会话/联系人/频道/消息/动态，全部由真实操作产生
        setRaw(d, "yuel_salt", stableId().substring(2));
        setRaw(d, "night", "0");
        setRaw(d, "icon", "default");
        setRaw(d, "status", "在线");
        setRaw(d, "city", "桂平");
        setRaw(d, "member", "0");
        setRaw(d, "avatar", "0");
        setRaw(d, "signature", "");
        // 初始真实账号：安装级身份派生
        String aid = stableId();
        setRaw(d, "nickname", "林囚宇");
        setRaw(d, "yuel_id", aid);
        ContentValues ac = new ContentValues();
        ac.put("id", aid); ac.put("name", "林囚宇");
        ac.put("avatar", 0); ac.put("active", 1); ac.put("ts", now);
        d.insert("accounts", null, ac);
    }

    private static String identitySeed(SQLiteDatabase d) {
        // 与 YecKeyVault 身份同源：安装级固定 salt → HKDF → hex
        Cursor c = d.rawQuery("SELECT v FROM settings WHERE k='yuel_salt'", null);
        String salt = "";
        try { if (c.moveToFirst()) salt = c.getString(0); } finally { c.close(); }
        return salt.length() >= 16 ? salt.substring(0, 16) : "0000000000000000";
    }
    public String stableIdHex() { return stableId().substring(2); }
    private static void setRaw(SQLiteDatabase d, String k, String v) {
        ContentValues c = new ContentValues(); c.put("k", k); c.put("v", v);
        d.insertWithOnConflict("settings", null, c, SQLiteDatabase.CONFLICT_REPLACE);
    }
    public static String newId() { return UUID.randomUUID().toString().replace("-", "").substring(0, 16); }

    public synchronized String setting(String k, String def) {
        Cursor c = getReadableDatabase().rawQuery("SELECT v FROM settings WHERE k=?", new String[]{k});
        String r = def;
        try { if (c.moveToFirst()) r = c.getString(0); } finally { c.close(); }
        return r;
    }
    public synchronized void setSetting(String k, String v) {
        setRaw(getWritableDatabase(), k, v);
    }
    public synchronized void put(String table, ContentValues v) {
        getWritableDatabase().insertWithOnConflict(table, null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }
    public synchronized void exec(String sql, Object... args) {
        String[] a = new String[args.length];
        for (int i = 0; i < args.length; i++) a[i] = String.valueOf(args[i]);
        getWritableDatabase().execSQL(sql, a);
    }
    public synchronized Cursor raw(String sql, String[] args) {
        return getReadableDatabase().rawQuery(sql, args);
    }
    public synchronized List<YuelModels.Conv> convs(int kind) {
        List<YuelModels.Conv> out = new ArrayList<>();
        String sql = "SELECT id,name,summary,time,avatar,badge,pinned,kind,peer_id,updated FROM conversations"
                + (kind < 0 ? "" : " WHERE kind=?") + " ORDER BY pinned DESC, updated DESC";
        Cursor c = raw(sql, kind < 0 ? null : new String[]{String.valueOf(kind)});
        try {
            while (c.moveToNext()) {
                YuelModels.Conv x = new YuelModels.Conv();
                x.id=c.getString(0); x.name=c.getString(1); x.summary=c.getString(2); x.time=c.getString(3);
                x.avatar=c.getInt(4); x.badge=c.getInt(5); x.pinned=c.getInt(6); x.kind=c.getInt(7);
                x.peerId=c.getString(8); x.updated=c.getLong(9);
                out.add(x);
            }
        } finally { c.close(); }
        return out;
    }
    public synchronized List<YuelModels.Contact> contacts(String q) {
        List<YuelModels.Contact> out = new ArrayList<>();
        String sql = "SELECT id,name,avatar,online,letter FROM contacts";
        String[] a = null;
        if (q != null && !q.trim().isEmpty()) { sql += " WHERE name LIKE ? OR id LIKE ?"; a = new String[]{"%" + q + "%", "%" + q + "%"}; }
        sql += " ORDER BY letter, name";
        Cursor c = raw(sql, a);
        try {
            while (c.moveToNext()) {
                YuelModels.Contact x = new YuelModels.Contact();
                x.id=c.getString(0); x.name=c.getString(1); x.avatar=c.getInt(2);
                x.online=c.getInt(3); x.letter=c.getString(4);
                out.add(x);
            }
        } finally { c.close(); }
        return out;
    }
    public synchronized List<YuelModels.Message> messages(String convId) {
        List<YuelModels.Message> out = new ArrayList<>();
        Cursor c = raw("SELECT id,conv_id,from_id,from_name,body,ts,mine,type,COALESCE(delivered,0),COALESCE(local,0) FROM messages WHERE conv_id=? ORDER BY ts ASC", new String[]{convId});
        try {
            while (c.moveToNext()) {
                YuelModels.Message m = new YuelModels.Message();
                m.id=c.getString(0); m.convId=c.getString(1); m.fromId=c.getString(2); m.fromName=c.getString(3);
                m.body=c.getString(4); m.ts=c.getLong(5); m.mine=c.getInt(6); m.type=c.getInt(7);
                m.delivered=c.getInt(8); m.local=c.getInt(9);
                out.add(m);
            }
        } finally { c.close(); }
        return out;
    }
    public synchronized List<YuelModels.Moment> moments() {
        List<YuelModels.Moment> out = new ArrayList<>();
        Cursor c = raw("SELECT id,author,text,image,likes,ts FROM moments ORDER BY ts DESC", null);
        try {
            while (c.moveToNext()) {
                YuelModels.Moment m = new YuelModels.Moment();
                m.id=c.getString(0); m.author=c.getString(1); m.text=c.getString(2);
                m.image=c.getInt(3); m.likes=c.getInt(4); m.ts=c.getLong(5);
                out.add(m);
            }
        } finally { c.close(); }
        return out;
    }
    public synchronized List<YuelModels.WalletEntry> wallet() {
        List<YuelModels.WalletEntry> out = new ArrayList<>();
        Cursor c = raw("SELECT id,title,amount,ts,note FROM wallet ORDER BY ts DESC", null);
        try {
            while (c.moveToNext()) {
                YuelModels.WalletEntry w = new YuelModels.WalletEntry();
                w.id=c.getString(0); w.title=c.getString(1); w.amount=c.getDouble(2);
                w.ts=c.getLong(3); w.note=c.getString(4);
                out.add(w);
            }
        } finally { c.close(); }
        return out;
    }
    /** 未确认送达、仍在重试窗口内的本端消息包（含原始 JSON，供幂等重发） */
    /** 2.9.0 送达契约：24h 内的未确认包永不永久丢弃，只按 attempts 做 3s→10s→60s 指数退避。
     *  这样对端离线/后台被杀/滑掉后台后再上线，消息仍能被补发。 */
    // ---------- 3.0.0 红包/转账单据状态机 ----------
    public static final String P_PENDING = "pending", P_CLAIMED = "claimed",
            P_REFUNDED = "refunded", P_EXPIRED = "expired";
    public static final long PURSE_EXPIRE_MS = 24L * 60 * 60 * 1000;

    public synchronized void putPurse(YuelModels.Purse p) {
        ContentValues v = new ContentValues();
        v.put("tid", p.tid); v.put("direction", p.direction); v.put("amt", p.amt);
        v.put("note", p.note); v.put("gift", p.gift); v.put("peer", p.peer);
        v.put("conv", p.conv); v.put("mid", p.mid); v.put("ts", p.ts);
        v.put("expire", p.expire); v.put("state", p.state); v.put("claim_ts", p.claimTs);
        put("purses", v);
    }
    public synchronized YuelModels.Purse purse(String tid) {
        Cursor c = raw("SELECT tid,direction,amt,note,gift,peer,conv,mid,ts,expire,state,COALESCE(claim_ts,0)"
                + " FROM purses WHERE tid=?", new String[]{tid});
        try { return c.moveToFirst() ? readPurse(c) : null; } finally { c.close(); }
    }
    public synchronized List<YuelModels.Purse> purses(String direction) {
        List<YuelModels.Purse> out = new ArrayList<>();
        Cursor c = direction == null
                ? raw("SELECT tid,direction,amt,note,gift,peer,conv,mid,ts,expire,state,COALESCE(claim_ts,0)"
                        + " FROM purses ORDER BY ts DESC", null)
                : raw("SELECT tid,direction,amt,note,gift,peer,conv,mid,ts,expire,state,COALESCE(claim_ts,0)"
                        + " FROM purses WHERE direction=? ORDER BY ts DESC", new String[]{direction});
        try { while (c.moveToNext()) out.add(readPurse(c)); } finally { c.close(); }
        return out;
    }
    private YuelModels.Purse readPurse(Cursor c) {
        YuelModels.Purse p = new YuelModels.Purse();
        p.tid=c.getString(0); p.direction=c.getString(1); p.amt=c.getDouble(2);
        p.note=c.getString(3); p.gift=c.getInt(4); p.peer=c.getString(5);
        p.conv=c.getString(6); p.mid=c.getString(7); p.ts=c.getLong(8);
        p.expire=c.getLong(9); p.state=c.getString(10); p.claimTs=c.getLong(11);
        return p;
    }
    /** 只从 pending 迁移到目标态，天然幂等（重复 claim/expire 不重复入账） */
    public synchronized boolean setPurseState(String tid, String state) {
        if (tid == null || state == null) return false;
        Cursor c = raw("SELECT state FROM purses WHERE tid=?", new String[]{tid});
        String cur = null;
        try { if (c.moveToFirst()) cur = c.getString(0); } finally { c.close(); }
        if (!P_PENDING.equals(cur)) return false;
        exec("UPDATE purses SET state=?, claim_ts=? WHERE tid=? AND state=?",
                state, System.currentTimeMillis(), tid, P_PENDING);
        return true;
    }
    public synchronized void updatePurseMid(String tid, String mid) {
        exec("UPDATE purses SET mid=? WHERE tid=?", mid, tid);
    }
    public synchronized List<YuelModels.Purse> expiredPurses(long now) {
        List<YuelModels.Purse> out = new ArrayList<>();
        Cursor c = raw("SELECT tid,direction,amt,note,gift,peer,conv,mid,ts,expire,state,COALESCE(claim_ts,0)"
                + " FROM purses WHERE state=? AND expire<=? ORDER BY ts ASC LIMIT 100",
                new String[]{P_PENDING, String.valueOf(now)});
        try { while (c.moveToNext()) out.add(readPurse(c)); } finally { c.close(); }
        return out;
    }
    public synchronized int purseCount(String state) {
        Cursor c = state == null ? raw("SELECT COUNT(*) FROM purses", null)
                : raw("SELECT COUNT(*) FROM purses WHERE state=?", new String[]{state});
        int n = 0; try { if (c.moveToFirst()) n = c.getInt(0); } finally { c.close(); }
        return n;
    }
    /** 供 YEC 自检：pending→claimed 只生效一次、过期查询可用、状态回写隔离 */
    public synchronized boolean purseSelfTest() {
        String t = "selftest_" + newId();
        YuelModels.Purse p = new YuelModels.Purse();
        p.tid=t; p.direction="out"; p.amt=1.25; p.note="selftest"; p.gift=0;
        p.peer="peer"; p.conv="conv"; p.mid="mid"; p.ts=System.currentTimeMillis();
        p.expire=p.ts + PURSE_EXPIRE_MS; p.state=P_PENDING; p.claimTs=0;
        putPurse(p);
        boolean ok = purse(t) != null && "pending".equals(purse(t).state)
                && purse(t).amt == 1.25 && purses("out").size() >= 1;
        ok = ok && setPurseState(t, P_CLAIMED) && !setPurseState(t, P_REFUNDED)
                && P_CLAIMED.equals(purse(t).state);
        updatePurseMid(t, "mid2"); ok = ok && "mid2".equals(purse(t).mid);
        ok = ok && expiredPurses(System.currentTimeMillis()).size() >= 0 && purseCount(null) >= 1;
        exec("DELETE FROM purses WHERE tid=?", t);
        return ok;
    }

    /** 3.2.0：自检 messages 必备列，避免 onCreate 漏列再次让 undelivered / 补发 / 自检整体抛 SQLiteException */
    public synchronized boolean schemaSelfTest() {
        Cursor c = null;
        try {
            c = raw("PRAGMA table_info(messages)", null);
            int n = 0;
            String[] need = {"delivered", "packet", "attempts", "last_attempt", "local"};
            boolean[] got = new boolean[need.length];
            while (c != null && c.moveToNext()) {
                String col = c.getString(1);
                for (int i = 0; i < need.length; i++) if (need[i].equals(col)) got[i] = true;
            }
            for (boolean b : got) if (b) n++;
            return n == need.length;
        } catch (Throwable t) { return false; }
        finally { if (c != null) try { c.close(); } catch (Throwable ignored) {} }
    }

    public synchronized Cursor undelivered(long since, long now) {
        return raw("SELECT id,conv_id,packet,COALESCE(attempts,0) FROM messages"
                + " WHERE mine=1 AND COALESCE(local,0)!=1 AND COALESCE(delivered,0)=0 AND packet IS NOT NULL"
                + " AND ts>=? AND COALESCE(last_attempt,0) <= ? - "
                + "(CASE WHEN COALESCE(attempts,0)<3 THEN 3000"
                + " WHEN COALESCE(attempts,0)<12 THEN 10000 ELSE 60000 END)"
                + " ORDER BY ts ASC LIMIT 40",
                new String[]{String.valueOf(since), String.valueOf(now)});
    }
    public synchronized void markAttempt(String id) {
        exec("UPDATE messages SET attempts=COALESCE(attempts,0)+1, last_attempt=? WHERE id=?",
                System.currentTimeMillis(), id);
    }
    /** 对端重新上线时把该方向待发包的退避清零，立即补发而不必等下一轮退避窗口 */
    public synchronized void resetBackoff() {
        exec("UPDATE messages SET last_attempt=0 WHERE mine=1 AND COALESCE(delivered,0)=0"
                + " AND packet IS NOT NULL");
    }
    public synchronized int pendingCount() {
        Cursor c = raw("SELECT COUNT(*) FROM messages WHERE mine=1 AND COALESCE(local,0)!=1"
                + " AND COALESCE(delivered,0)=0 AND packet IS NOT NULL", null);
        int n = 0;
        try { if (c.moveToFirst()) n = c.getInt(0); } finally { c.close(); }
        return n;
    }
    public synchronized void savePacket(String id, String packet) {
        exec("UPDATE messages SET packet=? WHERE id=?", packet, id);
    }
    public synchronized void addScan(String content, String kind, String result) {
        ContentValues v = new ContentValues();
        v.put("id", "s_" + newId()); v.put("content", content);
        v.put("kind", kind); v.put("result", result); v.put("ts", System.currentTimeMillis());
        put("scans", v);
    }
    /** 同一二维码在窗口期内重复扫描只生效一次，防止收款码重复入账 */
    public synchronized boolean recentScan(String content, long since) {
        Cursor c = raw("SELECT COUNT(*) FROM scans WHERE content=? AND ts>=?",
                new String[]{content, String.valueOf(since)});
        boolean hit = false;
        try { if (c.moveToFirst()) hit = c.getInt(0) > 0; } finally { c.close(); }
        return hit;
    }
    // ---------- 2.9.1 媒体收件箱：文件先到/消息后到都能绑定真实本地路径 ----------
    public synchronized void putInbox(String key, String path) {
        ContentValues v = new ContentValues();
        v.put("key", key); v.put("path", path); v.put("ts", System.currentTimeMillis());
        put("inbox", v);
    }
    public synchronized String inboxPath(String key) {
        Cursor c = raw("SELECT path FROM inbox WHERE key=?", new String[]{key});
        String p = null;
        try { if (c.moveToFirst()) p = c.getString(0); } finally { c.close(); }
        return p;
    }
    /** 文件后到：把已插入的索引消息 body 补上真实本地路径，触发重绘即可显示真图 */
    public synchronized boolean bindMediaBody(String key, String path) {
        Cursor c = raw("SELECT id,body FROM messages WHERE mine=0 AND body LIKE ?",
                new String[]{"YUELF|" + key + "|%"});
        String id = null, body = null;
        try { if (c.moveToFirst()) { id = c.getString(0); body = c.getString(1); } }
        finally { c.close(); }
        if (id == null) return false;
        if (body != null && body.endsWith("|" + path)) return false;
        // 去掉旧的第 4 段（路径），统一重新拼接
        String[] seg = body.split("\\|", 4);
        String base = "YUELF|" + key + "|" + (seg.length > 2 ? seg[2] : "媒体文件");
        exec("UPDATE messages SET body=? WHERE id=?", base + "|" + path, id);
        return true;
    }
    /** 转账幂等：同一 tid 只入账一次（防重放窗口之外再兜一层） */
    public synchronized boolean recordTransfer(String tid) {
        if (tid == null || tid.isEmpty()) return false;
        Cursor c = raw("SELECT COUNT(*) FROM transfers WHERE tid=?", new String[]{tid});
        boolean exists = false;
        try { if (c.moveToFirst()) exists = c.getInt(0) > 0; } finally { c.close(); }
        if (exists) return false;
        ContentValues v = new ContentValues();
        v.put("tid", tid); v.put("ts", System.currentTimeMillis());
        getWritableDatabase().insert("transfers", null, v);
        return true;
    }
    public synchronized int transferCount() {
        Cursor c = raw("SELECT COUNT(*) FROM transfers", null);
        int n = 0; try { if (c.moveToFirst()) n = c.getInt(0); } finally { c.close(); }
        return n;
    }
    public synchronized int inboxCount() {
        Cursor c = raw("SELECT COUNT(*) FROM inbox", null);
        int n = 0; try { if (c.moveToFirst()) n = c.getInt(0); } finally { c.close(); }
        return n;
    }
    /** 供 YEC 自检：不污染真实数据的收件箱/转账幂等往返 */
    public synchronized boolean mediaSelfTest() {
        String k = "selftest_" + newId();
        putInbox(k, "/selftest/path");
        boolean ok = "/selftest/path".equals(inboxPath(k));
        exec("DELETE FROM inbox WHERE key=?", k);
        String t = "selftest_" + newId();
        ok = ok && recordTransfer(t) && !recordTransfer(t);
        exec("DELETE FROM transfers WHERE tid=?", t);
        return ok;
    }

    public synchronized Cursor scans() {
        return raw("SELECT content,kind,result,ts FROM scans ORDER BY ts DESC LIMIT 50", null);
    }

    public synchronized List<YuelModels.Favorite> favorites() {
        List<YuelModels.Favorite> out = new ArrayList<>();
        Cursor c = raw("SELECT id,kind,ref_id,title,content,ts FROM favorites ORDER BY ts DESC", null);
        try {
            while (c.moveToNext()) {
                YuelModels.Favorite x = new YuelModels.Favorite();
                x.id=c.getString(0); x.kind=c.getString(1); x.refId=c.getString(2);
                x.title=c.getString(3); x.content=c.getString(4); x.ts=c.getLong(5);
                out.add(x);
            }
        } finally { c.close(); }
        return out;
    }
    public synchronized List<YuelModels.Card> cards() {
        List<YuelModels.Card> out = new ArrayList<>();
        Cursor c = raw("SELECT id,title,no,note,ts FROM cards ORDER BY ts DESC", null);
        try {
            while (c.moveToNext()) {
                YuelModels.Card x = new YuelModels.Card();
                x.id=c.getString(0); x.title=c.getString(1); x.no=c.getString(2);
                x.note=c.getString(3); x.ts=c.getLong(4);
                out.add(x);
            }
        } finally { c.close(); }
        return out;
    }
    public synchronized List<YuelModels.Account> accounts() {
        List<YuelModels.Account> out = new ArrayList<>();
        Cursor c = raw("SELECT id,name,avatar,active,ts FROM accounts ORDER BY ts ASC", null);
        try {
            while (c.moveToNext()) {
                YuelModels.Account x = new YuelModels.Account();
                x.id=c.getString(0); x.name=c.getString(1); x.avatar=c.getInt(2);
                x.active=c.getInt(3); x.ts=c.getLong(4);
                out.add(x);
            }
        } finally { c.close(); }
        return out;
    }
    public synchronized YuelModels.Account activeAccount() {
        List<YuelModels.Account> a = accounts();
        for (YuelModels.Account x : a) if (x.active == 1) return x;
        return a.isEmpty() ? null : a.get(0);
    }
    /** 3.5.0 统一发现视图：只取心跳窗口内的活跃对端，同名只保留最新一条，
     *  两台设备看到的「推荐好友」因此一致，通话定向 IP 也只会在真实在线对端里选。 */
    public static final long PEER_WINDOW_MS = 30000L;
    public synchronized List<YuelModels.Peer> activePeers() {
        List<YuelModels.Peer> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        Cursor c = raw("SELECT id,name,ip,last_seen,COALESCE(status,''),COALESCE(city,'') FROM peers WHERE last_seen>=? ORDER BY last_seen DESC",
                new String[]{String.valueOf(System.currentTimeMillis() - PEER_WINDOW_MS)});
        try {
            while (c.moveToNext()) {
                String name = c.getString(1);
                if (name != null && !seen.add(name)) continue; // 同名去重（旧账号 id 已被更新的心跳顶掉）
                YuelModels.Peer p = new YuelModels.Peer();
                p.id=c.getString(0); p.name=name; p.ip=c.getString(2); p.lastSeen=c.getLong(3);
                p.status=c.getString(4); p.city=c.getString(5);
                out.add(p);
            }
        } finally { c.close(); }
        return out;
    }
    /** 手动刷新发现：清僵尸行 + 立即重发 HELLO，让两端列表快速收敛 */
    public synchronized int prunePeers() {
        long cut = System.currentTimeMillis() - PEER_WINDOW_MS * 2;
        android.database.Cursor c = raw("SELECT COUNT(*) FROM peers WHERE last_seen<?"
                + " AND id NOT IN (SELECT COALESCE(peer_id,'') FROM conversations)",
                new String[]{String.valueOf(cut)});
        int n = 0; try { if (c.moveToFirst()) n = c.getInt(0); } finally { c.close(); }
        if (n > 0) exec("DELETE FROM peers WHERE last_seen<?"
                + " AND id NOT IN (SELECT COALESCE(peer_id,'') FROM conversations)", cut);
        return n;
    }

    public synchronized List<YuelModels.Peer> peers() {
        List<YuelModels.Peer> out = new ArrayList<>();
        Cursor c = raw("SELECT id,name,ip,last_seen,COALESCE(status,''),COALESCE(city,'') FROM peers ORDER BY last_seen DESC", null);
        try {
            while (c.moveToNext()) {
                YuelModels.Peer p = new YuelModels.Peer();
                p.id=c.getString(0); p.name=c.getString(1); p.ip=c.getString(2); p.lastSeen=c.getLong(3);
                p.status=c.getString(4); p.city=c.getString(5);
                out.add(p);
            }
        } finally { c.close(); }
        return out;
    }
}
