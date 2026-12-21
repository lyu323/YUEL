package com.yuel.app.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.common.HybridBinarizer;

import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelQr;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

/** 真实相机扫码：Camera 预览帧 → NV21 竖屏旋转 → ZXing 解码 → YuelRouter 执行动作。
 *  修复：Y 平面旋转越界、预览帧缓冲复用、相机/相册入口互跳循环；增强闪光灯与识别反馈。 */
public final class CameraScanActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {
    private static final int REQ_CAM = 91, PICK = 92;
    private SurfaceView surface;
    private Camera camera;
    private volatile boolean done = false, decoding = false;
    private volatile long last = 0, startAt = 0;
    private TextView tip;
    private boolean torch = false;
    private int previewW = 0, previewH = 0;
    private final EnumMap<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, EnumSet.of(BarcodeFormat.QR_CODE));
        hints.put(DecodeHintType.CHARACTER_SET, "UTF-8");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(0xFF10141C);
        surface = new SurfaceView(this);
        root.addView(surface, new LinearLayout.LayoutParams(-1, 0, 1f));
        tip = UiKit.text(this, "将 YUEL 二维码完整放入取景框", 15, 0xFFFFFFFF, true);
        tip.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 14), UiKit.dp(this, 18), UiKit.dp(this, 8));
        root.addView(tip);
        LinearLayout bar = new LinearLayout(this); bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(UiKit.dp(this, 12), 0, UiKit.dp(this, 12), UiKit.dp(this, 12));
        TextView album = UiKit.button(this, "相册识别", UiKit.brand());
        album.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        album.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pick(); } });
        bar.addView(album);
        TextView light = UiKit.button(this, "闪光灯", UiKit.green());
        light.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        light.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { toggleTorch(); } });
        bar.addView(light);
        TextView back = UiKit.button(this, "返回", UiKit.brand());
        back.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        bar.addView(back);
        root.addView(bar);
        setContentView(root);
        surface.getHolder().addCallback(this);
        startAt = System.currentTimeMillis();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAM);
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == REQ_CAM && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) openCamera();
        else tip.setText("未获得相机权限，可用「相册识别」");
    }
    @Override public void surfaceCreated(SurfaceHolder h) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            openCamera();
    }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {}
    @Override public void surfaceDestroyed(SurfaceHolder h) { release(); }

    private void openCamera() {
        if (camera != null || surface.getHolder().getSurface() == null
                || !surface.getHolder().getSurface().isValid()) return;
        try {
            camera = openBackCamera();
            if (camera == null) { tip.setText("未找到可用后置相机，可用相册识别"); return; }
            try { camera.setDisplayOrientation(90); } catch (Throwable ignored) {}
            Camera.Parameters p = camera.getParameters();
            try {
                if (p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                    p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            } catch (Throwable ignored) {}
            Camera.Size best = null;
            try {
                for (Camera.Size sz : p.getSupportedPreviewSizes()) {
                    int px = sz.width * sz.height;
                    if (px >= 640 * 480 && px <= 1920 * 1080) {
                        if (best == null || px > best.width * best.height) best = sz;
                    }
                }
                if (best != null) p.setPreviewSize(best.width, best.height);
            } catch (Throwable ignored) {}
            Camera.Size sz = p.getPreviewSize();
            if (sz == null) { tip.setText("相机无可用预览尺寸，可用相册识别"); release(); return; }
            previewW = sz.width; previewH = sz.height;
            try { camera.setParameters(p); } catch (Throwable ignored) {} // 参数被 ROM 拒绝时用默认参数继续
            camera.setPreviewDisplay(surface.getHolder());
            camera.setPreviewCallbackWithBuffer(this);
            int buf = previewW * previewH * 3 / 2;
            try { camera.addCallbackBuffer(new byte[buf]); camera.addCallbackBuffer(new byte[buf]); }
            catch (Throwable ignored) { camera.setPreviewCallbackWithBuffer(null); camera.setPreviewCallback(this); }
            try { camera.startPreview(); }
            catch (Throwable e) {
                // 部分 ROM 首次 startPreview 与 Surface 就绪存在时序竞争，重试一次
                try { Thread.sleep(120L); camera.startPreview(); }
                catch (Throwable e2) { tip.setText("相机预览启动失败，可用相册识别"); release(); return; }
            }
            tip.setText("相机已就绪 · " + previewW + "×" + previewH + " · 对准 YUEL 二维码");
        } catch (Exception e) {
            tip.setText("相机打开失败：" + e.getMessage() + "，可用相册识别");
            release();
        }
    }
    /** 优先后置摄像头；Camera.open() 在部分 ROM 上会抛异常，逐个尝试 */
    private Camera openBackCamera() {
        try {
            int n = Camera.getNumberOfCameras();
            for (int i = 0; i < n; i++) {
                Camera.CameraInfo ci = new Camera.CameraInfo();
                Camera.getCameraInfo(i, ci);
                if (ci.facing == Camera.CameraInfo.CAMERA_FACING_BACK) {
                    try { return Camera.open(i); } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
        try { return Camera.open(); } catch (Throwable ignored) {}
        return null;
    }
    private void release() {
        try { if (camera != null) { camera.setPreviewCallbackWithBuffer(null); camera.stopPreview(); camera.release(); } }
        catch (Exception ignored) {}
        camera = null;
    }
    @Override protected void onDestroy() { release(); super.onDestroy(); }

    private void toggleTorch() {
        if (camera == null) { toast("相机未就绪"); return; }
        try {
            Camera.Parameters p = camera.getParameters();
            torch = !torch;
            p.setFlashMode(torch ? Camera.Parameters.FLASH_MODE_TORCH : Camera.Parameters.FLASH_MODE_OFF);
            camera.setParameters(p);
            toast(torch ? "闪光灯已开" : "闪光灯已关");
        } catch (Exception e) { toast("该设备不支持闪光灯"); }
    }
    private void pick() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "选择二维码图片"), PICK);
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            Bitmap bm = BitmapFactory.decodeStream(getContentResolver().openInputStream(u), null,
                    new BitmapFactory.Options());
            String s = YuelQr.decodeSmart(bm);
            if (s == null) { tip.setText("相册图片未识别到二维码，可换清晰原图"); return; }
            finishWith(s);
        } catch (Exception e) { tip.setText("读取图片失败：" + e.getMessage()); }
    }

    @Override public void onPreviewFrame(final byte[] data, Camera cam) {
        long now = System.currentTimeMillis();
        if (data == null || cam == null) return;
        if (done || decoding || now - last < 300L) { safeRecycle(cam, data); return; }
        last = now; decoding = true;
        // 关键：先复制帧，再立刻归还缓冲；后台线程用副本解码
        final byte[] copy = data.clone();
        safeRecycle(cam, data);
        final int w = previewW, h = previewH;
        new Thread(new Runnable() {
            @Override public void run() {
                String text = null;
                try { text = decode(copy, w, h); } catch (Throwable ignored) {}
                final String result = text;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        decoding = false;
                        if (result != null && !done) { finishWith(result); return; }
                        if (!done && System.currentTimeMillis() - startAt > 8000L)
                            tip.setText("识别中… 请靠近一些、保持画面稳定，或用相册识别");
                    }
                });
            }
        }, "yuel-scan").start();
    }

    private void safeRecycle(Camera cam, byte[] data) {
        try { cam.addCallbackBuffer(data); } catch (Throwable ignored) {}
    }

    private void finishWith(final String s) {
        done = true;
        String msg = YuelRepo.get(this).applyQr(s);
        tip.setText("识别：" + s + "\n" + msg);
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        surface.postDelayed(new Runnable() { @Override public void run() { finish(); } }, 1800L);
    }

    private String decode(byte[] nv21, int w, int h) {
        if (w <= 0 || h <= 0 || nv21 == null || nv21.length < w * h) return null;
        byte[] rot = rotateY(nv21, w, h);
        // 旋转后宽 h、高 w；PlanarYUVLuminanceSource 只使用 Y 平面
        PlanarYUVLuminanceSource src = new PlanarYUVLuminanceSource(rot, h, w, 0, 0, h, w, false);
        try {
            Map<DecodeHintType, Object> m = new EnumMap<>(DecodeHintType.class);
            m.putAll(hints);
            return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(src)), m).getText();
        } catch (Exception e) {
            // 兜底：未旋转的原始横屏帧（部分 ROM 预览数据已随 displayOrientation 旋转）
            try {
                PlanarYUVLuminanceSource raw = new PlanarYUVLuminanceSource(nv21, w, h, 0, 0, w, h, false);
                return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(raw)), hints).getText();
            } catch (Exception e2) { return null; }
        }
    }

    /** NV21 Y 平面顺时针 90°（竖屏纠正）：输出宽 h、高 w，(x,y) → (h-1-y, x)；色度填中性 */
    private static byte[] rotateY(byte[] src, int w, int h) {
        int frame = w * h;
        byte[] out = new byte[frame + frame / 2];
        for (int y = 0; y < h; y++) {
            int row = y * w, dstBase = h - 1 - y;
            for (int x = 0; x < w; x++) out[x * h + dstBase] = src[row + x];
        }
        for (int i = frame; i < out.length; i++) out[i] = (byte) 128;
        return out;
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
