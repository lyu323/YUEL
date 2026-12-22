package com.yuel.app.data;

/** YUEL 2.0.0 真实数据模型（全部来自 SQLite，不再有编译期静态数组）。 */
public final class YuelModels {
    private YuelModels() {}

    public static final class Conv {
        public String id, name, summary, time, peerId;
        public int avatar, badge, pinned, kind; // kind: 0 单聊 1 群聊 2 频道
        public long updated;
    }
    public static final class Contact {
        public String id, name, letter;
        public int avatar, online;
    }
    public static final class Message {
        public String id, convId, fromId, fromName, body;
        public long ts;
        public int mine, type, delivered, local; // local=1：本机账本通知，不走网络
    }
    public static final class Moment {
        public String id, author, text;
        public int image, likes;
        public long ts;
    }
    public static final class WalletEntry {
        public String id, title, note;
        public double amount;
        public long ts;
    }
    public static final class Favorite {
        public String id, kind, refId, title, content;
        public long ts;
    }
    public static final class Card {
        public String id, title, no, note;
        public long ts;
    }
    public static final class Account {
        public String id, name;
        public int avatar, active;
        public long ts;
    }
    /** 3.0.0 红包/转账单据：direction=out(我发出)/in(我收到)，state=pending/claimed/refunded/expired */
    public static final class Purse {
        public String tid, direction, note, peer, conv, mid, state;
        public double amt;
        public int gift;
        public long ts, expire, claimTs;
    }
    public static final class Peer {
        public String id, name, ip, status, city;
        public long lastSeen;
    }
}
