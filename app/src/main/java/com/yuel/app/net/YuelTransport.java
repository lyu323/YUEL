package com.yuel.app.net;

import android.content.Context;
import android.net.wifi.WifiManager;

import com.yuel.app.data.YuelRepo;

import org.json.JSONObject;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/** YUEL 2.0.0 真实局域网传输：UDP 发现 + 加密消息广播 + TCP 文件收发。 */
public final class YuelTransport {
    public static final int UDP_PORT = 19876, TCP_PORT = 19877;
    private static final YuelTransport I = new YuelTransport();
    public static YuelTransport get() { return I; }
    private Context c;
    private volatile boolean running = false;
    private WifiManager.MulticastLock lock;
    private volatile long sent = 0, received = 0, bytesSent = 0, bytesReceived = 0;
    private YuelTransport() {}

    public synchronized void start(Context ctx) {
        if (running) return;
        c = ctx.getApplicationContext();
        running = true;
        try {
            WifiManager w = (WifiManager) c.getSystemService(Context.WIFI_SERVICE);
            if (w != null) {
                lock = w.createMulticastLock("yuel-lan");
                lock.setReferenceCounted(true); lock.acquire();
            }
        } catch (Throwable ignored) {}
        Thread udp = new Thread(new Runnable() { @Override public void run() { udpLoop(); } }, "yuel-udp");
        udp.setDaemon(true); udp.start();
        Thread tcp = new Thread(new Runnable() { @Override public void run() { tcpLoop(); } }, "yuel-tcp");
        tcp.setDaemon(true); tcp.start();
        Thread hello = new Thread(new Runnable() {
            @Override public void run() {
                for (int i = 0; i < 3 && running; i++) {
                    sendHello(true, null);
                    try { Thread.sleep(1500L); } catch (InterruptedException ignored) {}
                }
                while (running) {
                    sendHello(true, null);
                    try { Thread.sleep(15000L); } catch (InterruptedException ignored) {}
                }
            }
        }, "yuel-hello");
        hello.setDaemon(true); hello.start();
    }

    private void udpLoop() {
        DatagramSocket s = null;
        try {
            s = new DatagramSocket(UDP_PORT); s.setReuseAddress(true); s.setBroadcast(true);
            byte[] buf = new byte[64 * 1024];
            while (running) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                s.receive(p);
                String json = new String(p.getData(), p.getOffset(), p.getLength(), "UTF-8");
                received++; bytesReceived += p.getLength();
                YuelRepo.get(c).onPacket(json, p.getAddress().getHostAddress());
            }
        } catch (Exception ignored) {
        } finally { if (s != null) try { s.close(); } catch (Exception ignored) {} }
    }

    private void tcpLoop() {
        ServerSocket ss = null;
        try {
            ss = new ServerSocket(TCP_PORT);
            while (running) {
                final Socket sk = ss.accept();
                Thread t = new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            sk.setSoTimeout(20000);
                            DataInputStream in = new DataInputStream(sk.getInputStream());
                            String name = in.readUTF(); long len = in.readLong();
                            File dir = new File(c.getFilesDir(), "yuel_files");
                            if (!dir.exists()) dir.mkdirs();
                            File out = new File(dir, System.currentTimeMillis() + "_" + name.replace('/', '_'));
                            FileOutputStream fo = new FileOutputStream(out);
                            byte[] b = new byte[8192]; long left = len;
                            while (left > 0) {
                                int n = in.read(b, 0, (int) Math.min(b.length, left));
                                if (n < 0) break;
                                fo.write(b, 0, n); left -= n;
                            }
                            fo.flush(); fo.close();
                            YuelRepo.get(c).onFileReceived(name, out.getAbsolutePath(), sk.getInetAddress().getHostAddress());
                        } catch (Exception ignored) {} finally { try { sk.close(); } catch (Exception ignored) {} }
                    }
                }, "yuel-file");
                t.setDaemon(true); t.start();
            }
        } catch (Exception ignored) {
        } finally { if (ss != null) try { ss.close(); } catch (Exception ignored) {} }
    }

    public void sendHello(boolean reply, String onlyIp) {
        if (!running || c == null) return;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "hello"); j.put("id", YuelRepo.get(c).selfId());
            j.put("name", YuelRepo.get(c).selfName()); j.put("reply", reply ? 1 : 0);
            j.put("status", YuelRepo.get(c).setting("status", "在线"));
            j.put("from", YuelRepo.get(c).selfId());
            if (onlyIp != null) sendTo(j.toString(), onlyIp); else send(j.toString());
        } catch (Exception ignored) {}
    }

    public void send(String json) {
        if (!running || c == null) return;
        sendTo(json, "255.255.255.255");
        for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).db().peers()) sendTo(json, p.ip);
    }
    public void sendTo(String json, String ip) {
        DatagramSocket s = null;
        try {
            s = new DatagramSocket(); s.setBroadcast(true);
            byte[] b = json.getBytes("UTF-8");
            DatagramPacket p = new DatagramPacket(b, b.length, InetAddress.getByName(ip), UDP_PORT);
            s.send(p); sent++; bytesSent += b.length;
        } catch (Exception ignored) {
        } finally { if (s != null) try { s.close(); } catch (Exception ignored) {} }
    }

    /** 真实 TCP 文件发送：InputStream + 文件名 → 最近发现的局域网对端 */
    public boolean sendFile(InputStream in, String name, long size) {
        if (c == null) return false;
        java.util.List<com.yuel.app.data.YuelModels.Peer> ps = YuelRepo.get(c).db().peers();
        if (ps.isEmpty()) return false;
        for (com.yuel.app.data.YuelModels.Peer p : ps) {
            Socket sk = null;
            try {
                sk = new Socket(); sk.connect(new java.net.InetSocketAddress(p.ip, TCP_PORT), 3000);
                DataOutputStream out = new DataOutputStream(sk.getOutputStream());
                out.writeUTF(name); out.writeLong(size);
                byte[] b = new byte[8192]; int n; long left = size;
                while (left > 0 && (n = in.read(b, 0, (int) Math.min(b.length, left))) >= 0) {
                    out.write(b, 0, n); left -= n;
                }
                out.flush();
                return true;
            } catch (Exception ignored) {
            } finally { if (sk != null) try { sk.close(); } catch (Exception ignored) {} }
        }
        return false;
    }

    public String status() {
        return "YuelTransport/2.1.0 · UDP " + UDP_PORT + " / TCP " + TCP_PORT
                + " · 发 " + sent + " 包(" + bytesSent + "B) / 收 " + received + " 包(" + bytesReceived + "B)"
                + " · 对端 " + YuelRepo.get(c).db().peers().size() + " 台 · " + (running ? "运行中" : "未启动");
    }
    public boolean running() { return running; }
    public long bytesSent() { return bytesSent; }
    public long bytesReceived() { return bytesReceived; }
    public long packetsSent() { return sent; }
    public long packetsReceived() { return received; }
}
