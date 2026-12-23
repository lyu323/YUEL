package com.yuel.app.net;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.SurfaceTexture;
import android.graphics.YuvImage;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import com.yuel.app.core.yec.YecCipher;
import com.yuel.app.core.yec.YecCrypto;
import com.yuel.app.core.yec.YecKeyVault;
import com.yuel.app.core.yec.YecProtocol;
import com.yuel.app.data.YuelDb;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.ui.CallActivity;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;

/** YUEL 3.0.0 局域网实时通话引擎：UDP 信令 + UDP 媒体帧。
 *  音频用 AudioRecord/AudioTrack 真实 PCM 16k 单声道双向；
 *  视频用 Camera NV21 → YuvImage JPEG 逐帧；共享屏幕用 MediaProjection + ImageReader 逐帧。
 *  不依赖 WebRTC 等外部 SDK，全部走 Android 框架 API，在已发现的同一局域网对端之间工作。 */
public final class YuelCall {
    public static final int MEDIA_PORT = 19879, MEDIA_TCP_PORT = 19880;
    public static final String K_VOICE = "voice", K_VIDEO = "video", K_SCREEN = "screen";
    private static final int RATE = 16000, AUDIO_BUF = 640;
    private static final YuelCall I = new YuelCall();
    public static YuelCall get() { return I; }

    public interface Listener {
        void onCallState(String state, String info);
        void onRemoteFrame(Bitmap bm);
    }
    private volatile Listener listener;
    private Context c;
    private volatile String callId = "", peerId = "", peerIp = "", caller = "", kind = K_VOICE;
    /** 3.13.0 共享屏幕是单向的：shareHost 记录正在共享本机屏幕的一方 id，
     *  旧实现两端共用同一个 kind，双方都以为自己该采集、又都被要求等对方画面，
     *  结果两边黑框 + 摄像头帧乱入（诊断里画面帧和摄像头同时就绪）。 */
    private volatile String shareHost = "";
    private volatile String state = "idle";
    private volatile boolean incoming = false, active = false, muted = false;
    private volatile long startTs = 0, framesIn = 0, framesOut = 0, bytesIn = 0, bytesOut = 0;
    private volatile long frameSeq = 1;
    private volatile long signalsIn = 0, signalsOut = 0, ringBacks = 0;
    private volatile boolean ringReceived = false;
    private volatile long inviteTs = 0, lastInviteTs = 0;
    private volatile int inviteRetry = 0;
    private volatile String lastInviteId = "";
    private static final long INVITE_TIMEOUT_MS = 30000L, INVITE_RETRY_MS = 1500L;
    private final Runnable inviteLoop = new Runnable() {
        @Override public void run() {
            if (!"inviting".equals(state)) return;
            if (System.currentTimeMillis() - inviteTs >= INVITE_TIMEOUT_MS) {
                stopInviteLoop();
                setState("noanswer", "对方未接听（30 秒内无应答）");
                reset();
                return;
            }
            // 3.5.0：收到对端 ring 回执即停止无脑重发，改显示"对方已响铃"
            if (ringReceived) { main.postDelayed(this, INVITE_RETRY_MS); return; }
            inviteRetry++;
            signal("invite");
            lastInviteTs = System.currentTimeMillis();
            main.postDelayed(this, INVITE_RETRY_MS);
        }
    };
    private final Runnable ringTimeout = new Runnable() {
        @Override public void run() {
            if ("incoming".equals(state)) {
                YuelNotify.stopRing(c);
                YuelNotify.clearCall(c);
                signal("reject");
                incoming = false;
                setState("ended", "来电超时未接听");
                reset();
            }
        }
    };
    private void stopInviteLoop() { main.removeCallbacks(inviteLoop); }
    private void stopRingTimeout() { main.removeCallbacks(ringTimeout); }
    private volatile boolean mediaRunning = false;
    private DatagramSocket sock;
    private java.net.ServerSocket mediaTcpServer;
    private java.net.Socket mediaTcpSock;
    private java.io.DataOutputStream mediaTcpOut;
    private volatile long mediaTcpOk = 0, mediaTcpFail = 0, lastDeliveredSeq = -1;
    private volatile long framesVideoIn = 0, framesAudioIn = 0, decodeFail = 0, frameDrop = 0;
    /** 3.12.0 采集侧真实诊断：摄像头是否真的在出帧、屏幕采集是否真的产帧 */
    private volatile long cameraStarts = 0, cameraErrors = 0, lastCameraRetry = 0;
    private volatile String cameraDiag = "未启动";
    private volatile long screenFrames = 0, screenErrors = 0, screenRebuilds = 0, lastScreenFrame = 0;
    private volatile long lastScreenGuard = 0;
    private volatile String screenDiag = "未启动";
    /** 3.12.1 通话页 UI 异常只留痕不杀进程，诊断串可直接核对 */
    private volatile long uiErrors = 0;
    private volatile String lastUiError = "";
    /** 画面帧魔数：不再只靠 1 字节 tag 区分音频/画面，避免双通道并发错分 */
    private static final byte[] IMG_MAGIC = {'Y', 'V', 'I', 'M'};
    private final Object tcpLock = new Object();
    private final java.util.Set<Long> frameSeen = java.util.Collections.synchronizedSet(
            new java.util.LinkedHashSet<Long>());
    private AudioRecord recorder; private AudioTrack track;
    private android.hardware.Camera camera;
    private HandlerThread camThread; private Handler camHandler;
    private volatile int cameraFacing = -1;
    private volatile boolean cameraStarting = false;
    private MediaProjection projection; private ImageReader imageReader; private VirtualDisplay vd;
    private Handler screenHandler; private HandlerThread screenThread;
    private volatile SurfaceTexture localTexture;
    private volatile boolean screenOn = false;
    private final Handler main = new Handler(Looper.getMainLooper());
    private YuelCall() {}

