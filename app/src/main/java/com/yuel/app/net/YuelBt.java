package com.yuel.app.net;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;

import com.yuel.app.data.YuelRepo;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

/** YUEL 2.8.0 蓝牙局域网通信：RFCOMM 服务端监听 + 已配对设备自动连接 +
 *  与 UDP 完全相同的 JSON/YEC 包走蓝牙链路，收包统一交给 YuelRepo.onPacket。
 *  完善点：每条链路独立异步写出队列（不阻塞调用线程）、链路就绪即互报 HELLO、
 *  peerId↔MAC 绑定、断链 socket 与句柄回收、链路状态可诊断。 */
public final class YuelBt {
    private static final UUID SPP = UUID.fromString("6f2c8b10-3a5d-4e71-9c63-7b1d2e4a8f90");
    private static final YuelBt I = new YuelBt();
    public static YuelBt get() { return I; }
    private Context c;
    private BluetoothAdapter adapter;
    private volatile boolean running = false;
    private final List<Link> links = new ArrayList<>();
    private final Map<String, String> macOf = new ConcurrentHashMap<>(); // peerId → 蓝牙 MAC
    private volatile long btSent = 0, btReceived = 0, btDropped = 0;
    private volatile String state = "未启动";
    private YuelBt() {}

    public synchronized void start(Context ctx) {
        if (running) return;
        c = ctx.getApplicationContext();
        try { adapter = BluetoothAdapter.getDefaultAdapter(); } catch (Throwable ignored) {}
        if (adapter == null) { state = "设备无蓝牙"; return; }
        running = true;
        Thread srv = new Thread(new Runnable() { @Override public void run() { serverLoop(); } }, "yuel-bt-accept");
        srv.setDaemon(true); srv.start();
        Thread cli = new Thread(new Runnable() { @Override public void run() { connectLoop(); } }, "yuel-bt-connect");
        cli.setDaemon(true); cli.start();
        state = "监听中";
    }

