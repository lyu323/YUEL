package com.yuel.app.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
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

import com.yuel.app.R;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelQr;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

/** 真实相机扫码（重制 UI）：暗色取景遮罩 + 圆角取景框 + 呼吸扫描线 + 卡片式工具栏。
 *  Camera 预览帧 → NV21 竖屏旋转 → ZXing 解码 → YuelRouter 执行动作。
 *  含点按对焦、闪光灯状态、震动反馈、相册/手动输入/我的二维码入口。 */
public final class CameraScanActivity extends Activity implements SurfaceHolder.Callback, Camera.PreviewCallback {
    private static final int REQ_CAM = 91, PICK = 92;
    private SurfaceView surface;
    private Camera camera;
    private volatile boolean done = false, decoding = false;
    private volatile long last = 0, startAt = 0;
    private TextView tip, subTip;
    private ScanOverlay overlay;
    private LinearLayout torchBtn;
    private boolean torch = false;
    private int previewW = 0, previewH = 0;
    private final EnumMap<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        // 3.7.0：formats=1d 时只解一维条码，默认 QR + 一维全格式
        boolean oneD = "1d".equals(getIntent().getStringExtra("formats"));
        hints.put(DecodeHintType.POSSIBLE_FORMATS, oneD
                ? EnumSet.of(BarcodeFormat.CODE_128, BarcodeFormat.CODE_39,
                        BarcodeFormat.CODE_93, BarcodeFormat.EAN_13, BarcodeFormat.EAN_8,
                        BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.ITF,
                        BarcodeFormat.CODABAR)
                : EnumSet.of(BarcodeFormat.QR_CODE, BarcodeFormat.CODE_128,
                        BarcodeFormat.CODE_39, BarcodeFormat.CODE_93, BarcodeFormat.EAN_13,
                        BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
                        BarcodeFormat.ITF, BarcodeFormat.CODABAR));
        hints.put(DecodeHintType.CHARACTER_SET, "UTF-8");
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B1018);
        surface = new SurfaceView(this);
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        surface.setClickable(true);
        surface.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { autoFocus(); }
        });
        overlay = new ScanOverlay(this);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        // 顶部：返回 + 标题 + 我的二维码
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackground(pill(0x66101828, 18, 0));
        top.setPadding(dd(12), dd(10), dd(12), dd(10));
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1, -2);
        tp.topMargin = dd(14); tp.leftMargin = dd(14); tp.rightMargin = dd(14);
        top.setLayoutParams(tp);
        ImageView back = iconView(R.drawable.ic_back, 22);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        top.addView(back);
        TextView tt = UiKit.text(this, "扫一扫", 16, 0xFFFFFFFF, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dd(12); tt.setLayoutParams(tlp); top.addView(tt);
        TextView my = smallPill("我的二维码");
        my.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(CameraScanActivity.this, QrActivity.class)); }
        });
        top.addView(my);
        root.addView(top);

        // 底部：状态 + 四个圆形图标动作
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackground(pill(0xE616202E, 22, 0));
        bottom.setPadding(dd(18), dd(18), dd(18), dd(20));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, -2);
        bp.gravity = Gravity.BOTTOM; bp.leftMargin = dd(14); bp.rightMargin = dd(14); bp.bottomMargin = dd(26);
        bottom.setLayoutParams(bp);
        tip = UiKit.text(this, oneD ? "将条形码对准取景框横线" : "将 YUEL 二维码完整放入取景框",
                15, 0xFFFFFFFF, true);
        tip.setGravity(Gravity.CENTER); bottom.addView(tip);
        subTip = UiKit.text(this, oneD ? "支持 EAN / UPC / Code128 / Code39 / ITF · 自动识别"
                : "支持名片 / 收款 / 频道 / 文本码 · 自动识别", 11, 0xFF9AA8BE, false);
        subTip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dd(4); sp.bottomMargin = dd(16); subTip.setLayoutParams(sp); bottom.addView(subTip);
        LinearLayout actions = new LinearLayout(this); actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(action("相册识别", R.drawable.ic_feat_album, 0xFF2D7DFF, new View.OnClickListener() {
            @Override public void onClick(View v) { pick(); }
        }));
        torchBtn = action("闪光灯", R.drawable.ic_torch, 0xFF3A4A63, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleTorch(); }
        });
        actions.addView(torchBtn);
        actions.addView(action("手动输入", R.drawable.ic_keyboard, 0xFF3A4A63, new View.OnClickListener() {
            @Override public void onClick(View v) { manual(); }
        }));
        actions.addView(action("我的二维码", R.drawable.ic_qrcode, 0xFF3A4A63, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(CameraScanActivity.this, QrActivity.class)); }
        }));
        bottom.addView(actions);
        root.addView(bottom);
        setContentView(root);
        surface.getHolder().addCallback(this);
        startAt = System.currentTimeMillis();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAM);
    }

    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable pill(int color, int radiusDp, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color);
        d.setCornerRadius(dd(radiusDp));
        if (stroke != 0) d.setStroke(Math.max(1, dd(1)), stroke);
        return d;
    }
    private ImageView iconView(int res, int sizeDp) {
        ImageView v = new ImageView(this); v.setImageResource(res);
        v.setLayoutParams(new LinearLayout.LayoutParams(dd(sizeDp), dd(sizeDp)));
        return v;
    }
    private TextView smallPill(String s) {
        TextView t = UiKit.text(this, s, 12, 0xFFEAF2FF, true);
        t.setBackground(pill(0x332D7DFF, 999, 0));
        t.setPadding(dd(12), dd(6), dd(12), dd(6));
        return t;
    }
    /** 圆形图标 + 说明文字的动作项 */
    private LinearLayout action(String label, int iconRes, int tint, View.OnClickListener click) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout circle = new FrameLayout(this);
        circle.setBackground(pill(tint, 999, 0));
        circle.setLayoutParams(new LinearLayout.LayoutParams(dd(46), dd(46)));
        ImageView iv = new ImageView(this); iv.setImageResource(iconRes);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dd(24), dd(24));
        ip.gravity = Gravity.CENTER; circle.addView(iv, ip);
        v.addView(circle);
        TextView t = UiKit.text(this, label, 11, 0xFFC9D4E6, false);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dd(7); t.setLayoutParams(lp); v.addView(t);
        v.setOnClickListener(click);
        return v;
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == REQ_CAM && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) openCamera();
        else { tip.setText("未获得相机权限"); subTip.setText("可用「相册识别」或「手动输入」"); }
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
            if (camera == null) { tip.setText("未找到可用后置相机"); subTip.setText("可用「相册识别」"); return; }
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
            if (sz == null) { tip.setText("相机无可用预览尺寸"); release(); return; }
            previewW = sz.width; previewH = sz.height;
            try { camera.setParameters(p); } catch (Throwable ignored) {}
            camera.setPreviewDisplay(surface.getHolder());
            camera.setPreviewCallbackWithBuffer(this);
            int buf = previewW * previewH * 3 / 2;
            try { camera.addCallbackBuffer(new byte[buf]); camera.addCallbackBuffer(new byte[buf]); }
            catch (Throwable ignored) { camera.setPreviewCallbackWithBuffer(null); camera.setPreviewCallback(this); }
            try { camera.startPreview(); }
            catch (Throwable e) {
                try { Thread.sleep(120L); camera.startPreview(); }
                catch (Throwable e2) { tip.setText("相机预览启动失败"); subTip.setText("可用「相册识别」"); release(); return; }
            }
            tip.setText("相机已就绪 · " + previewW + "×" + previewH);
            subTip.setText("对准 YUEL 二维码，轻点画面对焦");
        } catch (Exception e) {
            tip.setText("相机打开失败：" + e.getMessage()); subTip.setText("可用「相册识别」");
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
    private void autoFocus() {
        if (camera == null || done) return;
        try {
            camera.cancelAutoFocus();
            camera.autoFocus(new Camera.AutoFocusCallback() {
                @Override public void onAutoFocus(boolean success, Camera cam) {}
            });
            overlay.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Throwable ignored) {}
    }
    private void release() {
        try { if (camera != null) { camera.setPreviewCallbackWithBuffer(null); camera.stopPreview(); camera.release(); } }
        catch (Exception ignored) {}
        camera = null;
    }
    @Override protected void onDestroy() { if (overlay != null) overlay.active = false; release(); super.onDestroy(); }

    private void toggleTorch() {
        if (camera == null) { toast("相机未就绪"); return; }
        try {
            Camera.Parameters p = camera.getParameters();
            torch = !torch;
            p.setFlashMode(torch ? Camera.Parameters.FLASH_MODE_TORCH : Camera.Parameters.FLASH_MODE_OFF);
            camera.setParameters(p);
            if (torchBtn != null) {
                View circle = torchBtn.getChildAt(0);
                if (circle != null) circle.setBackground(pill(torch ? 0xFFFFB020 : 0xFF3A4A63, 999, 0));
            }
            toast(torch ? "闪光灯已开" : "闪光灯已关");
        } catch (Exception e) { toast("该设备不支持闪光灯"); }
    }
    private void pick() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "选择二维码图片"), PICK);
    }
    private void manual() {
        Intent i = new Intent(this, ScanActivity.class);
        i.putExtra("manual", true);
        startActivity(i);
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            Bitmap bm = BitmapFactory.decodeStream(getContentResolver().openInputStream(u), null,
                    new BitmapFactory.Options());
            String s = YuelQr.decodeSmart(bm);
            if (s == null) { tip.setText("相册图片未识别到二维码"); subTip.setText("可换清晰原图再试"); return; }
            finishWith(s);
        } catch (Exception e) { tip.setText("读取图片失败：" + e.getMessage()); }
    }

    @Override public void onPreviewFrame(final byte[] data, Camera cam) {
        long now = System.currentTimeMillis();
        if (data == null || cam == null) return;
        if (done || decoding || now - last < 300L) { safeRecycle(cam, data); return; }
        last = now; decoding = true;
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
                        com.yuel.app.core.yec.YecStabilityGuard.guardUi(surface, new Runnable() {
                            @Override public void run() {
                                decoding = false;
                                if (result != null && !done) { finishWith(result); return; }
                                if (!done && System.currentTimeMillis() - startAt > 8000L) {
                                    tip.setText("识别中…");
                                    subTip.setText("请靠近一些、保持画面稳定，或用相册识别");
                                }
                            }
                        });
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
        if (overlay != null) { overlay.success = true; overlay.active = false; overlay.invalidate(); }
        String msg = YuelRepo.get(this).applyQr(s);
        tip.setText("识别成功");
        subTip.setText(s.length() > 46 ? s.substring(0, 46) + "…" : s);
        overlay.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        surface.postDelayed(new Runnable() { @Override public void run() { finish(); } }, 1800L);
    }

    private String decode(byte[] nv21, int w, int h) {
        if (w <= 0 || h <= 0 || nv21 == null || nv21.length < w * h) return null;
        byte[] rot = rotateY(nv21, w, h);
        PlanarYUVLuminanceSource src = new PlanarYUVLuminanceSource(rot, h, w, 0, 0, h, w, false);
        try {
            Map<DecodeHintType, Object> m = new EnumMap<>(DecodeHintType.class);
            m.putAll(hints);
            return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(src)), m).getText();
        } catch (Exception e) {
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

    /** 取景遮罩：框外压暗 + 圆角取景框 + 四角蓝标 + 呼吸扫描线；识别成功转绿 */
    private static final class ScanOverlay extends View {
        volatile boolean active = true, success = false;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint corner = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        ScanOverlay(android.content.Context c) { super(c); setWillNotDraw(false); }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            int side = (int) (Math.min(w * 0.72f, h * 0.42f));
            int l = (w - side) / 2, t = (int) (h * 0.40f - side / 2f);
            if (t < dd(90)) t = dd(90);
            RectF box = new RectF(l, t, l + side, t + side);
            // EVEN_ODD 反向填充：只画取景框外的暗色遮罩
            Path p = new Path(); p.addRect(0, 0, w, h, Path.Direction.CW);
            p.addRoundRect(box, dd(20), dd(20), Path.Direction.CCW);
            p.setFillType(Path.FillType.EVEN_ODD);
            fill.setColor(success ? 0xAA071A10 : 0xB30A1018);
            cv.drawPath(p, fill);
            int accent = success ? 0xFF07C160 : 0xFF5B9BFF;
            stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(Math.max(1, dd(1)));
            stroke.setColor(0x55FFFFFF);
            cv.drawRoundRect(box, dd(20), dd(20), stroke);
            corner.setStyle(Paint.Style.STROKE); corner.setStrokeWidth(dd(4));
            corner.setStrokeCap(Paint.Cap.ROUND); corner.setColor(accent);
            int arm = dd(26), r = dd(20);
            // 左上 / 右上 / 左下 / 右下
            cv.drawLine(l + r, t, l + r + arm, t, corner); cv.drawLine(l, t + r, l, t + r + arm, corner);
            cv.drawLine(l + side - r - arm, t, l + side - r, t, corner); cv.drawLine(l + side, t + r, l + side, t + r + arm, corner);
            cv.drawLine(l + r, t + side, l + r + arm, t + side, corner); cv.drawLine(l, t + side - r - arm, l, t + side - r, corner);
            cv.drawLine(l + side - r - arm, t + side, l + side - r, t + side, corner);
            cv.drawLine(l + side, t + side - r - arm, l + side, t + side - r, corner);
            if (!success && active) {
                long now = System.currentTimeMillis();
                float phase = (now % 2600L) / 2600f;
                float y = t + dd(14) + (side - dd(28)) * (phase < 0.5f ? phase * 2f : (1f - phase) * 2f);
                line.setShader(new LinearGradient(l, y, l + side, y,
                        new int[]{0x005B9BFF, 0xFF5B9BFF, 0xFF07C160, 0x005B9BFF},
                        new float[]{0f, 0.25f, 0.75f, 1f}, Shader.TileMode.CLAMP));
                line.setStrokeWidth(dd(3));
                cv.drawLine(l + dd(10), y, l + side - dd(10), y, line);
                postInvalidateDelayed(32);
            }
        }
        private int dd(int v) { return UiKit.dp(getContext(), v); }
    }
}
