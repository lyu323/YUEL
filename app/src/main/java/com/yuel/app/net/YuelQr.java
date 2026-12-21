package com.yuel.app.net;

import android.graphics.Bitmap;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.Hashtable;

/** 真实二维码：ZXing core 生成名片/收款码，并从图片解析（扫一扫）。 */
public final class YuelQr {
    private YuelQr() {}

    public static Bitmap encode(String content, int size) {
        try {
            Hashtable<EncodeHintType, Object> hints = new Hashtable<>();
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix m = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints);
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            for (int x = 0; x < size; x++)
                for (int y = 0; y < size; y++)
                    b.setPixel(x, y, m.get(x, y) ? 0xFF10141C : 0xFFFFFFFF);
            return b;
        } catch (WriterException e) { return null; }
    }

    /** 缩放后重试解码，提升相册截图/小图二维码识别率 */
    public static String decodeSmart(Bitmap bmp) {
        if (bmp == null) return null;
        String r = decode(bmp);
        if (r != null) return r;
        for (float f : new float[]{2f, 0.5f, 1.5f}) {
            Bitmap s = Bitmap.createScaledBitmap(bmp,
                    Math.max(64, (int) (bmp.getWidth() * f)), Math.max(64, (int) (bmp.getHeight() * f)), true);
            r = decode(s);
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
            return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(src))).getText();
        } catch (Exception e) { return null; }
    }
}
