package com.yuel.app.net;

import android.content.Context;
import android.net.wifi.WifiManager;

import com.yuel.app.core.yec.YecKeyVault;
import com.yuel.app.core.yec.YecProtocol;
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
import java.util.HashSet;
import java.util.Set;

/** YUEL 2.9.1 真实局域网传输：UDP 发现 + 加密消息广播/定向 + ack 回执 + TCP 文件收发。
 *  UDP/TCP 监听均带自动重连，网络切换后不会永久失效。 */
public final class YuelTransport {
    public static final int UDP_PORT = 19876, TCP_PORT = 19877, CALL_PORT = 19878;
    private static final YuelTransport I = new YuelTransport();
    public static YuelTransport get() { return I; }
    private Context c;
    private volatile boolean running = false;
    private WifiManager.MulticastLock lock;
    private volatile long sent = 0, received = 0, bytesSent = 0, bytesReceived = 0;
    private volatile long acksSent = 0, acksReceived = 0;
    private volatile String udpState = "未启动", tcpState = "未启动";
    private YuelTransport() {}

    public synchronized void start(Context ctx) {
        if (running) return;
        c = ctx.getApplicationContext();
        YuelCall.get().attach(c);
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
        // 3.8.0 通话信令 TCP 专线：UDP 广播被 AP 隔离/丢包时，来电仍能定向送达
        Thread call = new Thread(new Runnable() { @Override public void run() { callCtrlLoop(); } }, "yuel-call-sig");
        call.setDaemon(true); call.start();
        Thread hello = new Thread(new Runnable() {
            @Override public void run() {
                while (running) {
                    sendHello(true, null);
                    YuelBt.get().sendHello();
                    try { Thread.sleep(5000L); } catch (InterruptedException ignored) {}
                }
            }
        }, "yuel-hello");
        hello.setDaemon(true); hello.start();
        wake(); // 冷启动/服务重启立刻宣告上线并补发，不等 5s 心跳
        Thread retry = new Thread(new Runnable() {
            @Override public void run() {
                while (running) {
                    try { YuelRepo.get(c).retryUndelivered(); } catch (Throwable ignored) {}
                    try { YuelRepo.get(c).checkRefunds(); } catch (Throwable ignored) {}
                    try { Thread.sleep(3000L); } catch (InterruptedException ignored) {}
                }
            }
        }, "yuel-retry");
        retry.setDaemon(true); retry.start();
    }

    private void udpLoop() {
        while (running) {
            DatagramSocket s = null;
            try {
                s = new DatagramSocket(null);
                s.setReuseAddress(true); s.setBroadcast(true);
                s.bind(new java.net.InetSocketAddress(UDP_PORT));
                udpState = "监听中";
                byte[] buf = new byte[64 * 1024];
                while (running) {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    s.receive(p);
                    String json = new String(p.getData(), p.getOffset(), p.getLength(), "UTF-8");
                    received++; bytesReceived += p.getLength();
                    YuelRepo.get(c).onPacket(json, p.getAddress().getHostAddress());
                }
            } catch (Exception e) {
                udpState = "重连中";
            } finally { if (s != null) try { s.close(); } catch (Exception ignored) {} }
            if (running) try { Thread.sleep(1200L); } catch (InterruptedException ignored) {}
        }
    }

    /** 3.8.0 通话信令 TCP 监听：一行一个 JSON 控制包，与消息链路共用 onPacket 准入校验 */
    private void callCtrlLoop() {
        while (running) {
            ServerSocket ss = null;
            try {
                ss = new ServerSocket(); ss.setReuseAddress(true);
                ss.bind(new java.net.InetSocketAddress(CALL_PORT));
                callSigState = "监听中";
                while (running) {
                    final Socket sk = ss.accept();
                    Thread t = new Thread(new Runnable() {
                        @Override public void run() {
                            try {
                                sk.setSoTimeout(3000);
                                java.io.BufferedReader in = new java.io.BufferedReader(
                                        new java.io.InputStreamReader(sk.getInputStream(), "UTF-8"));
                                String line = in.readLine();
                                if (line != null && !line.isEmpty()) {
                                    received++; bytesReceived += line.length();
                                    YuelRepo.get(c).onPacket(line, sk.getInetAddress().getHostAddress());
                                }
                            } catch (Throwable ignored) {}
                            finally { try { sk.close(); } catch (Throwable ignored) {} }
                        }
                    }, "yuel-call-sig-read");
                    t.setDaemon(true); t.start();
                }
            } catch (Exception e) { callSigState = "重连中"; }
            finally { if (ss != null) try { ss.close(); } catch (Exception ignored) {} }
            if (running) try { Thread.sleep(1200L); } catch (InterruptedException ignored) {}
        }
    }
    private volatile String callSigState = "未启动";
    private volatile long callSigOk = 0L, callSigFail = 0L;