    private boolean permitted() {
        if (c == null || adapter == null) return false;
        if (android.os.Build.VERSION.SDK_INT < 31) return true;
        return androidx.core.content.ContextCompat.checkSelfPermission(c,
                android.Manifest.permission.BLUETOOTH_CONNECT)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void serverLoop() {
        while (running) {
            android.bluetooth.BluetoothServerSocket ss = null;
            try {
                if (!permitted()) { Thread.sleep(3000L); continue; }
                ss = adapter.listenUsingRfcommWithServiceRecord("YUEL", SPP);
                state = "监听中";
                while (running) {
                    BluetoothSocket sk = ss.accept();
                    add(sk);
                }
            } catch (Exception e) {
                state = "服务端重连中";
            } finally { if (ss != null) try { ss.close(); } catch (Exception ignored) {} }
            if (running) try { Thread.sleep(1500L); } catch (InterruptedException ignored) {}
        }
    }

    private void connectLoop() {
        while (running) {
            try {
                if (permitted() && adapter.isEnabled()) {
                    Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                    for (BluetoothDevice d : bonded) {
                        if (!running) break;
                        if (connected(d.getAddress())) continue;
                        try {
                            BluetoothSocket sk = d.createRfcommSocketToServiceRecord(SPP);
                            sk.connect();
                            add(sk);
                        } catch (Exception ignored) { /* 对方未运行 YUEL，跳过 */ }
                    }
                }
            } catch (Throwable ignored) {}
            try { Thread.sleep(10000L); } catch (InterruptedException ignored) {}
        }
    }

    private synchronized boolean connected(String mac) {
        for (Link l : links) if (l.mac.equals(mac) && l.alive) return true;
        return false;
    }
    private synchronized void add(BluetoothSocket sk) {
        if (sk == null) return;
        final Link l = new Link(sk);
        links.add(l);
        // 独立写出线程：调用方只入队，永不因蓝牙写阻塞卡住（X100 ANR/闪退防护）
        Thread w = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    PrintWriter out = new PrintWriter(new java.io.OutputStreamWriter(
                            sk.getOutputStream(), "UTF-8"), true);
                    l.out = out;
                    helloFor(l);  // out 就绪后立刻互报 HELLO，修复旧版首包丢失
                    while (l.alive && running) {
                        String s = l.queue.take();
                        if (s == null) break;
                        out.println(s);
                        if (out.checkError()) { l.alive = false; break; }
                        btSent++;
                    }
                } catch (Throwable ignored) { l.alive = false; }
                close(l);
            }
        }, "yuel-bt-write");
        w.setDaemon(true); w.start();
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    BufferedReader in = new BufferedReader(new InputStreamReader(sk.getInputStream(), "UTF-8"));
                    String line;
                    while ((line = in.readLine()) != null) {
                        btReceived++;
                        YuelRepo.get(c).onPacket(line, "bt:" + l.mac);
                    }
                } catch (Throwable ignored) {}
                close(l);
            }
        }, "yuel-bt-read");
        t.setDaemon(true); t.start();
    }
    private synchronized void close(Link l) {
        l.alive = false;
        l.queue.clear();
        try { l.sk.close(); } catch (Throwable ignored) {}
        links.remove(l);
    }
    private static final class Link {
        final BluetoothSocket sk; final String mac; volatile boolean alive = true;
        volatile PrintWriter out;
        final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<>();
        Link(BluetoothSocket s) { sk = s; mac = s.getRemoteDevice() == null ? "" : s.getRemoteDevice().getAddress(); }
    }

    /** 向所有已建立蓝牙链路广播一个 JSON 包（一行一包，异步入队） */
    public synchronized void send(String json) {
        if (json == null) return;
        List<Link> copy = new ArrayList<>(links);
        for (Link l : copy) {
            if (l.alive && !l.queue.offer(json)) btDropped++;
        }
    }
    public synchronized void sendToMac(String mac, String json) {
        List<Link> copy = new ArrayList<>(links);
        for (Link l : copy) if (l.mac.equals(mac) && l.alive) { if (!l.queue.offer(json)) btDropped++; return; }
        send(json); // 指定链路已断开时退回全链路，避免 ack 丢失
    }
    /** 记录 peerId 与蓝牙 MAC 的映射，供诊断与定向回执使用 */
    public void bind(String peerId, String mac) {
        if (peerId != null && !peerId.isEmpty() && mac != null && !mac.isEmpty()) macOf.put(peerId, mac);
    }
    public String macOf(String peerId) { return peerId == null ? null : macOf.get(peerId); }
    public int boundCount() { return macOf.size(); }

    private void helloFor(Link l) {
        if (c == null) return;
        try {
            YuelRepo r = YuelRepo.get(c);
            JSONObject j = new JSONObject();
            j.put("t", "hello"); j.put("id", r.selfId()); j.put("from", r.selfId());
            j.put("name", r.selfName()); j.put("reply", 0);
            j.put("status", r.setting("status", "在线"));
            j.put("via", "bt");
            if (!l.queue.offer(j.toString())) btDropped++;
        } catch (Throwable ignored) {}
    }
    public void sendHello() {
        if (c == null) return;
        try {
            YuelRepo r = YuelRepo.get(c);
            JSONObject j = new JSONObject();
            j.put("t", "hello"); j.put("id", r.selfId()); j.put("from", r.selfId());
            j.put("name", r.selfName()); j.put("reply", 1);
            j.put("status", r.setting("status", "在线"));
            j.put("via", "bt");
            send(j.toString());
        } catch (Throwable ignored) {}
    }

    public String status() {
        synchronized (this) {
            return "蓝牙 " + state + " · 链路 " + links.size() + " 条 · 绑定 " + macOf.size() + " 台"
                    + " · 发 " + btSent + " / 收 " + btReceived + " · 丢弃 " + btDropped;
        }
    }
    public int linkCount() { synchronized (this) { return links.size(); } }
    public boolean running() { return running; }
    public long btSent() { return btSent; }
    public long btReceived() { return btReceived; }
    public long btDropped() { return btDropped; }
}
