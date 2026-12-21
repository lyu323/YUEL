package com.yuel.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** YUEL 2.0.0 真实持久化：7 张 SQLite 表 + 首次启动落库初始数据。 */
public final class YuelDb extends SQLiteOpenHelper {
    public static final String NAME = "yuel.db";
    public static final int VER = 2;
    private static YuelDb I;

    public static synchronized YuelDb get(Context c) {
        if (I == null) I = new YuelDb(c.getApplicationContext());
        return I;
    }

    private YuelDb(Context c) { super(c, NAME, null, VER); }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE conversations(id TEXT PRIMARY KEY, name TEXT, summary TEXT, time TEXT, avatar INTEGER, badge INTEGER, pinned INTEGER, kind INTEGER, peer_id TEXT, updated INTEGER)");
        d.execSQL("CREATE TABLE contacts(id TEXT PRIMARY KEY, name TEXT, avatar INTEGER, online INTEGER, letter TEXT)");
        d.execSQL("CREATE TABLE messages(id TEXT PRIMARY KEY, conv_id TEXT, from_id TEXT, from_name TEXT, body TEXT, ts INTEGER, mine INTEGER, type INTEGER)");
        d.execSQL("CREATE TABLE moments(id TEXT PRIMARY KEY, author TEXT, text TEXT, image INTEGER, likes INTEGER, ts INTEGER)");
        d.execSQL("CREATE TABLE wallet(id TEXT PRIMARY KEY, title TEXT, amount REAL, ts INTEGER, note TEXT)");
        d.execSQL("CREATE TABLE peers(id TEXT PRIMARY KEY, name TEXT, ip TEXT, last_seen INTEGER)");
        d.execSQL("CREATE TABLE settings(k TEXT PRIMARY KEY, v TEXT)");
        d.execSQL("CREATE TABLE favorites(id TEXT PRIMARY KEY, kind TEXT, ref_id TEXT, title TEXT, content TEXT, ts INTEGER)");
        d.execSQL("CREATE TABLE cards(id TEXT PRIMARY KEY, title TEXT, no TEXT, note TEXT, ts INTEGER)");
        d.execSQL("CREATE TABLE accounts(id TEXT PRIMARY KEY, name TEXT, avatar INTEGER, active INTEGER, ts INTEGER)");
        seed(d);
    }
    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) {
        // 2.1.0：增量建新表，旧数据（会话/联系人/消息/账本）完整保留
        if (a < 2) {
            d.execSQL("CREATE TABLE IF NOT EXISTS favorites(id TEXT PRIMARY KEY, kind TEXT, ref_id TEXT, title TEXT, content TEXT, ts INTEGER)");
            d.execSQL("CREATE TABLE IF NOT EXISTS cards(id TEXT PRIMARY KEY, title TEXT, no TEXT, note TEXT, ts INTEGER)");
            d.execSQL("CREATE TABLE IF NOT EXISTS accounts(id TEXT PRIMARY KEY, name TEXT, avatar INTEGER, active INTEGER, ts INTEGER)");
        }
    }

    /** 首次启动把版式初始数据真实写入数据库，此后全部增删改查落在 SQLite */
    private void seed(SQLiteDatabase d) {
        long now = System.currentTimeMillis();
        String[][] convs = {
            {"c_lin", "林囚宇", "I want to watch the sunset with you.", "9:20", "1", "0", "0", "0", "u_lin"},
            {"c_news", "腾讯新闻", "网传荣梓杉用女生私密照", "9:40", "2", "1", "0", "0", "u_news"},
            {"c_group", "和平地铁装备交易", "[21条] 往事清零：收一套", "7:22", "3", "0", "0", "1", ""},
            {"c_game", "QQ游戏中心", "200万预约！欢乐消消", "7:20", "4", "3", "0", "0", "u_game"},
            {"c_team", "QQ团队", "你的QQ等级已提升", "11/07", "5", "0", "0", "0", "u_team"},
            {"c_sec", "QQ安全中心", "账号登录通知", "08/22", "0", "0", "0", "0", "u_sec"},
            {"c_pc", "我的电脑", "你已在电脑登录，可传文件到电脑", "06/20", "5", "0", "0", "0", "u_pc"},
        };
        for (String[] x : convs) {
            ContentValues v = new ContentValues();
            v.put("id", x[0]); v.put("name", x[1]); v.put("summary", x[2]); v.put("time", x[3]);
            v.put("avatar", Integer.parseInt(x[4])); v.put("badge", Integer.parseInt(x[5]));
            v.put("pinned", Integer.parseInt(x[6])); v.put("kind", Integer.parseInt(x[7]));
            v.put("peer_id", x[8]); v.put("updated", now--);
            d.insert("conversations", null, v);
        }
        String[][] contacts = {
            {"u_lin", "林囚宇", "1", "1", "L"}, {"u_news", "腾讯新闻", "2", "1", "T"},
            {"u_game", "QQ游戏中心", "4", "0", "Q"}, {"u_team", "QQ团队", "5", "0", "Q"},
            {"u_sec", "QQ安全中心", "0", "0", "Q"}, {"u_pc", "我的电脑", "5", "1", "W"},
            {"u_id", "IDLNYU", "3", "1", "I"},
        };
        for (String[] x : contacts) {
            ContentValues v = new ContentValues();
            v.put("id", x[0]); v.put("name", x[1]); v.put("avatar", Integer.parseInt(x[2]));
            v.put("online", Integer.parseInt(x[3])); v.put("letter", x[4]);
            d.insert("contacts", null, v);
        }
        String[][] chans = {
            {"ch_game", "找游戏搭子交友大本营", "# 频道 · 一起开黑", "3", "2"},
            {"ch_king", "王者和平三角洲开黑组队频道", "# 频道 · 组队开车", "4", "2"},
        };
        for (String[] x : chans) {
            ContentValues v = new ContentValues();
            v.put("id", x[0]); v.put("name", x[1]); v.put("summary", x[2]); v.put("time", "21:03");
            v.put("avatar", Integer.parseInt(x[3])); v.put("badge", 0); v.put("pinned", 0);
            v.put("kind", 2); v.put("peer_id", ""); v.put("updated", now--);
            d.insert("conversations", null, v);
        }
        String[] msgs = {"在吗？", "I want to watch the sunset with you.", "晚上一起看下新版本", "收到啦"};
        for (int i = 0; i < msgs.length; i++) {
            ContentValues v = new ContentValues();
            v.put("id", "m_seed_" + i); v.put("conv_id", "c_lin");
            v.put("from_id", i % 2 == 0 ? "u_lin" : "me"); v.put("from_name", i % 2 == 0 ? "林囚宇" : "我");
            v.put("body", msgs[i]); v.put("ts", now - (4 - i) * 60000L);
            v.put("mine", i % 2); v.put("type", 0);
            d.insert("messages", null, v);
        }
        String[][] moments = {
            {"林囚宇", "想和你一起看日落 🌇", "1", "9999"},
            {"IDLNYU", "今晚的风很温柔", "0", "128"},
            {"腾讯新闻", "今日要闻速览", "1", "64"},
        };
        for (int i = 0; i < moments.length; i++) {
            ContentValues v = new ContentValues();
            v.put("id", "mo_" + i); v.put("author", moments[i][0]); v.put("text", moments[i][1]);
            v.put("image", Integer.parseInt(moments[i][2])); v.put("likes", Integer.parseInt(moments[i][3]));
            v.put("ts", now - i * 3600000L);
            d.insert("moments", null, v);
        }
        setRaw(d, "nickname", "林囚宇");
        setRaw(d, "signature", "I want to watch the sunset with you.");
        setRaw(d, "yuel_id", "YUEL024");
        setRaw(d, "yuel_salt", java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        setRaw(d, "night", "0");
        setRaw(d, "icon", "default");
        setRaw(d, "status", "在线");
        setRaw(d, "city", "桂平");
        setRaw(d, "member", "1");
        setRaw(d, "avatar", "0");
        // 初始账号：安装级身份派生，真实账号切换基于此扩展
        ContentValues ac = new ContentValues();
        ac.put("id", "y_" + identitySeed(d));
        ac.put("name", "林囚宇"); ac.put("avatar", 0); ac.put("active", 1); ac.put("ts", now);
        d.insert("accounts", null, ac);
    }

    private static String identitySeed(SQLiteDatabase d) {
        // 与 YecKeyVault 身份同源：安装级固定 salt → HKDF → hex
        Cursor c = d.rawQuery("SELECT v FROM settings WHERE k='yuel_salt'", null);
        String salt = "";
        try { if (c.moveToFirst()) salt = c.getString(0); } finally { c.close(); }
        return salt.length() >= 16 ? salt.substring(0, 16) : "0000000000000000";
    }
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
        Cursor c = raw("SELECT id,conv_id,from_id,from_name,body,ts,mine,type FROM messages WHERE conv_id=? ORDER BY ts ASC", new String[]{convId});
        try {
            while (c.moveToNext()) {
                YuelModels.Message m = new YuelModels.Message();
                m.id=c.getString(0); m.convId=c.getString(1); m.fromId=c.getString(2); m.fromName=c.getString(3);
                m.body=c.getString(4); m.ts=c.getLong(5); m.mine=c.getInt(6); m.type=c.getInt(7);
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
    public synchronized List<YuelModels.Peer> peers() {
        List<YuelModels.Peer> out = new ArrayList<>();
        Cursor c = raw("SELECT id,name,ip,last_seen FROM peers ORDER BY last_seen DESC", null);
        try {
            while (c.moveToNext()) {
                YuelModels.Peer p = new YuelModels.Peer();
                p.id=c.getString(0); p.name=c.getString(1); p.ip=c.getString(2); p.lastSeen=c.getLong(3);
                out.add(p);
            }
        } finally { c.close(); }
        return out;
    }
}