    public void attach(Context ctx) { if (c == null) c = ctx.getApplicationContext(); }
    public void setListener(Listener l) { listener = l; }
    public String state() { return state; }
    public String callId() { return callId; }
    public String peerIp() { return peerIp; }
    /** 3.14.0 「添加通话」需要排除当前对端 */
    public String peerId() { return peerId; }
    public String peerName() { return caller; }
    /** 去电时显示真实对端名（从 peers 表取），取不到退回 ID */
    public String peerNameSafe() {
        try {
            for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).db().peers())
                if (p.id.equals(peerId)) return p.name;
        } catch (Throwable ignored) {}
        return peerId.isEmpty() ? "局域网好友" : peerId;
    }
    public String kind() { return kind; }
    private String safeSelf() {
        try {
            if (c == null) c = YuelRepo.appContext();
            return c == null ? "" : YuelRepo.get(c).selfId();
        } catch (Throwable ignored) { return ""; }
    }
    public boolean isShareHost() {
        return K_SCREEN.equals(kind) && !shareHost.isEmpty() && shareHost.equals(safeSelf());
    }
    public boolean isShareViewer() { return K_SCREEN.equals(kind) && !isShareHost(); }
    public boolean incoming() { return incoming; }
    public boolean active() { return active; }
    public boolean muted() { return muted; }
    public boolean mediaReady() { return mediaRunning; }
    public long elapsedMs() { return startTs == 0 ? 0 : System.currentTimeMillis() - startTs; }
    public long framesIn() { return framesIn; }
    public long framesOut() { return framesOut; }
    public long bytesIn() { return bytesIn; }
    public long bytesOut() { return bytesOut; }

    private void signal(String action) { signalTo(action, peerId, callId); }
    private volatile String lastAckSid = "", pendingSid = "", pendingPacket = "", pendingTarget = "";
    private volatile int ackRetry = 0;
    /** 3.8.0 关键信令（accept/reject/end/busy/switch）缺回执时按 800ms 重投，最多 5 次 */
    private final Runnable ackLoop = new Runnable() {
        @Override public void run() {
            if (pendingSid.isEmpty() || pendingSid.equals(lastAckSid)) { pendingSid = ""; return; }
            if (ackRetry++ >= 5) { pendingSid = ""; return; }
            YuelTransport.get().sendCallSignal(pendingPacket, pendingTarget);
            main.postDelayed(this, 800L);
        }
    };
    /** 指定目标发信令：忙线回执必须发给新邀请方，不能沿用在通话中的旧 peerId。
     *  3.8.0 走 UDP 全通道 + TCP 信令专线，来电不再依赖单一广播包。 */
    private void signalTo(String action, String to, String cid) {
        if (c == null) c = YuelRepo.appContext();
        if (c == null) return;
        try {
            String sid = "s_" + YuelDb.newId();
            JSONObject j = new JSONObject();
            j.put("t", "call"); j.put("action", action); j.put("id", cid);
            j.put("from", YuelRepo.get(c).selfId()); j.put("to", to);
            j.put("name", YuelRepo.get(c).selfName()); j.put("kind", kind);
            j.put("sharer", shareHost); j.put("sid", sid);
            YecProtocol.sign(j);
            String packet = j.toString();
            signalsOut++;
            String targetIp = !peerIp.isEmpty() && !peerIp.startsWith("bt:") ? peerIp : findIp(to);
            YuelTransport.get().sendCallSignal(packet, targetIp);
            if (!"invite".equals(action) && !"ring".equals(action) && !"callack".equals(action)) {
                lastAckSid = ""; pendingSid = sid; pendingPacket = packet; pendingTarget = targetIp;
                ackRetry = 0; main.removeCallbacks(ackLoop); main.postDelayed(ackLoop, 800L);
            }
        } catch (Throwable ignored) {}
    }
    /** 回执某条已收到的信令，让发送方停止重投；callack 本身不再要求回执 */
    private void sendCallAck(String origSid, String to, String cid) {
        if (origSid == null || origSid.isEmpty()) return;
        if (c == null) c = YuelRepo.appContext();
        if (c == null) return;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "call"); j.put("action", "callack"); j.put("id", cid);
            j.put("from", YuelRepo.get(c).selfId()); j.put("to", to);
            j.put("name", YuelRepo.get(c).selfName()); j.put("kind", kind);
            j.put("sharer", shareHost); j.put("sid", origSid);
            YecProtocol.sign(j);
            YuelTransport.get().sendCallSignal(j.toString(),
                    !peerIp.isEmpty() && !peerIp.startsWith("bt:") ? peerIp : findIp(to));
        } catch (Throwable ignored) {}
    }
    private void setState(String s, String info) {
        state = s;
        final Listener l = listener;
        final String msg = info;
        if (l != null) main.post(new Runnable() {
            @Override public void run() {
                Listener x = listener;
                if (x != null) try { x.onCallState(state, info); } catch (Throwable ignored) {}
            }
        });
    }
    /** 3.5.0 只信活跃心跳：旧 peers 行里的过期 IP 会让 invite/媒体帧打到不存在的地址 */
    private String findIp(String peer) {
        for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).activePeers())
            if (p.id.equals(peer) && p.ip != null && !p.ip.startsWith("bt:")) return p.ip;
        return "";
    }
    /** 会话里的 peer_id 是重装/切账号前的旧 id 时，按名字找当前在线的真实对端 */
    private com.yuel.app.data.YuelModels.Peer livePeer(String peer, String name) {
        java.util.List<com.yuel.app.data.YuelModels.Peer> ps = YuelRepo.get(c).activePeers();
        for (com.yuel.app.data.YuelModels.Peer p : ps)
            if (p.id.equals(peer)) return p;
        if (name != null && !name.isEmpty())
            for (com.yuel.app.data.YuelModels.Peer p : ps)
                if (name.equals(p.name)) return p;
        for (com.yuel.app.data.YuelModels.Peer p : ps)
            if (p.ip != null && !p.ip.isEmpty() && !p.ip.startsWith("bt:")) return p;
        return null;
    }
    /** 发起通话：带真实对端 IP 校验，IP 不可达直接给出边界说明而不是假装打通 */
    public String invite(Context ctx, String peer, String k) { return invite(ctx, peer, k, ""); }
    /** 3.5.0 增加会话名兜底：conv.peer_id 可能指向旧账号 id，改为按当前心跳选真实对端 */
    public String invite(Context ctx, String peer, String k, String peerName) {
        attach(ctx);
        if (active || "incoming".equals(state)) return "已在通话中";
        YuelRepo.get(ctx).refreshDiscovery();
        com.yuel.app.data.YuelModels.Peer lp = livePeer(peer, peerName);
        if (lp == null || lp.ip == null || lp.ip.isEmpty() || lp.ip.startsWith("bt:"))
            return "对端不在线或只有蓝牙链路，无法建立实时通话";
        String ip = lp.ip;
        callId = "c_" + YuelDb.newId();
        peerId = lp.id; peerIp = ip; kind = k; caller = YuelRepo.get(c).selfName();
        shareHost = K_SCREEN.equals(k) ? YuelRepo.get(c).selfId() : "";
        ringReceived = false;
        incoming = false; active = false; startTs = 0;
        inviteTs = System.currentTimeMillis(); lastInviteTs = inviteTs; inviteRetry = 0;
        signal("invite");
        setState("inviting", "正在等待对方接听");
        stopInviteLoop();
        main.postDelayed(inviteLoop, INVITE_RETRY_MS);
        return "";
    }
    public void setKind(String k) { kind = k; }
    /** 前后摄像头真实切换：重新以另一 facing 打开并续上预览回调 */
    public synchronized void switchCamera() {
        if (!K_VIDEO.equals(kind) || cameraStarting || camHandler == null) return;
        // 3.14.0 切镜头期间置单次在途，避免 guardCamera 同秒重入造成双 Camera.open
        cameraStarting = true;
        cameraFacing = cameraFacing == android.hardware.Camera.CameraInfo.CAMERA_FACING_BACK
                ? android.hardware.Camera.CameraInfo.CAMERA_FACING_FRONT
                : android.hardware.Camera.CameraInfo.CAMERA_FACING_BACK;
        camHandler.post(new Runnable() {
            @Override public void run() {
                try { if (camera != null) { camera.stopPreview(); camera.release(); } } catch (Throwable ignored) {}
                camera = null;
            }
        });
        final Handler h = camHandler;
        h.post(new Runnable() {
            @Override public void run() { openCameraById(localTexture); }
        });
    }
    private void openCameraById(SurfaceTexture st) {
        try {
            int n = android.hardware.Camera.getNumberOfCameras();
            int pick = 0;
            for (int i = 0; i < n; i++) {
                android.hardware.Camera.CameraInfo ci = new android.hardware.Camera.CameraInfo();
                android.hardware.Camera.getCameraInfo(i, ci);
                if (ci.facing == (cameraFacing < 0
                        ? android.hardware.Camera.CameraInfo.CAMERA_FACING_FRONT : cameraFacing)) { pick = i; break; }
            }
            android.hardware.Camera.CameraInfo info = new android.hardware.Camera.CameraInfo();
            if (n > 0) android.hardware.Camera.getCameraInfo(pick, info);
            if (cameraFacing < 0) cameraFacing = n > 0 ? info.facing
                    : android.hardware.Camera.CameraInfo.CAMERA_FACING_BACK;
            camera = android.hardware.Camera.open(pick);
            android.hardware.Camera.Parameters pm = camera.getParameters();
            // 3.15.0 旧实现写死 320x240 + JPEG 40：画面必然糊；且 NV21 横屏帧
            // 不按传感器方向旋转，竖屏容器里被压成一条横向细带（图二「扭曲」根因）。
            final int[] size = pickPreviewSize(pm);
            final int pw = size[0], ph = size[1];
            final int rotation = info.orientation;
            pm.setPreviewSize(pw, ph);
            pm.setPreviewFormat(android.graphics.ImageFormat.NV21);
            // 3.16.0 连续视频自动对焦 + 稳定帧率：近距离拍物体不再糊成一片
            try {
                java.util.List<String> fm = pm.getSupportedFocusModes();
                if (fm != null && fm.contains(android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))
                    pm.setFocusMode(android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
                else if (fm != null && fm.contains(android.hardware.Camera.Parameters.FOCUS_MODE_AUTO))
                    pm.setFocusMode(android.hardware.Camera.Parameters.FOCUS_MODE_AUTO);
            } catch (Throwable ignored) {}
            try {
                java.util.List<int[]> ranges = pm.getSupportedPreviewFpsRange();
                if (ranges != null) {
                    int[] best = null;
                    for (int[] r : ranges)
                        if (r != null && r.length >= 2 && r[0] >= 15000
                                && (best == null || r[0] > best[0])) best = r;
                    if (best != null) pm.setPreviewFpsRange(best[0], best[1]);
                }
            } catch (Throwable ignored) {}
            camera.setParameters(pm);
            // 3.12.0：new SurfaceTexture(11) 在无 EGL 上下文的相机线程上构造会抛异常，
            // 被外层 catch 吞掉后 camera=null，而 TextureView 的 surface 回调是一次性的，
            // 于是接听方摄像头永远起不来（framesOut=0，对端只能看到黑屏）。
            // 没有真实预览纹理时改用 setPreviewDisplay(null) 的纯回调采集，合法且不需要 GL。
            if (st != null || localTexture != null)
                camera.setPreviewTexture(st != null ? st : localTexture);
            else try { camera.setPreviewDisplay(null); } catch (Throwable ignored) {}
            final byte[] buf = new byte[pw * ph * 3 / 2];
            camera.setPreviewCallbackWithBuffer(new android.hardware.Camera.PreviewCallback() {
                @Override public void onPreviewFrame(byte[] data, android.hardware.Camera cam) {
                    try {
                        if (mediaRunning && K_VIDEO.equals(kind)) {
                            // 3.16.0 旧链路「压 JPEG → 解码旋转 → 再压 JPEG」两次有损，明显糊；
                            // 改为在 NV21 上无损旋转/缩放后再做唯一一次 JPEG 压缩。
                            byte[] nv = rotateNv21(data, pw, ph, rotation);
                            int w = nv == null ? pw : (rotation % 180 == 0 ? pw : ph);
                            int h = nv == null ? ph : (rotation % 180 == 0 ? ph : pw);
                            byte[] src = nv == null ? data : nv;
                            float k = Math.min(1f, YuelVideoProfile.targetWidth() / (float) Math.max(1, w));
                            if (k < 1f) {
                                byte[] scaled = scaleNv21(src, w, h,
                                        Math.max(2, (int) (w * k) & ~1), Math.max(2, (int) (h * k) & ~1));
                                if (scaled != null) {
                                    w = Math.max(2, (int) (w * k) & ~1);
                                    h = Math.max(2, (int) (h * k) & ~1);
                                    src = scaled;
                                }
                            }
                            YuvImage y = new YuvImage(src, android.graphics.ImageFormat.NV21, w, h, null);
                            ByteArrayOutputStream o = new ByteArrayOutputStream();
                            y.compressToJpeg(new android.graphics.Rect(0, 0, w, h),
                                    YuelVideoProfile.jpegQuality(), o);
                            sendFrame(o.toByteArray());
                        }
                        cam.addCallbackBuffer(buf);
                    } catch (Throwable ignored) {}
                }
            });
            camera.addCallbackBuffer(buf); camera.startPreview();
            cameraStarts++; cameraDiag = "就绪 · " + pw + "×" + ph + " 旋转" + rotation
                    + "° · " + (st != null ? "本机小窗" : "纯回调采集");
        } catch (Throwable e) {
            cameraErrors++; cameraDiag = "启动失败 · " + shortErr(e);
            try { camera.release(); } catch (Throwable ignored2) {}
            camera = null;
        } finally { cameraStarting = false; }
    }
    /** 3.12.1 页面侧异常上报：计数 + 短原因，进入 status 与 YU盾 报告 */
    public void reportUiError(String where, Throwable t) {
        uiErrors++;
        lastUiError = where + " · " + shortErr(t);
        try { android.util.Log.e("YUEL", "callUi[" + where + "]: " + t, t); } catch (Throwable ignored) {}
    }
    public long uiErrors() { return uiErrors; }
    public String callUiStatus() {
        return "通话页异常 " + uiErrors + " · " + (lastUiError.isEmpty() ? "无" : lastUiError);
    }
    /** 3.15.0 选择 >=640 宽且 <=1280 的最大支持预览尺寸，兼顾清晰度与编码开销 */
    private static int[] pickPreviewSize(android.hardware.Camera.Parameters pm) {
        try {
            java.util.List<android.hardware.Camera.Size> ss = pm.getSupportedPreviewSizes();
            int bw = 320, bh = 240; long best = 0;
            if (ss != null) for (android.hardware.Camera.Size z : ss) {
                if (z.width > 1280 || z.width < 640) continue;
                long area = (long) z.width * z.height;
                if (area > best) { best = area; bw = z.width; bh = z.height; }
            }
            return new int[]{bw, bh};
        } catch (Throwable ignored) { return new int[]{320, 240}; }
    }
    /** 3.16.0 NV21 无损旋转（仅支持 90 的倍数）：Y 平面逐行搬移、VU 交错平面按 2x2 块搬移。
     *  避免在 JPEG 域旋转造成第二次有损压缩，画面清晰度显著提升。 */
    private static byte[] rotateNv21(byte[] src, int w, int h, int deg) {
        int r = ((deg % 360) + 360) % 360;
        if (r == 0 || src == null) return null;
        if (r != 90 && r != 180 && r != 270) return null;
        int ow = (r % 180 == 0) ? w : h, oh = (r % 180 == 0) ? h : w;
        int size = ow * oh * 3 / 2;
        if (src.length < size) return null;
        byte[] out = new byte[size];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int nx, ny;
            if (r == 90) { nx = h - 1 - y; ny = x; }
            else if (r == 180) { nx = w - 1 - x; ny = h - 1 - y; }
            else { nx = y; ny = w - 1 - x; }
            out[ny * ow + nx] = src[y * w + x];
        }
        for (int y = 0; y < h / 2; y++) for (int x = 0; x < w / 2; x++) {
            int nx, ny;
            if (r == 90) { nx = h / 2 - 1 - y; ny = x; }
            else if (r == 180) { nx = w / 2 - 1 - x; ny = h / 2 - 1 - y; }
            else { nx = y; ny = w / 2 - 1 - x; }
            int si = w * h + y * w + x * 2;
            int oi = ow * oh + ny * ow + nx * 2;
            if (oi + 1 < size && si + 1 < src.length) {
                out[oi] = src[si]; out[oi + 1] = src[si + 1];
            }
        }
        return out;
    }
    /** 3.16.0 NV21 最近邻缩放：避免整幅全尺寸压 JPEG 后触发超限重压（又一次有损） */
    private static byte[] scaleNv21(byte[] src, int w, int h, int nw, int nh) {
        try {
            nw = nw & ~1; nh = nh & ~1;
            if (nw < 2 || nh < 2) return null;
            byte[] out = new byte[nw * nh * 3 / 2];
            for (int y = 0; y < nh; y++) {
                int sy = y * h / nh;
                for (int x = 0; x < nw; x++) {
                    int sx = x * w / nw;
                    out[y * nw + x] = src[sy * w + sx];
                }
            }
            for (int y = 0; y < nh / 2; y++) {
                int sy = y * h / nh;
                for (int x = 0; x < nw / 2; x++) {
                    int sx = x * w / nw;
                    int si = w * h + sy * w + sx * 2;
                    int oi = nw * nh + y * nw + x * 2;
                    if (si + 1 < src.length && oi + 1 < out.length) {
                        out[oi] = src[si]; out[oi + 1] = src[si + 1];
                    }
                }
            }
            return out;
        } catch (Throwable ignored) { return null; }
    }
    /** 按传感器方向把 NV21 压出的横屏 JPEG 旋成竖屏，避免远端画面被拉成细长条 */
    private static byte[] rotateJpeg(byte[] jpg, int deg, int quality) {
        if (jpg == null || jpg.length == 0 || deg % 360 == 0) return jpg;
        android.graphics.Bitmap bm = null, out = null;
        try {
            bm = BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
            if (bm == null) return jpg;
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.postRotate(deg);
            out = android.graphics.Bitmap.createBitmap(bm, 0, 0,
                    bm.getWidth(), bm.getHeight(), m, true);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            out.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, o);
            return o.toByteArray();
        } catch (Throwable t) { return jpg; }
        finally {
            try { if (out != null && out != bm) out.recycle(); } catch (Throwable ignored) {}
            try { if (bm != null) bm.recycle(); } catch (Throwable ignored) {}
        }
    }
    private static String shortErr(Throwable t) {
        String m = t == null ? "" : (t.getClass().getSimpleName() + ": " + t.getMessage());
        return m.length() > 70 ? m.substring(0, 70) : m;
    }
    public boolean cameraAlive() { return camera != null; }
    /** 3.12.0 摄像头就绪守护：接听/授权/切回视频后若采集没起来，用已有预览纹理限频重试 */
    public synchronized void guardCamera() {
        if (!active || !mediaRunning) return;
        if (!K_VIDEO.equals(kind)) { if (camera != null) stopCameraAsync(); return; }
        if (camera != null || cameraStarting) return;
        long now = System.currentTimeMillis();
        if (now - lastCameraRetry < 2000L) return;
        lastCameraRetry = now;
        startCamera(localTexture);
    }

    /** 网络收包统一入口：invite / accept / reject / end / switch */
    public void onSignal(JSONObject j, final String ip) {
        attach(YuelRepo.appContext());
        if (c == null) return;
        signalsIn++;
        String action = j.optString("action", ""), id = j.optString("id", "");
        String from = j.optString("from", "");
        if ("callack".equals(action)) {
            lastAckSid = j.optString("sid", ""); pendingSid = "";
            main.removeCallbacks(ackLoop); return;
        }
        // 任何真实信令都先回执，发送方据此停止重投
        sendCallAck(j.optString("sid", ""), from, id);
        if ("invite".equals(action)) {
            // 3.5.0 不再用 to 过滤：conv.peer_id 常是重装/切账号前的旧 id，
            // 严格比较会把真实的 invite 静默丢弃（聊天消息不带 to 所以一直正常）。
            // onPacket 已丢弃本机回环，广播 invite 由本机的状态机决定是否接听。
            String to = j.optString("to", "");
            // 主叫每 1.5s 重发一次邀请；同 callId 只响一次铃，避免通知与铃声反复重建
            if (lastInviteId.equals(id) && "incoming".equals(state)) return;
            if (active || "incoming".equals(state)) { signalTo("busy", from, id); return; }
            callId = id; peerId = from; lastInviteId = id;
            String effIp = ip == null ? "" : ip;
            if (effIp.isEmpty() || effIp.startsWith("bt:")) effIp = findIp(from);
            peerIp = effIp;
            // 回执：主叫据此知道 invite 真正到了对端，停重发并提示"对方已响铃"
            signalTo("ring", from, id);
            kind = j.optString("kind", K_VOICE); caller = j.optString("name", "YUEL 用户");
            shareHost = K_SCREEN.equals(kind) ? from : ""; // 邀请方才是共享方，本机是观看方
            if (K_SCREEN.equals(kind)) { stopCameraAsync(); stopScreen(); }
            incoming = true; active = false;
            setState("incoming", caller + " 来电");
            try { YuelService.ensure(c); } catch (Throwable ignored) {}
            // 3.8.0：来电到达立刻宣告上线并补发待送达包，让主叫侧 IP/纪元同步
            try { YuelRepo.get(c).wakeLink(); } catch (Throwable ignored) {}
            // 全屏意图 + 通知动作是后台/锁屏来电唯一可靠的拉起方式
            YuelNotify.showCall(c, callId, caller, kind);
            try {
                Intent i = new Intent(c, CallActivity.class);
                i.putExtra("mode", "incoming"); i.putExtra("kind", kind);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                c.startActivity(i);
            } catch (Throwable ignored) {}
            stopRingTimeout();
            main.postDelayed(ringTimeout, INVITE_TIMEOUT_MS);
            return;
        }
        if ("ring".equals(action) && "inviting".equals(state) && id.equals(callId)) {
            ringReceived = true; ringBacks++;
            if (ip != null && !ip.isEmpty() && !ip.startsWith("bt:")) peerIp = ip;
            setState("inviting", "对方已响铃，等待接听");
            return;
        }
        if (id.isEmpty() || !id.equals(callId)) return;
        if ("accept".equals(action)) {
            if (ip != null && !ip.isEmpty() && !ip.startsWith("bt:")) peerIp = ip;
            stopInviteLoop(); stopRingTimeout();
            YuelNotify.stopRing(c); YuelNotify.clearCall(c);
            incoming = false; active = true; startTs = System.currentTimeMillis();
            startMedia(); setState("connected", mediaReady()
                    ? "通话已接通" : "已接通，但媒体通道不可达（需同一 WiFi 直连 IP）");
        } else if ("reject".equals(action) || "end".equals(action) || "busy".equals(action)) {
            stopInviteLoop(); stopRingTimeout();
            YuelNotify.stopRing(c); YuelNotify.clearCall(c);
            stopMedia(); active = false; incoming = false;
            setState("busy".equals(action) ? "busy" : "ended",
                    "busy".equals(action) ? "对方正在通话中" : "通话已结束");
            reset();
        } else if ("switch".equals(action)) {
            kind = j.optString("kind", kind);
            if (K_SCREEN.equals(kind)) {
                shareHost = j.optString("sharer", from);
                // 本机是观看方：停掉自己的摄像头与屏幕采集，绝不双发画面
                if (!isShareHost()) stopScreen();
                stopCameraAsync();
            } else {
                shareHost = "";
                stopScreen();
            }
            // 3.13.0 来电前收到的 switch 只更新角色，绝不把 incoming 改成 connected，
            // 否则 accept() 的 "incoming" 判定失效、来电接不起来
            if (active) setState("connected", "画面类型已切换");
        }
    }
    private void reset() {
        callId = ""; peerId = ""; peerIp = ""; caller = ""; startTs = 0; shareHost = "";
    }

    public void accept() {
        if (!"incoming".equals(state)) return;
        stopRingTimeout(); YuelNotify.stopRing(c); YuelNotify.clearCall(c);
        incoming = false; active = true; startTs = System.currentTimeMillis();
        signal("accept"); startMedia(); setState("connected", mediaReady()
                ? "通话已接通" : "已接通，但媒体通道不可达（需同一 WiFi 直连 IP）");
    }
    public void reject() {
        stopInviteLoop(); stopRingTimeout(); YuelNotify.stopRing(c); YuelNotify.clearCall(c);
        signal("reject"); stopMedia(); active = false; incoming = false;
        setState("ended", "已拒绝来电"); reset();
    }
    public void hangup() {
        stopInviteLoop(); stopRingTimeout(); YuelNotify.stopRing(c); YuelNotify.clearCall(c);
        signal("end"); stopMedia(); active = false; incoming = false;
        setState("ended", "通话已结束"); reset();
    }
    public void setMuted(boolean m) {
        muted = m;
        try { if (recorder != null) { if (m) recorder.stop(); else recorder.startRecording(); } }
        catch (Throwable ignored) {}
    }
    /** 通话中切换为共享屏幕/视频：通知对端更新画面类型，并真实切换本端采集源 */
    /** 3.13.0 统一停摄像头：只标记一次，释放放相机线程；避免双 open 竞态与旧帧污染共享画面 */
    private synchronized void stopCameraAsync() {
        final android.hardware.Camera old = camera;
        camera = null;
        if (old == null) return;
        if (camHandler != null) camHandler.post(new Runnable() {
            @Override public void run() {
                try { old.setPreviewCallbackWithBuffer(null); old.stopPreview(); old.release(); }
                catch (Throwable ignored) {}
            }
        });
        else try { old.setPreviewCallbackWithBuffer(null); old.stopPreview(); old.release(); }
        catch (Throwable ignored) {}
    }
    /** 3.13.0 切换画面类型时同步确立唯一的共享方并广播，观看方不再自己采集 */
    public void switchKind(String k) {
        if (k == null) return;
        boolean changed = !k.equals(kind);
        kind = k;
        shareHost = K_SCREEN.equals(k) ? safeSelf() : "";
        if (!K_SCREEN.equals(k)) stopScreen();
        if (!K_VIDEO.equals(k)) stopCameraAsync();
        else if (active && camera == null && !cameraStarting) startCamera(localTexture);
        // 授权完成但 kind 早已是 screen 时也要发一次，让对端明确变成观看方
        if (changed || K_SCREEN.equals(k)) signal("switch");
    }

    // ---------- 媒体通道 ----------
    private synchronized void startMedia() {
        if (mediaRunning) return;
        if (peerIp.isEmpty() || peerIp.startsWith("bt:")) return;
        try {
            sock = new DatagramSocket(null); sock.setReuseAddress(true);
            sock.bind(new java.net.InetSocketAddress(MEDIA_PORT));
            mediaRunning = true;
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    byte[] buf = new byte[200 * 1024];
                    while (mediaRunning) {
                        try {
                            DatagramPacket p = new DatagramPacket(buf, buf.length);
                            sock.receive(p);
                            int len = p.getLength();
                            if (len < 2) continue;
                            bytesIn += len;
                            byte[] framed = new byte[len - 1];
                            System.arraycopy(p.getData(), 1, framed, 0, len - 1);
                            byte[] payload = YecCipher.openFrame(YecKeyVault.voipKey(),
                                    "broadcast", "yuel-lan", framed);
                            if (payload == null) { YecCrypto.frameRejected(); continue; }
                            deliverFrame(p.getData()[0], seqOf(framed), payload);
                        } catch (Throwable ignored) {}
                    }
                }
            }, "yuel-call-recv");
            t.setDaemon(true); t.start();
            startMediaTcpServer();
        } catch (Throwable ignored) { mediaRunning = false; return; }
        frameSeen.clear();
        startMediaWriter();
        YuelVideoProfile.reset();
        startAudio();
        if (K_VIDEO.equals(kind)) startCamera(localTexture);
        else stopCameraAsync();
        if (K_SCREEN.equals(kind) && isShareHost()) {
            // 3.12.0 共享方常在对方接听前就完成系统授权，那时 mediaRunning=false，
            // startScreen 已装配但帧全被 sendDatagram 丢弃；接通后必须显式恢复/重装配采集。
            lastScreenFrame = System.currentTimeMillis();
            if (!screenOn && projection != null && screenWidth > 0)
                attachScreen(screenWidth, screenHeight, screenDpi);
        } else if (K_SCREEN.equals(kind)) stopScreen();
    }
    /** 3.8.0 权限在通话页动态授予后重启媒体通道：此前 startMedia 已失败会永久无声无画 */
    public synchronized void restartMedia() {
        if (!active) return;
        stopMedia();
        startMedia();
    }
    /** 3.10.0 从加密帧头部直接读序号：YecCipher.lastFrameSeq() 是静态 volatile，
     *  UDP 与 TCP 两个接收线程并发 openFrame 会互相覆盖，导致画面帧拿到音频帧的序号
     *  被当成重复帧丢弃 —— 这正是「声音通了但画面全黑」的根因。 */
    private static long seqOf(byte[] framed) {
        if (framed == null || framed.length < 8) return -1;
        try { return java.nio.ByteBuffer.wrap(framed, 0, 8).getLong(); }
        catch (Throwable ignored) { return -1; }
    }
    private static boolean isImage(byte[] p) {
        return p != null && p.length >= 4 && p[0] == IMG_MAGIC[0] && p[1] == IMG_MAGIC[1]
                && p[2] == IMG_MAGIC[2] && p[3] == IMG_MAGIC[3];
    }
    /** UDP 与 TCP 媒体帧共用入口：按帧内序号去重，双通道同时到达不会重叠出杂音 */
    private void deliverFrame(byte tag, long seq, byte[] payload) {
        if (payload == null) return;
        if (seq >= 0 && !frameSeen.add(seq)) return;
        // 3.15.0 帧率提到 18fps 后窗口扩到 2048，避免频繁淘汰导致新帧被误判重复
        if (frameSeen.size() > 2048) synchronized (frameSeen) {
            java.util.Iterator<Long> it = frameSeen.iterator();
            for (int i = 0; i < 256 && it.hasNext(); i++) { it.next(); it.remove(); }
        }
        YecCrypto.frameOpened(); framesIn++;
        boolean img = tag == 1 || isImage(payload);
        int off = isImage(payload) ? IMG_MAGIC.length : 0;
        if (img) {
            // 3.14.0 屏幕共享大画面先读尺寸再降采样，杜绝 1080p JPEG 逐帧解码 OOM
            final Bitmap bm = com.yuel.app.core.yec.YecStabilityGuard.guardFrame(payload, off, 1280);
            if (bm == null) { decodeFail++; return; }
            framesVideoIn++;
            main.post(new Runnable() {
                @Override public void run() {
                    Listener l = listener;
                    if (l != null) try { l.onRemoteFrame(bm); } catch (Throwable ignored) {}
                }
            });
        } else {
            framesAudioIn++;
            // 3.16.0 增益 1.8 倍 + 抖动队列，嘈杂/太小声一起处理
            enqueueAudio(gainPcm(payload, 1.8f));
        }
        lastDeliveredSeq = seq;
    }

    /** 3.9.0 TCP 媒体专线：UDP 19879 被 AP 隔离/丢包时，音频与画面仍可经 TCP 19880 到达。
     *  帧格式 [4字节长度][1字节tag][YEC 帧]，与 UDP 共用同一套加密与序号去重。 */
    private void startMediaTcpServer() {
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                java.net.ServerSocket ss = null;
                try {
                    ss = new java.net.ServerSocket(); ss.setReuseAddress(true);
                    ss.bind(new java.net.InetSocketAddress(MEDIA_TCP_PORT));
                    mediaTcpServer = ss;
                    while (mediaRunning) {
                        final java.net.Socket sk = ss.accept();
                        Thread r = new Thread(new Runnable() {
                            @Override public void run() { readMediaTcp(sk); }
                        }, "yuel-media-tcp-read");
                        r.setDaemon(true); r.start();
                    }
                } catch (Throwable ignored) {}
                finally { if (ss != null) try { ss.close(); } catch (Throwable ignored) {} }
            }
        }, "yuel-media-tcp");
        t.setDaemon(true); t.start();
    }
    private void readMediaTcp(java.net.Socket sk) {
        try {
            sk.setSoTimeout(0);
            java.io.DataInputStream in = new java.io.DataInputStream(
                    new java.io.BufferedInputStream(sk.getInputStream()));
            while (mediaRunning) {
                int len = in.readInt();
                if (len <= 0 || len > 200000) break;
                byte[] body = new byte[len]; in.readFully(body);
                byte tag = body[0];
                byte[] framed = java.util.Arrays.copyOfRange(body, 1, body.length);
                byte[] payload = YecCipher.openFrame(YecKeyVault.voipKey(),
                        "broadcast", "yuel-lan", framed);
                if (payload == null) { YecCrypto.frameRejected(); continue; }
                deliverFrame(tag, seqOf(framed), payload);
                bytesIn += len;
            }
        } catch (Throwable ignored) {}
        finally { try { sk.close(); } catch (Throwable ignored) {} }
    }
    /** 懒连接到对端 TCP 媒体端口；UDP 不通时这条长连接承载全部音频/画面帧 */
    private void ensureMediaTcp() {
        if (mediaTcpOut != null || peerIp.isEmpty() || peerIp.startsWith("bt:")) return;
        try {
            java.net.Socket sk = new java.net.Socket();
            sk.connect(new java.net.InetSocketAddress(peerIp, MEDIA_TCP_PORT), 2000);
            sk.setTcpNoDelay(true); // 音频帧小包禁 Nagle，降低通话延迟
            mediaTcpSock = sk;
            mediaTcpOut = new java.io.DataOutputStream(
                    new java.io.BufferedOutputStream(sk.getOutputStream()));
        } catch (Throwable ignored) { mediaTcpFail++; closeMediaTcp(); }
    }
    private void closeMediaTcp() {
        try { if (mediaTcpOut != null) mediaTcpOut.close(); } catch (Throwable ignored) {}
        try { if (mediaTcpSock != null) mediaTcpSock.close(); } catch (Throwable ignored) {}
        mediaTcpOut = null; mediaTcpSock = null;
    }
    /** 3.15.0 TCP 媒体异步写队列：采集线程只入队，独立线程按序 flush。
     *  旧实现在屏幕/相机回调线程里同步 flush 网络 socket，一次阻塞就拖垮采集链，
     *  表现为共享屏幕卡顿、掉帧；画面帧入队前丢弃同队列待发的旧画面帧（只取最新）。 */
    private final java.util.LinkedList<byte[]> mediaQueue = new java.util.LinkedList<>();
    private volatile boolean mediaWriterUp = false;
    private volatile int mediaWriterGen = 0;
    private void startMediaWriter() {
        final int gen = ++mediaWriterGen;
        mediaWriterUp = true;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                while (mediaRunning && gen == mediaWriterGen) {
                    byte[] pkt = null;
                    synchronized (mediaQueue) {
                        if (mediaQueue.isEmpty()) try { mediaQueue.wait(300); } catch (Throwable ignored) {}
                        if (!mediaQueue.isEmpty()) pkt = mediaQueue.removeFirst();
                    }
                    if (pkt == null) continue;
                    synchronized (tcpLock) {
                        ensureMediaTcp();
                        final java.io.DataOutputStream o = mediaTcpOut;
                        if (o == null) { mediaTcpFail++; continue; }
                        try { o.write(pkt); o.flush(); mediaTcpOk++; bytesOut += pkt.length; }
                        catch (Throwable ignored) { mediaTcpFail++; closeMediaTcp(); }
                    }
                }
                if (gen == mediaWriterGen) mediaWriterUp = false;
            }
        }, "yuel-media-tcp-write");
        t.setDaemon(true); t.start();
    }
    private void tcpWrite(byte tag, byte[] framed) {
        if (framed == null) return;
        try {
            byte[] pkt = new byte[framed.length + 5];
            java.nio.ByteBuffer.wrap(pkt).putInt(framed.length + 1);
            pkt[4] = tag;
            System.arraycopy(framed, 0, pkt, 5, framed.length);
            synchronized (mediaQueue) {
                if (tag == 1) {
                    java.util.Iterator<byte[]> it = mediaQueue.iterator();
                    while (it.hasNext()) if (it.next()[4] == 1) it.remove();
                }
                while (mediaQueue.size() > 32) mediaQueue.removeFirst();
                mediaQueue.addLast(pkt);
                mediaQueue.notifyAll();
            }
        } catch (Throwable t) { reportUiError("tcpWrite", t); }
    }

    private void sendDatagram(byte tag, byte[] data, int len) {
        if (!mediaRunning || sock == null || peerIp.isEmpty()) return;
        byte[] framed = YecCipher.sealFrame(YecKeyVault.voipKey(), frameSeq++,
                "yuel-lan", "broadcast", java.util.Arrays.copyOf(data, len));
        if (framed == null) { YecCrypto.frameRejected(); return; }
        YecCrypto.frameSealed();
        // 3.15.0 画面帧跳过 UDP：大 JPEG 会被 IP 分片，丢一片整帧报废
        if (tag != 1) try {
            byte[] b = new byte[framed.length + 1]; b[0] = tag;
            System.arraycopy(framed, 0, b, 1, framed.length);
            DatagramPacket p = new DatagramPacket(b, b.length,
                    InetAddress.getByName(peerIp), MEDIA_PORT);
            sock.send(p); bytesOut += b.length;
        } catch (Throwable ignored) {}
        // 3.9.0 音频帧 UDP + TCP 双发；3.15.0 画面帧只走 TCP：
        // 大 JPEG 走 UDP 会被 IP 分片，丢一片整帧报废且发送阻塞采集线程，是卡顿主因之一。
        tcpWrite(tag, framed);
    }
    /** 3.16.0 播放抖动队列：网络突发到达的音频帧按 20ms 节奏匀速写 AudioTrack，
     *  上限 8 帧、超限丢最旧，避免一下子堆写造成爆音/金属感/嘈杂。 */
    private final java.util.LinkedList<byte[]> audioQueue = new java.util.LinkedList<>();
    private volatile boolean audioPlayerUp = false;
    private volatile int audioPlayerGen = 0;
    private void enqueueAudio(byte[] pcm) {
        if (pcm == null || pcm.length == 0) return;
        synchronized (audioQueue) {
            while (audioQueue.size() >= 8) audioQueue.removeFirst();
            audioQueue.addLast(pcm);
            audioQueue.notifyAll();
        }
    }
    /** PCM16 软件增益 + 软限幅，解决「听不到 / 太小声」而不削顶失真 */
    private static byte[] gainPcm(byte[] in, float gain) {
        if (in == null || in.length < 2 || gain <= 1.001f) return in;
        byte[] out = new byte[in.length & ~1];
        for (int i = 0; i + 1 < out.length; i += 2) {
            int v = (short) ((in[i] & 0xFF) | (in[i + 1] << 8));
            int g = (int) (v * gain);
            if (g > 32000) g = 32000; else if (g < -32000) g = -32000;
            out[i] = (byte) (g & 0xFF); out[i + 1] = (byte) ((g >> 8) & 0xFF);
        }
        return out;
    }
    private void startAudioPlayer() {
        final int gen = ++audioPlayerGen;
        audioPlayerUp = true;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                while (mediaRunning && gen == audioPlayerGen) {
                    byte[] pcm = null;
                    synchronized (audioQueue) {
                        if (audioQueue.isEmpty()) try { audioQueue.wait(100); } catch (Throwable ignored) {}
                        if (!audioQueue.isEmpty()) pcm = audioQueue.removeFirst();
                    }
                    if (pcm == null) continue;
                    try { if (track != null && track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING)
                        track.write(pcm, 0, pcm.length); } catch (Throwable ignored) {}
                }
                if (gen == audioPlayerGen) audioPlayerUp = false;
            }
        }, "yuel-call-audio-play");
        t.setDaemon(true); t.start();
    }
    private void startAudio() {
        try {
            int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            // 3.16.0 VOICE_COMMUNICATION 让系统启用 AEC/NS/AGC，替代裸 MIC 的环境噪声；
            // 不支持时回退 MIC，保证老设备仍可通话。
            int source = MediaRecorder.AudioSource.VOICE_COMMUNICATION;
            recorder = new AudioRecord(source, RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(min, AUDIO_BUF * 8));
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                try { recorder.release(); } catch (Throwable ignored) {}
                recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, RATE,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(min, AUDIO_BUF * 8));
            }
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) return;
            track = new AudioTrack(AudioManager.STREAM_VOICE_CALL, RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(min, AUDIO_BUF * 8), AudioTrack.MODE_STREAM);
            try {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    am.setMode(AudioManager.MODE_IN_COMMUNICATION);
                    // STREAM_VOICE_CALL 默认走听筒且音量偏低，是「太小声」的主因
                    int max = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL);
                    if (max > 0) am.setStreamVolume(AudioManager.STREAM_VOICE_CALL,
                            Math.max(1, max * 85 / 100), 0);
                    am.setSpeakerphoneOn(true);
                }
            } catch (Throwable ignored) {}
            try { track.setVolume(1.0f); } catch (Throwable ignored) {}
            synchronized (audioQueue) { audioQueue.clear(); }
            recorder.startRecording(); track.play(); startAudioPlayer();
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    byte[] b = new byte[AUDIO_BUF];
                    while (mediaRunning) {
                        try {
                            int n = recorder.read(b, 0, b.length);
                            if (n > 0 && !muted) sendDatagram((byte) 0, b, n);
                        } catch (Throwable ignored) {}
                    }
                }
            }, "yuel-call-audio");
            t.setDaemon(true); t.start();
        } catch (Throwable ignored) {}
    }
    private void sendFrame(byte[] jpg) {
        if (jpg == null || jpg.length == 0) return;
        long now = System.currentTimeMillis();
        // 3.15.0 旧实现固定 90ms（约 11fps）→ 卡顿；改由画质档位控制（默认 55ms≈18fps）
        if (now - lastFrameSent < YuelVideoProfile.frameIntervalMs()) return;
        byte[] body = jpg;
        if (body.length > YuelVideoProfile.maxFrameBytes()) {
            // 3.15.0 不再一刀切 360/q35 把画面压糊：按档位宽度等比缩放 + 略降质量重压
            try {
                android.graphics.Bitmap bm = BitmapFactory.decodeByteArray(body, 0, body.length);
                if (bm != null) {
                    int tw = Math.max(480, YuelVideoProfile.targetWidth() * 3 / 4);
                    float k = Math.min(1f, tw / (float) Math.max(1, bm.getWidth()));
                    android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(bm,
                            Math.max(1, (int) (bm.getWidth() * k)),
                            Math.max(1, (int) (bm.getHeight() * k)), true);
                    ByteArrayOutputStream o = new ByteArrayOutputStream();
                    small.compress(android.graphics.Bitmap.CompressFormat.JPEG,
                            Math.max(65, YuelVideoProfile.jpegQuality() - 8), o);
                    body = o.toByteArray();
                    if (small != bm) small.recycle();
                    bm.recycle();
                }
            } catch (Throwable ignored) {}
        }
        if (body.length > YuelVideoProfile.maxFrameBytes()) { frameDrop++; return; }
        byte[] tagged = new byte[IMG_MAGIC.length + body.length];
        System.arraycopy(IMG_MAGIC, 0, tagged, 0, IMG_MAGIC.length);
        System.arraycopy(body, 0, tagged, IMG_MAGIC.length, body.length);
        lastFrameSent = now; framesOut++;
        sendDatagram((byte) 1, tagged, tagged.length);
    }
    private volatile long lastFrameSent = 0;

    /** 本地摄像头采集：NV21 → JPEG 逐帧发往对端；SurfaceTexture 由通话页的 TextureView 提供 */
    public synchronized void startCamera(final SurfaceTexture st) {
        if (camera != null || cameraStarting || c == null) return;
        localTexture = st;
        cameraStarting = true;
        // 3.12.1 复用存活的相机线程：旧实现每次守护重试都新建 HandlerThread 并二次 Camera.open，
        // 两个线程竞态会把已成功的 camera 置空，且线程无限增长最终拖垮进程。
        if (camThread == null || !camThread.isAlive()) {
            camThread = new HandlerThread("yuel-cam"); camThread.start();
            camHandler = new Handler(camThread.getLooper());
        }
        camHandler.post(new Runnable() {
            @Override public void run() { openCameraById(st); }
        });
    }
    /** 通话页 TextureView 就绪后绑定本地预览；摄像头已开时重新挂上预览纹理 */
    public void bindLocalPreview(final SurfaceTexture st) {
        localTexture = st;
        if (camera == null) { startCamera(st); return; }
        if (camHandler == null) return;
        camHandler.post(new Runnable() {
            @Override public void run() {
                try { if (camera != null) { camera.stopPreview(); camera.setPreviewTexture(st); camera.startPreview(); } }
                catch (Throwable ignored) {}
            }
        });
    }
    /** 屏幕共享：MediaProjection 用户授权后由 VirtualDisplay + ImageReader 逐帧采集 */
    /** 3.13.0 Android 14+ 要求 MediaProjection 先 registerCallback 再 createVirtualDisplay，
     *  否则抛 IllegalStateException: Must register a callback before starting capture —— 图三
     *  诊断「屏幕采集 启动失败 · IllegalStateException」正是这个，已授权却永远 0 帧。 */
    private MediaProjection.Callback projectionCb;
    public void startScreen(MediaProjection mp, int width, int height, int dpi) {
        if (mp == null || c == null) { screenDiag = "授权为空"; return; }
        stopScreen();
        projection = mp;
        try {
            projectionCb = new MediaProjection.Callback() {
                @Override public void onStop() {
                    // 系统/用户收回授权：只置标志，不回调 stopScreen 造成重入
                    if (screenOn) { screenOn = false; screenDiag = "系统收回屏幕采集授权"; }
                }
            };
            projection.registerCallback(projectionCb, null);
        } catch (Throwable t) {
            screenDiag = "回调注册失败 · " + shortErr(t);
        }
        screenWidth = width; screenHeight = height; screenDpi = dpi;
        attachScreen(width, height, dpi);
    }
    private int screenWidth = 0, screenHeight = 0, screenDpi = 0;
    /** 3.12.0 采集链路独立装配：setup 失败不再静默吞，回调异常也计数并回写真实原因 */
    private void attachScreen(int width, int height, int dpi) {
        try {
            imageReader = ImageReader.newInstance(width, height,
                    android.graphics.PixelFormat.RGBA_8888, 2);
            vd = projection.createVirtualDisplay("yuel-share", width, height, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(), null, null);
            if (vd == null) throw new IllegalStateException("VirtualDisplay 创建返回空");
            if (screenThread == null) {
                screenThread = new HandlerThread("yuel-screen"); screenThread.start();
                screenHandler = new Handler(screenThread.getLooper());
            }
            screenOn = true; lastScreenFrame = System.currentTimeMillis();
            screenDiag = "采集中 · " + width + "×" + height;
            imageReader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override public void onImageAvailable(ImageReader reader) {
                    Image img = null;
                    try {
                        img = reader.acquireLatestImage();
                        if (img == null || !screenOn) return;
                        Image.Plane plane = img.getPlanes()[0];
                        // 3.15.0 旧实现用 rowStride/pixelStride 当作位图宽度再 crop：
                        // 含 padding 的行被当成像素，画面被挤压错位（图一「扭曲」根因）。
                        // 逐行按真实 stride 取 RGBA 像素，保证 1:1 还原屏幕。
                        Bitmap bmp = screenBitmap(plane, width, height);
                        if (bmp == null) return;
                        // 3.16.0 不再每帧 createScaledBitmap 分配新位图：复用目标位图 +
                        // Canvas 绘制缩放，避免 18fps 下持续大对象分配触发 GC 卡顿
                        float k = Math.min(1f, YuelVideoProfile.targetWidth() / (float) bmp.getWidth());
                        int tw = Math.max(1, (int) (bmp.getWidth() * k)) & ~1;
                        int th = Math.max(1, (int) (bmp.getHeight() * k)) & ~1;
                        Bitmap small = scaledScreen(tw, th);
                        if (small == null) return;
                        android.graphics.Canvas cv = new android.graphics.Canvas(small);
                        cv.drawBitmap(bmp, null,
                                new android.graphics.Rect(0, 0, tw, th),
                                new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
                        ByteArrayOutputStream o = new ByteArrayOutputStream();
                        small.compress(Bitmap.CompressFormat.JPEG, YuelVideoProfile.jpegQuality(), o);
                        sendFrame(o.toByteArray());
                        screenFrames++; lastScreenFrame = System.currentTimeMillis();
                    } catch (Throwable t) {
                        screenErrors++; screenDiag = "帧处理异常 · " + shortErr(t);
                    } finally { if (img != null) try { img.close(); } catch (Throwable ignored) {} }
                }
            }, screenHandler);
        } catch (Throwable t) {
            screenDiag = "启动失败 · " + shortErr(t);
            try { if (vd != null) vd.release(); } catch (Throwable ignored) {}
            try { if (imageReader != null) imageReader.close(); } catch (Throwable ignored) {}
            vd = null; imageReader = null; screenOn = false;
        }
    }
    /** 3.15.0 按 ImageReader 真实 rowStride/pixelStride 逐行取 RGBA_8888 像素，
     *  不再把带 padding 的整行当作图像宽度；这是共享屏幕画面扭曲/错位的根治点。 */
    private volatile int[] screenPixels = null;
    private volatile Bitmap screenBmp = null, screenScaled = null;
    private Bitmap scaledScreen(int w, int h) {
        try {
            if (screenScaled == null || screenScaled.getWidth() != w || screenScaled.getHeight() != h) {
                if (screenScaled != null) { screenScaled.recycle(); screenScaled = null; }
                screenScaled = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            }
            return screenScaled;
        } catch (Throwable ignored) { return null; }
    }
    private Bitmap screenBitmap(Image.Plane plane, int width, int height) {
        try {
            ByteBuffer bb = plane.getBuffer();
            int rs = plane.getRowStride(), ps = plane.getPixelStride();
            if (rs <= 0 || ps <= 0 || bb.capacity() < (long) rs * height) return null;
            // 3.16.0 复用 int[] 与 Bitmap：1080×2400 屏幕每帧原本分配 10MB + 260 万次
            // 逐像素循环，18fps 下 GC 与 CPU 直接把共享链路拖卡；改为逐行 IntBuffer
            // 批量读取 + setPixels 复用，循环次数降到 height 次且零大对象分配。
            if (screenPixels == null || screenPixels.length != width * height)
                screenPixels = new int[width * height];
            if (screenBmp == null || screenBmp.getWidth() != width || screenBmp.getHeight() != height) {
                if (screenBmp != null) { screenBmp.recycle(); screenBmp = null; }
                screenBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            }
            if (ps == 4 && (rs & 3) == 0) {
                java.nio.ByteBuffer b = bb.duplicate();
                b.order(java.nio.ByteOrder.LITTLE_ENDIAN);
                for (int y = 0; y < height; y++) {
                    b.position(y * rs);
                    java.nio.IntBuffer ib = b.asIntBuffer();
                    if (ib.remaining() < width) return null;
                    ib.get(screenPixels, y * width, width);
                }
            } else {
                for (int y = 0; y < height; y++) {
                    int off = y * rs;
                    for (int x = 0; x < width; x++) {
                        int i = off + x * ps;
                        if (i + 3 >= bb.capacity()) return null;
                        int r = bb.get(i) & 0xFF, g = bb.get(i + 1) & 0xFF;
                        int bl = bb.get(i + 2) & 0xFF, a = bb.get(i + 3) & 0xFF;
                        // Bitmap ARGB_8888 在小端 int 中是 A<<24|B<<16|G<<8|R，
                        // ImageReader 的 RGBA 顺序必须按此交换 R/B，否则整幅画面偏色
                        screenPixels[y * width + x] = (a << 24) | (bl << 16) | (g << 8) | r;
                    }
                }
            }
            screenBmp.setPixels(screenPixels, 0, width, 0, 0, width, height);
            return screenBmp;
        } catch (Throwable t) { return null; }
    }
    /** 3.12.0 屏幕采集看门狗：VirtualDisplay 在部分 ROM 上会停在授权时刻不投帧，
     *  4 秒无帧即重建采集链路（复用已授权的 MediaProjection），不再让用户对着黑框猜。 */
    public synchronized void guardScreen() {
        if (!K_SCREEN.equals(kind)) return;
        if (!isShareHost()) {
            // 观看方不采集：任何残留的投影/摄像头都收掉，避免双发画面
            if (screenOn) stopScreen();
            screenDiag = "观看方 · 等待对方屏幕画面";
            return;
        }
        long now = System.currentTimeMillis();
        if (!active || !mediaRunning) {
            screenDiag = "采集就绪 · 等待通话接通";
            lastScreenFrame = now;
            return;
        }
        if (projection == null || screenWidth <= 0) {
            screenDiag = "尚未授权屏幕采集 · 点「共享屏幕」";
            return;
        }
        // 3.13.0 启动失败时 screenOn=false 也要能重建，不再因 !screenOn 直接返回
        if (now - lastScreenFrame < 4000L || now - lastScreenGuard < 2500L) return;
        lastScreenGuard = now;
        screenRebuilds++;
        lastScreenFrame = now;
        try { if (vd != null) vd.release(); } catch (Throwable ignored) {}
        try { if (imageReader != null) imageReader.close(); } catch (Throwable ignored) {}
        vd = null; imageReader = null; screenOn = false;
        attachScreen(screenWidth, screenHeight, screenDpi);
        screenDiag = (screenOn ? "已重建 #" + screenRebuilds + " · " : "重建失败 · ") + screenDiag;
    }
    public String screenStatus() {
        return "屏幕采集 帧" + screenFrames + "/错" + screenErrors + "/重建" + screenRebuilds
                + " · " + screenDiag;
    }
    private void stopScreen() {
        screenOn = false;
        screenDiag = "已停止";
        try { if (vd != null) vd.release(); } catch (Throwable ignored) {}
        try { if (imageReader != null) imageReader.close(); } catch (Throwable ignored) {}
        try { if (projection != null) projection.stop(); } catch (Throwable ignored) {}
        try { if (projection != null && projectionCb != null) projection.unregisterCallback(projectionCb); }
        catch (Throwable ignored) {}
        projectionCb = null;
        vd = null; imageReader = null; projection = null;
        screenWidth = 0; screenHeight = 0; screenDpi = 0;
        try { if (screenBmp != null) screenBmp.recycle(); } catch (Throwable ignored) {}
        try { if (screenScaled != null) screenScaled.recycle(); } catch (Throwable ignored) {}
        screenBmp = null; screenScaled = null; screenPixels = null;
        try { if (screenThread != null) screenThread.quitSafely(); } catch (Throwable ignored) {}
        screenThread = null; screenHandler = null;
    }
    private synchronized void stopMedia() {
        mediaRunning = false;
        synchronized (audioQueue) { audioQueue.clear(); audioQueue.notifyAll(); }
        synchronized (mediaQueue) { mediaQueue.clear(); mediaQueue.notifyAll(); }
        closeMediaTcp();
        try { if (mediaTcpServer != null) mediaTcpServer.close(); } catch (Throwable ignored) {}
        mediaTcpServer = null;
        frameSeen.clear();
        try { if (sock != null) sock.close(); } catch (Throwable ignored) {}
        sock = null;
        try { if (recorder != null) { recorder.stop(); recorder.release(); } } catch (Throwable ignored) {}
        try { if (track != null) { track.stop(); track.release(); } } catch (Throwable ignored) {}
        recorder = null; track = null;
        try {
            if (camera != null) {
                camera.setPreviewCallbackWithBuffer(null);
                camera.stopPreview(); camera.release();
            }
        } catch (Throwable ignored) {}
        camera = null; cameraStarting = false;
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) am.setMode(AudioManager.MODE_NORMAL);
        } catch (Throwable ignored) {}
        stopScreen();
        try { if (camThread != null) camThread.quitSafely(); } catch (Throwable ignored) {}
        camThread = null; camHandler = null;
    }
    /** 3.13.0 通话页状态行只显示短摘要；完整诊断折叠进「链路详情」 */
    public String shortStatus() {
        String x = stateLabel(state) + (active ? " · " + (elapsedMs() / 1000) + "s" : "");
        if ("inviting".equals(state))
            x += ringReceived ? " · 对方已响铃" : " · 已重呼 " + inviteRetry + " 次";
        if (K_SCREEN.equals(kind))
            x += isShareHost() ? " · 正在共享本机屏幕" : " · 等待对方屏幕画面";
        else if (K_VIDEO.equals(kind)) x += " · 画面 " + framesVideoIn + " 帧";
        x += " · 摄像头 " + cameraDiag;
        if (K_SCREEN.equals(kind)) x += " · " + screenStatus();
        if (uiErrors > 0) x += " · " + callUiStatus();
        // 3.14.0 未接通不显示质量标签（否则邀请阶段误报「较差」）
        if (active) x += " · 画质 " + YuelVideoProfile.name() + " · " + qualityLabel();
        return x;
    }
    private volatile long lastAdaptTs = 0, lastDropAdapt = 0, lastDecodeAdapt = 0;
    /** 3.15.0 每秒按真实链路指标升降画质档位，由通话页 tick 调用 */
    public void guardMedia() {
        if (!active) return;
        long now = System.currentTimeMillis();
        if (now - lastAdaptTs < 1000L) return;
        lastAdaptTs = now;
        long drop = frameDrop - lastDropAdapt, dec = decodeFail - lastDecodeAdapt;
        lastDropAdapt = frameDrop; lastDecodeAdapt = decodeFail;
        YuelVideoProfile.adapt(mediaQuality(), mediaTcpOk, mediaTcpFail, dec, drop);
    }
    public String videoProfileDesc() { return YuelVideoProfile.desc(); }
    /** 3.14.0 真实通话质量：以 TCP 媒体失败率、解码失败、超限丢弃、音频帧速率为依据，
     *  不再写死「通话质量良好」；返回 0=良好 1=一般 2=较差 */
    public int mediaQuality() {
        if (!active || !mediaRunning) return 2;
        long total = mediaTcpOk + mediaTcpFail;
        double failRate = total == 0 ? 0 : mediaTcpFail / (double) total;
        long errs = decodeFail + frameDrop;
        if (failRate > 0.25 || errs > 60 || framesAudioIn == 0 && elapsedMs() > 6000L) return 2;
        if (failRate > 0.05 || errs > 12 || framesIn == 0 && elapsedMs() > 4000L) return 1;
        return 0;
    }
    public String qualityLabel() {
        int q = mediaQuality();
        return q == 0 ? "通话质量良好" : q == 1 ? "通话质量一般" : "通话质量较差 · 检查同一 WiFi";
    }
    public String status() {
        return stateLabel(state) + (active ? " · " + (elapsedMs() / 1000) + "s" : "")
                + ("inviting".equals(state) ? (ringReceived ? " · 对方已响铃" : " · 已重呼 " + inviteRetry + " 次") : "")
                + " · 信令 " + signalsOut + "/" + signalsIn + " · 回执 " + ringBacks
                + " · 帧 " + framesOut + "/" + framesIn + " · 媒体 " + bytesOut + "/" + bytesIn + "B"
                + " · YEC 帧加密 " + YecCrypto.framesSealed() + "/" + YecCrypto.framesOpened()
                + " · TCP媒体 " + mediaTcpOk + "/" + mediaTcpFail
                + " · 画面帧 " + framesVideoIn + "/音频帧 " + framesAudioIn
                + " · 解码失败 " + decodeFail + " · 超限丢弃 " + frameDrop
                + " · 摄像头 " + cameraDiag + "(" + cameraStarts + "/" + cameraErrors + ")"
                + (K_SCREEN.equals(kind) ? " · " + screenStatus() : "")
                + " · " + callUiStatus() + " · 质量 " + mediaQuality()
                + " · 画质 " + YuelVideoProfile.desc();
    }
    public static String stateLabel(String st) {
        if ("inviting".equals(st)) return "正在呼叫";
        if ("incoming".equals(st)) return "来电响铃";
        if ("connected".equals(st)) return "通话中";
        if ("noanswer".equals(st)) return "对方未接听";
        if ("busy".equals(st)) return "对方忙";
        if ("ended".equals(st)) return "已结束";
        return "空闲";
    }
    /** 供 YEC 自检：端口/类型/状态机常量闭合，不触碰真实媒体设备 */
    public static boolean selfTest() {
        return MEDIA_PORT == 19879 && MEDIA_TCP_PORT == 19880 && RATE == 16000 && AUDIO_BUF == 640
                && K_VOICE.equals("voice") && K_VIDEO.equals("video") && K_SCREEN.equals("screen")
                && get().status().contains("帧") && get().status().contains("信令")
                && INVITE_TIMEOUT_MS == 30000L && INVITE_RETRY_MS == 1500L;
    }
}
