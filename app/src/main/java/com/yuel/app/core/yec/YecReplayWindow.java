package com.yuel.app.core.yec;

/** 64 位滑动防重放窗口：窗口内乱序可接受，重复与过旧序号一律 fail-closed。 */
public final class YecReplayWindow {
    private long highest = 0;
    private long bitmap = 0;
    private long accepted = 0, rejected = 0;

    /** 三态判定：0 无效/过旧，1 新序号可接受，2 窗口内重复（用于区分"丢弃"与"重发 ack"） */
    public synchronized int inspect(long seq) {
        if (seq <= 0) return 0;
        if (highest == 0) return 1;
        if (seq > highest) return 1;
        long delta = highest - seq;
        if (delta >= 64) return 0;
        return (bitmap & (1L << (int) delta)) != 0 ? 2 : 1;
    }

    public synchronized boolean accept(long seq) {
        if (seq <= 0) { rejected++; return false; }
        if (highest == 0) { highest = seq; bitmap = 1L; accepted++; return true; }
        if (seq > highest) {
            long shift = seq - highest;
            if (shift >= 64) bitmap = 0; else bitmap = (bitmap << (int) shift);
            highest = seq; bitmap |= 1L; accepted++; return true;
        }
        long delta = highest - seq;
        if (delta >= 64) { rejected++; return false; }
        long mask = 1L << (int) delta;
        if ((bitmap & mask) != 0) { rejected++; return false; }
        bitmap |= mask; accepted++; return true;
    }
    public synchronized long highest() { return highest; }
    public synchronized long accepted() { return accepted; }
    public synchronized long rejected() { return rejected; }
}
