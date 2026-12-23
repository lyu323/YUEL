package com.yuel.app.core.yec;

import android.os.Handler;
import android.os.Looper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

/** 稳定性护栏 V2：主线程守卫升级为「后台线程异常不拖垮进程」+ 文本限长 + 诊断限频。
 *  vivo / OriginOS 等 ROM 上相机、蓝牙、ZXing 解码线程偶发 RuntimeException，
 *  默认处理器会直接杀进程；V2 对非主线程异常只记录并让该线程安全退出。 */
public final class YecStabilityGuard {
    public static final String SIGNATURE = "yec-stability-v3/1.0.0";
    public static final int MAX_TEXT = 600, MAX_DIAG_MS = 2000;
    private static final YecStabilityGuard I = new YecStabilityGuard();
    public static YecStabilityGuard get() { return I; }
    private volatile long clips = 0, lastDiag = 0;
    private volatile long backgroundSaved = 0, mainDelegated = 0, uiFallback = 0, uiRuns = 0;
    private volatile long bitmapsClipped = 0;
    private volatile boolean installed = false;
    private YecStabilityGuard() {}

    public static void install() {
        if (I.installed) return;
        try {
            final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override public void uncaughtException(Thread t, Throwable e) {
                    try { android.util.Log.e("YUEL", "guard[" + t.getName() + "]: " + e, e); }
                    catch (Throwable ignored) {}
                    boolean main = Looper.getMainLooper() != null
                            && Thread.currentThread() == Looper.getMainLooper().getThread();
                    if (!main) {
                        // 后台线程异常：线程自然结束，进程存活，避免整 App 闪退
                        I.backgroundSaved++;
                        return;
                    }
                    I.mainDelegated++;
                    if (old != null) old.uncaughtException(t, e);
                }
            });
            I.installed = true;
        } catch (Throwable ignored) {}
    }

    public static String limitText(String s) {
        if (s == null) return "";
        if (s.length() <= MAX_TEXT) return s;
        I.clips++;
        return s.substring(0, MAX_TEXT) + "…（已限长）";
    }
    public static boolean allowDiag() {
        long now = System.currentTimeMillis();
        if (now - I.lastDiag < MAX_DIAG_MS) return false;
        I.lastDiag = now; return true;
    }
    public static void postMain(Runnable r) {
        try { new Handler(Looper.getMainLooper()).post(r); } catch (Throwable ignored) {}
    }
    /** 安全位图解码：按目标尺寸降采样 + 全异常兜底，杜绝相册/聊天气泡大图 OOM 杀进程 */
    public static Bitmap guardBitmap(String path, int maxPx) {
        if (path == null || path.isEmpty()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int sample = 1, side = Math.max(o.outWidth, o.outHeight);
            while (side / sample > maxPx) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            // 3.16.0 RGB_565 会让肤色/渐变出现色带与色彩失真（画面「糊」的观感来源之一）；
            // 只有确实超过上限时才按 inSampleSize 降采样，正常尺寸用 ARGB_8888 原样解码。
            d.inSampleSize = sample; d.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bm = BitmapFactory.decodeFile(path, d);
            if (bm == null) return null;
            if (Math.max(bm.getWidth(), bm.getHeight()) > maxPx) {
                I.bitmapsClipped++;
                float k = maxPx / (float) Math.max(bm.getWidth(), bm.getHeight());
                Bitmap sc = Bitmap.createScaledBitmap(bm,
                        Math.max(1, (int) (bm.getWidth() * k)), Math.max(1, (int) (bm.getHeight() * k)), true);
                if (sc != bm) { bm.recycle(); bm = sc; }
            }
            return bm;
        } catch (Throwable t) {
            I.bitmapsClipped++;
            try { android.util.Log.e("YUEL", "guardBitmap: " + t); } catch (Throwable ignored) {}
            return null;
        }
    }
    /** 3.14.0 通话远端画面帧：按 1280px 上限降采样解码 + 全异常兜底 */
    public static Bitmap guardFrame(byte[] data, int off, int maxPx) {
        if (data == null || off < 0 || off >= data.length) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, off, data.length - off, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int sample = 1, side = Math.max(o.outWidth, o.outHeight);
            while (side / sample > maxPx) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            // 3.16.0 RGB_565 会让肤色/渐变出现色带与色彩失真（画面「糊」的观感来源之一）；
            // 只有确实超过上限时才按 inSampleSize 降采样，正常尺寸用 ARGB_8888 原样解码。
            d.inSampleSize = sample; d.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeByteArray(data, off, data.length - off, d);
        } catch (Throwable t) {
            I.bitmapsClipped++;
            return null;
        }
    }
    public static long bitmapsClipped() { return I.bitmapsClipped; }

    /** UI 渲染兜底：单个页面的重绘异常不允许冒泡成 App 崩溃（X100 类闪退高发点） */
    public static void guardUi(android.view.View host, Runnable r) {
        I.uiRuns++;
        try { r.run(); }
        catch (Throwable t) {
            I.uiFallback++;
            try { android.util.Log.e("YUEL", "guardUi[" + (host == null ? "?" : host.getClass().getSimpleName())
                    + "]: " + t, t); } catch (Throwable ignored) {}
        }
    }
    public static long uiRuns() { return I.uiRuns; }
    public static long uiFallback() { return I.uiFallback; }
    public static long backgroundSaved() { return I.backgroundSaved; }
    public static long mainDelegated() { return I.mainDelegated; }
    public static boolean selfTest() {
        String s = limitText(new String(new char[900]).replace('\0', 'x'));
        return SIGNATURE.startsWith("yec-stability-v3") && MAX_TEXT == 600 && s.length() < 700
                && I.installed && uiRuns() >= 0 && uiFallback() >= 0 && bitmapsClipped() >= 0
                && YecMetrics.selfTest() && guardFrame(new byte[]{1}, 0, 100) == null;
    }
    public static String status() {
        return SIGNATURE + " · 文本上限 " + MAX_TEXT + " 字 · 诊断 ≥" + MAX_DIAG_MS
                + "ms · 主线程守卫 " + (I.installed ? "已安装" : "未安装")
                + " · 后台异常拦截 " + I.backgroundSaved + " 次"
                + " · UI 安全执行 " + I.uiRuns + "/" + I.uiFallback + " 次"
                + " · 位图兜底 " + I.bitmapsClipped + " 次 · 折叠 " + I.clips + " 次";
    }
}
