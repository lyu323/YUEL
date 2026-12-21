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
        h.put(DecodeHintType.POSSIBLE_FORMATS, EnumSet.of(BarcodeFormat.QR_CODE));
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
