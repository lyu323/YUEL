package com.yuel.app.net;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Build;
import android.provider.MediaStore;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.io.OutputStream;
import java.util.EnumMap;
import java.util.EnumSet;
import java.nio.charset.StandardCharsets;
import java.util.Hashtable;
import java.util.Map;

/** 真实二维码系统：ZXing core 生成名片/收款/频道/文本码，多尺度多格式解析，可保存到相册。 */
public final class YuelQr {
    private YuelQr() {}

    public static Bitmap encode(String content, int size) { return encode(content, size, ErrorCorrectionLevel.M); }
    public static Bitmap encode(String content, int size, ErrorCorrectionLevel ec) {
        try {
            Hashtable<EncodeHintType, Object> hints = new Hashtable<>();
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ec);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix m = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints);
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            for (int x = 0; x < size; x++)
                for (int y = 0; y < size; y++)
                    b.setPixel(x, y, m.get(x, y) ? 0xFF10141C : 0xFFFFFFFF);
            return b;
        } catch (Exception e) { return null; }
    }

    private static Map<DecodeHintType, Object> hints() {
        Map<DecodeHintType, Object> h = new EnumMap<>(DecodeHintType.class);
        h.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        // 3.7.0：相册/通用解码同时支持 QR 与一维条码，条形码模式不再只是摆设
        h.put(DecodeHintType.POSSIBLE_FORMATS, EnumSet.of(
                BarcodeFormat.QR_CODE, BarcodeFormat.CODE_128, BarcodeFormat.CODE_39,
                BarcodeFormat.CODE_93, BarcodeFormat.EAN_13, BarcodeFormat.EAN_8,
                BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.ITF,
                BarcodeFormat.CODABAR));
        h.put(DecodeHintType.CHARACTER_SET, "UTF-8");
        return h;
    }

    /** 原图 → 多尺度 → 中心裁剪 → 旋转重试，提升相册截图/倾斜二维码识别率 */
    public static String decodeSmart(Bitmap bmp) {
        if (bmp == null) return null;
        String r = decode(bmp);
        if (r != null) return r;
        for (float f : new float[]{2f, 0.5f, 1.5f, 0.75f}) {
            Bitmap s = Bitmap.createScaledBitmap(bmp,
                    Math.max(64, (int) (bmp.getWidth() * f)), Math.max(64, (int) (bmp.getHeight() * f)), true);
            r = decode(s);
            if (r != null) return r;
        }
        int w = bmp.getWidth(), h = bmp.getHeight();
        Bitmap crop = Bitmap.createBitmap(bmp, w / 6, h / 6, w * 2 / 3, h * 2 / 3);
        r = decode(crop);
        if (r != null) return r;
        for (int deg : new int[]{90, 180, 270}) {
            android.graphics.Matrix m = new android.graphics.Matrix(); m.postRotate(deg);
            Bitmap rot = Bitmap.createBitmap(bmp, 0, 0, w, h, m, true);
            r = decode(rot);
            if (r != null) return r;
        }
        return null;
    }

    public static String decode(Bitmap bmp) {
        if (bmp == null) return null;
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        try {
            RGBLuminanceSource src = new RGBLuminanceSource(w, h, px);
            return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(src)), hints()).getText();
        } catch (Exception e) {
            try { // 无 hints 兜底，兼容部分 ROM 上 ZXing hint 行为差异
                return new MultiFormatReader().decode(
                        new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w, h, px)))).getText();
            } catch (Exception e2) { return null; }
        }
    }

    // ---------- 2.9.0 协议增强：收款码防篡改签名、协议识别、真实自测 ----------
    /** 生成带共享密钥绑定的收款码；签名只防篡改/误识别，不是端到端私密 */
    public static String signedPay(double amount, String name) {
        String n = (name == null || name.isEmpty()) ? "YUEL" : name.replace(':', '_');
        String base = "YUEL:PAY:" + String.format(java.util.Locale.CHINA, "%.2f", amount) + ":" + n;
        return base + ":" + mac(base);
    }
    private static String mac(String base) {
        byte[] out = com.yuel.app.core.yec.YecCipher.hkdf(
                com.yuel.app.core.yec.YecKeyVault.lanKey(),
                "yuel-qr-sign-v1".getBytes(StandardCharsets.UTF_8),
                base.getBytes(StandardCharsets.UTF_8), 8);
        return com.yuel.app.core.yec.YecCipher.hex(out);
    }
    /** 校验收款码签名；兼容旧版 4 段格式（无签名） */
    public static boolean verifyPay(String payload) {
        if (payload == null || !payload.startsWith("YUEL:PAY:")) return false;
        String[] p = payload.split(":", 6);
        if (p.length < 4) return false;
        if (p.length == 4) return true; // 旧格式兼容
        String base = p[0] + ":" + p[1] + ":" + p[2] + ":" + p[3];
        return p.length == 5 && mac(base).equalsIgnoreCase(p[4]);
    }
    public static double payAmount(String payload) {
        try { return Double.parseDouble(payload.split(":", 6)[2]); } catch (Exception e) { return 0; }
    }
    public static String payName(String payload) {
        String[] p = payload.split(":", 6); return p.length > 3 ? p[3] : "扫码";
    }
    /** 协议类型识别：add / pay / join / msg / card / text */
    public static String kindOf(String payload) {
        if (payload == null) return "text";
        if (payload.startsWith("YUEL:ADD:")) return "add";
        if (payload.startsWith("YUEL:PAY:")) return "pay";
        if (payload.startsWith("YUEL:JOIN:")) return "join";
        if (payload.startsWith("YUEL:MSG:")) return "msg";
        if (payload.startsWith("YUEL:CARD:")) return "card";
        return "text";
    }
    /** 彩色二维码：前景色可换，便于与钱包/名片视觉统一 */
    public static Bitmap encodeStyled(String content, int size, int fg, int bg) {
        try {
            Hashtable<EncodeHintType, Object> hints = new Hashtable<>();
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix m = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints);
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            for (int x = 0; x < size; x++)
                for (int y = 0; y < size; y++) b.setPixel(x, y, m.get(x, y) ? fg : bg);
            return b;
        } catch (Exception e) { return null; }
    }
    /** 真实自测：生成→解析往返、签名收款码通过、篡改 fail-closed、协议识别 */
    public static boolean selfTest() {
        try {
            String s = signedPay(18.50, "林囚宇");
            Bitmap bm = encodeStyled(s, 220, 0xFF10141C, 0xFFFFFFFF);
            String back = decode(bm);
            String tampered = s.substring(0, s.lastIndexOf(':') + 1) + "0000000000000000";
            return s.equals(back) && verifyPay(s) && !verifyPay(tampered)
                    && payAmount(s) == 18.50 && "pay".equals(kindOf(s))
                    && "add".equals(kindOf("YUEL:ADD:a:b")) && "text".equals(kindOf("https://x"));
        } catch (Throwable t) { return false; }
    }

    /** 真实保存二维码到系统相册（Android 10+ 走 MediaStore） */
    public static boolean saveToAlbum(Context c, Bitmap bm, String name) {
        if (bm == null || c == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, name + ".png");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/YUEL");
                android.net.Uri u = c.getContentResolver().insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (u == null) return false;
                OutputStream o = c.getContentResolver().openOutputStream(u);
                if (o == null) return false;
                boolean ok = bm.compress(Bitmap.CompressFormat.PNG, 100, o);
                o.flush(); o.close();
                return ok;
            }
            java.io.File dir = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_PICTURES), "YUEL");
            if (!dir.exists()) dir.mkdirs();
            java.io.File f = new java.io.File(dir, name + ".png");
            java.io.FileOutputStream o = new java.io.FileOutputStream(f);
            boolean ok = bm.compress(Bitmap.CompressFormat.PNG, 100, o);
            o.flush(); o.close();
            return ok;
        } catch (Exception e) { return false; }
    }
}
