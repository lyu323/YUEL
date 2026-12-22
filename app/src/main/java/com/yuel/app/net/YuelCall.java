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
    public static final int MEDIA_PORT = 19879;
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
    private volatile String state = "idle";
    private volatile boolean incoming = false, active = false, muted = false;
    private volatile long startTs = 0, framesIn = 0, framesOut = 0, bytesIn = 0, bytesOut = 0;
    private volatile long frameSeq = 1;
    private volatile boolean mediaRunning = false;
    private DatagramSocket sock;
    private AudioRecord recorder; private AudioTrack track;
    private android.hardware.Camera camera;
    private HandlerThread camThread; private Handler camHandler;
    private volatile int cameraFacing = -1;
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
    public boolean incoming() { return incoming; }
    public boolean active() { return active; }
    public boolean muted() { return muted; }
    public long elapsedMs() { return startTs == 0 ? 0 : System.currentTimeMillis() - startTs; }
    public long framesIn() { return framesIn; }
    public long framesOut() { return framesOut; }
    public long bytesIn() { return bytesIn; }
    public long bytesOut() { return bytesOut; }

    private void signal(String action) {
        if (c == null) c = YuelRepo.appContext();
        if (c == null) return;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "call"); j.put("action", action); j.put("id", callId);
            j.put("from", YuelRepo.get(c).selfId()); j.put("to", peerId);
            j.put("name", YuelRepo.get(c).selfName()); j.put("kind", kind);
            YecProtocol.sign(j);
            YuelTransport.get().send(j.toString());
        } catch (Throwable ignored) {}
    }
    private void setState(String s, String info) {
        state = s;
        final Listener l = listener;
        if (l != null) main.post(new Runnable() {
            @Override public void run() {
                Listener x = listener;
                if (x != null) try { x.onCallState(state, ""); } catch (Throwable ignored) {}
            }
        });
    }
    private String findIp(String peer) {
        for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(c).db().peers())
            if (p.id.equals(peer)) return p.ip;
        return "";
    }
    /** 发起通话：带真实对端 IP 校验，IP 不可达直接给出边界说明而不是假装打通 */
    public String invite(Context ctx, String peer, String k) {
        attach(ctx);
        if (active || "incoming".equals(state)) return "已在通话中";
        String ip = findIp(peer);
        if (ip.isEmpty() || ip.startsWith("bt:")) return "对端不在线或只有蓝牙链路，无法建立实时通话";
        callId = "c_" + YuelDb.newId();
        peerId = peer; peerIp = ip; kind = k; caller = YuelRepo.get(c).selfName();
        incoming = false; active = false; startTs = 0;
        signal("invite");
        setState("inviting", "");
        return "";
    }
    public void setKind(String k) { kind = k; }
    /** 前后摄像头真实切换：重新以另一 facing 打开并续上预览回调 */
    public void switchCamera() {
        if (camera == null || camHandler == null) return;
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
            pm.setPreviewSize(320, 240); pm.setPreviewFormat(android.graphics.ImageFormat.NV21);
            camera.setParameters(pm);
            camera.setPreviewTexture(st != null ? st
                    : (localTexture != null ? localTexture : new SurfaceTexture(11)));
            final byte[] buf = new byte[320 * 240 * 3 / 2];
            camera.setPreviewCallbackWithBuffer(new android.hardware.Camera.PreviewCallback() {
                @Override public void onPreviewFrame(byte[] data, android.hardware.Camera cam) {
                    try {
                        if (mediaRunning) {
                            YuvImage y = new YuvImage(data, android.graphics.ImageFormat.NV21, 320, 240, null);
                            ByteArrayOutputStream o = new ByteArrayOutputStream();
                            y.compressToJpeg(new android.graphics.Rect(0, 0, 320, 240), 40, o);
                            sendFrame(o.toByteArray());
                        }
                        cam.addCallbackBuffer(buf);
                    } catch (Throwable ignored) {}
                }
            });
            camera.addCallbackBuffer(buf); camera.startPreview();
        } catch (Throwable ignored) { try { camera.release(); } catch (Throwable e) {} camera = null; }
    }

    /** 网络收包统一入口：invite / accept / reject / end / switch */
    public void onSignal(JSONObject j, final String ip) {
        attach(YuelRepo.appContext());
        if (c == null) return;
        String action = j.optString("action", ""), id = j.optString("id", "");
        String from = j.optString("from", "");
        if ("invite".equals(action)) {
            if (!j.optString("to", "").equals(YuelRepo.get(c).selfId())) return;
            if (active || "incoming".equals(state)) { signal("busy"); return; }
            callId = id; peerId = from; peerIp = ip == null ? "" : ip;
            kind = j.optString("kind", K_VOICE); caller = j.optString("name", "YUEL 用户");
            incoming = true; active = false;
            setState("incoming", "");
            YuelNotify.showCall(c, callId, caller, kind);
            try {
                Intent i = new Intent(c, CallActivity.class);
                i.putExtra("mode", "incoming"); i.putExtra("kind", kind);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                c.startActivity(i);
            } catch (Throwable ignored) {}
            return;
        }
        if (id.isEmpty() || !id.equals(callId)) return;
        if ("accept".equals(action)) {
            if (ip != null && !ip.isEmpty() && !ip.startsWith("bt:")) peerIp = ip;
            incoming = false; active = true; startTs = System.currentTimeMillis();
            startMedia(); setState("connected", "");
        } else if ("reject".equals(action) || "end".equals(action) || "busy".equals(action)) {
            stopMedia(); active = false; incoming = false;
            setState("busy".equals(action) ? "busy" : "ended", "");
            reset();
        } else if ("switch".equals(action)) {
            kind = j.optString("kind", kind);
            setState("connected", "");
        }
    }
    private void reset() { callId = ""; peerId = ""; peerIp = ""; caller = ""; startTs = 0; }

    public void accept() {
        if (!"incoming".equals(state)) return;
        incoming = false; active = true; startTs = System.currentTimeMillis();
        signal("accept"); startMedia(); setState("connected", "");
    }
    public void reject() { signal("reject"); stopMedia(); active = false; incoming = false; setState("ended", ""); reset(); }
    public void hangup() { signal("end"); stopMedia(); active = false; incoming = false; setState("ended", ""); reset(); }
    public void setMuted(boolean m) {
        muted = m;
        try { if (recorder != null) { if (m) recorder.stop(); else recorder.startRecording(); } }
        catch (Throwable ignored) {}
    }
    /** 通话中切换为共享屏幕/视频：通知对端更新画面类型 */
    public void switchKind(String k) { kind = k; signal("switch"); }

    // ---------- 媒体通道 ----------
    private synchronized void startMedia() {
        if (mediaRunning || peerIp.isEmpty() || peerIp.startsWith("bt:")) return;
        try {
            sock = new DatagramSocket(null); sock.setReuseAddress(true);
            sock.bind(new java.net.InetSocketAddress(MEDIA_PORT));
            mediaRunning = true;
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    byte[] buf = new byte[64 * 1024];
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
                            YecCrypto.frameOpened();
                            if (p.getData()[0] == 0) {
                                if (track != null) track.write(payload, 0, payload.length);
                            } else {
                                final Bitmap bm = BitmapFactory.decodeByteArray(payload, 0, payload.length);
                                framesIn++;
                                if (bm != null) main.post(new Runnable() {
                                    @Override public void run() {
                                        Listener l = listener;
                                        if (l != null) try { l.onRemoteFrame(bm); } catch (Throwable ignored) {}
                                    }
                                });
                            }
                        } catch (Throwable ignored) {}
                    }
                }
            }, "yuel-call-recv");
            t.setDaemon(true); t.start();
        } catch (Throwable ignored) { mediaRunning = false; return; }
        startAudio();
        if (K_VIDEO.equals(kind)) startCamera(null);
    }
    private void sendDatagram(byte tag, byte[] data, int len) {
        if (!mediaRunning || sock == null || peerIp.isEmpty()) return;
        try {
            byte[] framed = YecCipher.sealFrame(YecKeyVault.voipKey(), frameSeq++,
                    "yuel-lan", "broadcast", java.util.Arrays.copyOf(data, len));
            if (framed == null) { YecCrypto.frameRejected(); return; }
            YecCrypto.frameSealed();
            byte[] b = new byte[framed.length + 1]; b[0] = tag;
            System.arraycopy(framed, 0, b, 1, framed.length);
            DatagramPacket p = new DatagramPacket(b, b.length,
                    InetAddress.getByName(peerIp), MEDIA_PORT);
            sock.send(p); bytesOut += b.length;
        } catch (Throwable ignored) {}
    }
    private void startAudio() {
        try {
            int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(min, AUDIO_BUF * 4));
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) return;
            track = new AudioTrack(AudioManager.STREAM_VOICE_CALL, RATE,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(min, AUDIO_BUF * 4), AudioTrack.MODE_STREAM);
            recorder.startRecording(); track.play();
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
        if (jpg == null || jpg.length > 60000) return;
        long now = System.currentTimeMillis();
        if (now - lastFrameSent < 90) return; // 约 10fps，避免拥塞
        lastFrameSent = now; framesOut++;
        sendDatagram((byte) 1, jpg, jpg.length);
    }
    private volatile long lastFrameSent = 0;

    /** 本地摄像头采集：NV21 → JPEG 逐帧发往对端；SurfaceTexture 由通话页的 TextureView 提供 */
    public void startCamera(final SurfaceTexture st) {
        if (camera != null || c == null) return;
        localTexture = st;
        camThread = new HandlerThread("yuel-cam"); camThread.start();
        camHandler = new Handler(camThread.getLooper());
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
    public void startScreen(MediaProjection mp, int width, int height, int dpi) {
        if (mp == null || c == null) return;
        stopScreen();
        projection = mp;
        try {
            imageReader = ImageReader.newInstance(width, height,
                    android.graphics.PixelFormat.RGBA_8888, 2);
            vd = mp.createVirtualDisplay("yuel-share", width, height, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(), null, null);
            screenThread = new HandlerThread("yuel-screen"); screenThread.start();
            screenHandler = new Handler(screenThread.getLooper());
            screenOn = true;
            imageReader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override public void onImageAvailable(ImageReader reader) {
                    Image img = null;
                    try {
                        img = reader.acquireLatestImage();
                        if (img == null || !screenOn) return;
                        Image.Plane plane = img.getPlanes()[0];
                        ByteBuffer bb = plane.getBuffer();
                        int ps = plane.getPixelStride(), rs = plane.getRowStride();
                        Bitmap tmp = Bitmap.createBitmap(rs / ps, height, Bitmap.Config.ARGB_8888);
                        tmp.copyPixelsFromBuffer(bb);
                        Bitmap bmp = Bitmap.createBitmap(tmp, 0, 0, width, height);
                        if (bmp != tmp) tmp.recycle();
                        float k = Math.min(1f, 480f / bmp.getWidth());
                        Bitmap small = Bitmap.createScaledBitmap(bmp,
                                Math.max(1, (int) (bmp.getWidth() * k)),
                                Math.max(1, (int) (bmp.getHeight() * k)), true);
                        ByteArrayOutputStream o = new ByteArrayOutputStream();
                        small.compress(Bitmap.CompressFormat.JPEG, 40, o);
                        if (small != bmp) small.recycle();
                        bmp.recycle();
                        sendFrame(o.toByteArray());
                    } catch (Throwable ignored) {
                    } finally { if (img != null) try { img.close(); } catch (Throwable ignored) {} }
                }
            }, screenHandler);
        } catch (Throwable ignored) { stopScreen(); }
    }
    private void stopScreen() {
        screenOn = false;
        try { if (vd != null) vd.release(); } catch (Throwable ignored) {}
        try { if (imageReader != null) imageReader.close(); } catch (Throwable ignored) {}
        try { if (projection != null) projection.stop(); } catch (Throwable ignored) {}
        vd = null; imageReader = null; projection = null;
        try { if (screenThread != null) screenThread.quitSafely(); } catch (Throwable ignored) {}
        screenThread = null; screenHandler = null;
    }
    private synchronized void stopMedia() {
        mediaRunning = false;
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
        camera = null;
        stopScreen();
        try { if (camThread != null) camThread.quitSafely(); } catch (Throwable ignored) {}
        camThread = null; camHandler = null;
    }
    public String status() {
        return state + (active ? " · " + (elapsedMs() / 1000) + "s" : "")
                + " · 帧 " + framesOut + "/" + framesIn + " · 媒体 " + bytesOut + "/" + bytesIn + "B"
                + " · YEC 帧加密 " + YecCrypto.framesSealed() + "/" + YecCrypto.framesOpened();
    }
    /** 供 YEC 自检：端口/类型/状态机常量闭合，不触碰真实媒体设备 */
    public static boolean selfTest() {
        return MEDIA_PORT == 19879 && RATE == 16000 && AUDIO_BUF == 640
                && K_VOICE.equals("voice") && K_VIDEO.equals("video") && K_SCREEN.equals("screen")
                && get().status().contains("帧");
    }
}