    /** 3.8.0 通话信令定向 TCP 投递：UDP 广播 + 活跃对端定向单播之外再走一条可靠连接 */
    public void sendCallSignal(String json, String targetIp) {
        if (!running || c == null || json == null) return;
        send(json); // 原 UDP 全通道（含子网广播、蓝牙链路）保留
        java.util.Set<String> ips = new java.util.HashSet<>();
        if (targetIp != null && !targetIp.isEmpty() && !targetIp.startsWith("bt:")) ips.add(targetIp);
        for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).db().activePeers())
            if (p.ip != null && !p.ip.isEmpty() && !p.ip.startsWith("bt:")) ips.add(p.ip);
        for (final String ip : ips) {
            final String packet = json;
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    java.net.Socket sk = null;
                    try {
                        sk = new java.net.Socket();
                        sk.connect(new java.net.InetSocketAddress(ip, CALL_PORT), 1500);
                        sk.setSoTimeout(1500);
                        java.io.OutputStream os = sk.getOutputStream();
                        os.write((packet + "\n").getBytes("UTF-8")); os.flush();
                        sent++; bytesSent += packet.length(); callSigOk++;
                    } catch (Throwable ignored) { callSigFail++; }
                    finally { if (sk != null) try { sk.close(); } catch (Throwable ignored) {} }
                }
            }, "yuel-call-sig-send");
            t.setDaemon(true); t.start();
        }
    }
    public String callSigStatus() {
        return "通话信令 TCP " + CALL_PORT + " " + callSigState
                + " · 定向成功 " + callSigOk + " / 失败 " + callSigFail;
    }

    private void tcpLoop() {
        while (running) {
            ServerSocket ss = null;
            try {
                ss = new ServerSocket(); ss.setReuseAddress(true);
                ss.bind(new java.net.InetSocketAddress(TCP_PORT));
                tcpState = "监听中";
                while (running) {
                    final Socket sk = ss.accept();
                    Thread t = new Thread(new Runnable() {
                        @Override public void run() {
                            try {
                                sk.setSoTimeout(30000);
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
            } catch (Exception e) {
                tcpState = "重连中";
            } finally { if (ss != null) try { ss.close(); } catch (Exception ignored) {} }
            if (running) try { Thread.sleep(1200L); } catch (InterruptedException ignored) {}
        }
    }

    /** 由 WifiManager 的 DHCP 信息推导子网广播地址，纯本地计算、不需要额外权限 */
    private String subnetBroadcast() {
        try {
            WifiManager w = (WifiManager) c.getSystemService(Context.WIFI_SERVICE);
            if (w == null) return null;
            android.net.DhcpInfo d = w.getDhcpInfo();
            if (d == null || d.ipAddress == 0 || d.netmask == 0) return null;
            int bcast = (d.ipAddress & d.netmask) | (~d.netmask);
            return (bcast & 0xFF) + "." + ((bcast >> 8) & 0xFF) + "."
                    + ((bcast >> 16) & 0xFF) + "." + ((bcast >> 24) & 0xFF);
        } catch (Throwable ignored) { return null; }
    }
    /** 页面回前台 / 服务重启的唤醒入口：宣告上线 + 立刻补发待送达包 */
    public void wake() {
        sendHello(true, null);
        try { YuelRepo.get(c).retryUndelivered(); } catch (Throwable ignored) {}
    }
    public void sendHello(boolean reply, String onlyIp) {
        if (!running || c == null) return;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "hello"); j.put("id", YuelRepo.get(c).selfId());
            j.put("name", YuelRepo.get(c).selfName()); j.put("reply", reply ? 1 : 0);
            j.put("status", YuelRepo.get(c).setting("status", "在线"));
            j.put("city", YuelRepo.get(c).setting("city", "桂平"));
            j.put("from", YuelRepo.get(c).selfId());
            j.put("ep", YecKeyVault.epoch(c));
            YecProtocol.sign(j);
            if (onlyIp != null) sendTo(j.toString(), onlyIp); else send(j.toString());
        } catch (Exception ignored) {}
    }

    /** 广播 + 已发现对端单播，IP 去重避免同包重复送达 */
    public void send(String json) {
        if (!running || c == null) return;
        Set<String> ips = new HashSet<>();
        ips.add("255.255.255.255");
        // 2.9.0：加子网定向广播。部分路由器/AP 会丢弃 255.255.255.255，但放行 x.x.x.255
        String subnet = subnetBroadcast();
        if (subnet != null) ips.add(subnet);
        // 3.5.0：优先活跃对端（心跳窗口内、同名去重），再补历史对端 IP 兜底，
        // 避免因旧 IP 或旧账号 id 把包打向不存在的地址
        java.util.Set<String> seenNames = new java.util.HashSet<>();
        for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).db().activePeers()) {
            if (p.ip != null) ips.add(p.ip);
            if (p.name != null) seenNames.add(p.name);
        }
        for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).db().peers())
            if (p.ip != null && (p.name == null || !seenNames.contains(p.name))) ips.add(p.ip);
        for (String ip : ips) {
            if (ip == null || ip.startsWith("bt:")) continue; // bt: 由下方全链路发送覆盖，避免重复
            sendTo(json, ip);
        }
        YuelBt.get().send(json); // 蓝牙 RFCOMM 并行链路
    }
    public void sendTo(String json, String ip) {
        if (ip != null && ip.startsWith("bt:")) { YuelBt.get().sendToMac(ip.substring(3), json); return; }
        DatagramSocket s = null;
        try {
            s = new DatagramSocket(); s.setBroadcast(true);
            byte[] b = json.getBytes("UTF-8");
            DatagramPacket p = new DatagramPacket(b, b.length, InetAddress.getByName(ip), UDP_PORT);
            s.send(p); sent++; bytesSent += b.length;
        } catch (Exception ignored) {
        } finally { if (s != null) try { s.close(); } catch (Exception ignored) {} }
    }

    /** 送达回执：收到 msg 后回 ack，发送方据此标记「已送达」 */
    public void sendAck(String to, String packetId, String ip) {
        if (!running || c == null) return;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "ack"); j.put("from", YuelRepo.get(c).selfId());
            j.put("to", to); j.put("id", packetId);
            YecProtocol.sign(j);
            if (ip != null && ip.startsWith("bt:")) YuelBt.get().sendToMac(ip.substring(3), j.toString());
            else if (ip != null) sendTo(j.toString(), ip); else send(j.toString());
            acksSent++;
        } catch (Exception ignored) {}
    }

    /** 3.1.0 解密失败重同步：对端告知本包无法解封（纪元/序号不匹配），
     *  发送方据此重新封装该条消息而不是永远补发同一份解不开的旧密文。 */
    public void sendResync(String to, String pid, String ep, String ip) {
        if (!running || c == null) return;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "resync"); j.put("from", YuelRepo.get(c).selfId());
            j.put("to", to); j.put("pid", pid); j.put("ep", ep);
            YecProtocol.sign(j);
            if (ip != null && ip.startsWith("bt:")) YuelBt.get().sendToMac(ip.substring(3), j.toString());
            else if (ip != null) sendTo(j.toString(), ip); else send(j.toString());
        } catch (Throwable ignored) {}
    }

    /** 真实 TCP 文件发送：InputStream + 文件名 → 已发现的局域网对端 */
    public boolean sendFile(InputStream in, String name, long size) {
        if (c == null) return false;
        java.util.List<com.yuel.app.data.YuelModels.Peer> ps = YuelRepo.get(c).db().peers();
        if (ps.isEmpty()) return false;
        for (com.yuel.app.data.YuelModels.Peer p : ps) {
            if (p.ip == null || p.ip.startsWith("bt:")) continue; // 纯蓝牙对端走 RFCOMM，不做 TCP
            Socket sk = null;
            try {
                sk = new Socket(); sk.connect(new java.net.InetSocketAddress(p.ip, TCP_PORT), 3000);
                DataOutputStream out = new DataOutputStream(sk.getOutputStream());
                out.writeUTF(name); out.writeLong(size);
                byte[] b = new byte[8192]; int n; long left = size;
                while (left > 0 && (n = in.read(b, 0, (int) Math.min(b.length, left))) >= 0) {
                    out.write(b, 0, n); left -= n;
                }
                out.flush(); mediaSent++;
                return true;
            } catch (Exception ignored) {
            } finally { if (sk != null) try { sk.close(); } catch (Exception ignored) {} }
        }
        return false;
    }

    /** 2.9.1 真实媒体传输：把私有目录里的真实文件通过 TCP 发给所有已知局域网对端。
     *  每个对端单独开流，避免多次读取耗尽同一个 InputStream；wireName 携带 conv/key/kind/display。 */
    public int sendMediaFile(File file, String wireName) {
        if (c == null || file == null || !file.exists()) return 0;
        int ok = 0;
        // 3.9.0：先打活跃对端（心跳窗口内、真实 IP），再补历史 IP 去重。
        // 旧实现直接遍历全量 peers，过期 IP 每个卡 3 秒且可能一个都连不上，
        // 造成「索引已送达、真实语音/图片文件却永远到不了对端」。
        java.util.Set<String> ips = new java.util.LinkedHashSet<>();
        for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).db().activePeers())
            if (p.ip != null && !p.ip.isEmpty() && !p.ip.startsWith("bt:")) ips.add(p.ip);
        for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).db().peers())
            if (p.ip != null && !p.ip.isEmpty() && !p.ip.startsWith("bt:")) ips.add(p.ip);
        for (String ip : ips) {
            java.io.FileInputStream in = null;
            Socket sk = null;
            try {
                in = new java.io.FileInputStream(file);
                sk = new Socket(); sk.connect(new java.net.InetSocketAddress(ip, TCP_PORT), 1500);
                sk.setSoTimeout(5000);
                DataOutputStream out = new DataOutputStream(sk.getOutputStream());
                out.writeUTF(wireName); out.writeLong(file.length());
                byte[] b = new byte[8192]; int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
                out.flush(); ok++;
            } catch (Exception ignored) {
            } finally {
                if (in != null) try { in.close(); } catch (Exception ignored) {}
                if (sk != null) try { sk.close(); } catch (Exception ignored) {}
            }
        }
        return ok;
    }
    /** 状态里的真实媒体发送计数（供链路诊断与 YU盾 报告） */
    private volatile int mediaSent = 0;
    public int mediaSent() { return mediaSent; }

    public String status() {
        return "YuelTransport/3.11.0 · UDP " + UDP_PORT + "(" + udpState + ") / TCP " + TCP_PORT + "(" + tcpState + ")"
                + " · 发 " + sent + " 包(" + bytesSent + "B) / 收 " + received + " 包(" + bytesReceived + "B)"
                + " · ack " + acksSent + "/" + acksReceived
                + " · " + YuelBt.get().status()
                + " · 对端 " + (c == null ? 0 : YuelRepo.get(c).db().peers().size()) + " 台"
                + " · 待送达 " + (c == null ? 0 : YuelRepo.get(c).db().pendingCount()) + " 包"
                + " · 媒体 " + mediaSent + " 文件"
                + " · " + callSigStatus()
                + " · " + (running ? "运行中" : "未启动");
    }
    public boolean running() { return running; }
    public long bytesSent() { return bytesSent; }
    public long bytesReceived() { return bytesReceived; }
    public long packetsSent() { return sent; }
    public long packetsReceived() { return received; }
    public void onAckReceived() { acksReceived++; }
    public long acksSent() { return acksSent; }
    public long acksReceived() { return acksReceived; }
    public String udpState() { return udpState; }
}
