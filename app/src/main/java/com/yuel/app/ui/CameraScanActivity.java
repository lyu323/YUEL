package com.yuel.app.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.common.HybridBinarizer;

import com.yuel.app.data.YuelRepo;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

/** 真实相机扫码：Camera 预览帧 → NV21 旋转 → ZXing 解码 → YuelRouter 执行动作。 */
public final class CameraScanActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {
    private static final int REQ_CAM = 91;
    private SurfaceView surface;
    private Camera camera;
    private volatile boolean done = false, decoding = false;
    private long last = 0;
    private TextView tip;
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
        tip = UiKit.text(this, "将 YUEL 二维码放入框内", 15, 0xFFFFFFFF, true);
        tip.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 14), UiKit.dp(this, 18), UiKit.dp(this, 14));
        root.addView(tip);
        TextView album = UiKit.button(this, "从相册选二维码", UiKit.brand());
        album.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(CameraScanActivity.this, ScanActivity.class)); }
        });
        root.addView(album);
        TextView back = UiKit.button(this, "返回", UiKit.green());
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        root.addView(back);
        setContentView(root);
        surface.getHolder().addCallback(this);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAM);
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == REQ_CAM && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) openCamera();
        else tip.setText("未获得相机权限，可用「从相册选二维码」");
    }
    @Override public void surfaceCreated(SurfaceHolder h) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            openCamera();
    }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {}
    @Override public void surfaceDestroyed(SurfaceHolder h) { release(); }

    private void openCamera() {
        if (camera != null) return;
        try {
            camera = Camera.open();
            camera.setDisplayOrientation(90);
            Camera.Parameters p = camera.getParameters();
            if (p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            Camera.Size s = p.getPreviewSize();
            camera.setParameters(p);
            camera.setPreviewDisplay(surface.getHolder());
            camera.setPreviewCallback(this);
            camera.startPreview();
            tip.setText("相机已就绪，对准 YUEL 二维码");
        } catch (Exception e) {
            tip.setText("相机打开失败：" + e.getMessage() + "，可从相册选图");
            release();
        }
    }
    private void release() {
        try { if (camera != null) { camera.setPreviewCallback(null); camera.stopPreview(); camera.release(); } }
        catch (Exception ignored) {}
        camera = null;
    }
    @Override protected void onDestroy() { release(); super.onDestroy(); }

    @Override public void onPreviewFrame(final byte[] data, Camera cam) {
        long now = System.currentTimeMillis();
        if (done || decoding || now - last < 350L) return;
        last = now; decoding = true;
        final Camera.Size size = cam.getParameters().getPreviewSize();
        new Thread(new Runnable() {
            @Override public void run() {
                String text = null;
                try { text = decode(data, size.width, size.height); }
                catch (Exception ignored) {}
                final String result = text;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        decoding = false;
                        if (result != null && !done) {
                            done = true;
                            String msg = YuelRepo.get(CameraScanActivity.this).applyQr(result);
                            tip.setText("识别：" + result + "\n" + msg);
                            Toast.makeText(CameraScanActivity.this, msg, Toast.LENGTH_LONG).show();
                            surface.postDelayed(new Runnable() {
                                @Override public void run() { finish(); }
                            }, 1800L);
                        }
                    }
                });
            }
        }, "yuel-scan").start();
    }

    private String decode(byte[] nv21, int w, int h) {
        byte[] rot = rotate90(nv21, w, h);
        PlanarYUVLuminanceSource src = new PlanarYUVLuminanceSource(rot, h, w, 0, 0, h, w, false);
        try {
            Map<DecodeHintType, Object> m = new EnumMap<>(DecodeHintType.class);
            m.putAll(hints);
            return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(src)), m).getText();
        } catch (Exception e) {
            try { return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(src))).getText(); }
            catch (Exception e2) { return null; }
        }
    }
    /** NV21 顺时针 90°：竖屏预览纠正；输出宽高互换，Y 与 VU 分量分别旋转 */
    private static byte[] rotate90(byte[] src, int w, int h) {
        int nw = h, nh = w;
        byte[] out = new byte[src.length];
        int k = 0;
        for (int x = 0; x < nw; x++)
            for (int y = nh - 1; y >= 0; y--) out[k++] = src[y * w + x];
        int frame = w * h;
        for (int i = 0; i < frame / 2; i += 2) {
            int sx = (i / 2) % (w / 2), sy = (i / 2) / (w / 2);
            int ox = sy, oy = (h / 2) - 1 - sx;
            int oi = frame + (oy * (nw / 2) + ox) * 2;
            if (oi + 1 < out.length) { out[oi] = src[frame + i]; out[oi + 1] = src[frame + i + 1]; }
        }
        return out;
    }
}
