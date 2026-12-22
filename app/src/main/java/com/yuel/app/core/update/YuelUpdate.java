package com.yuel.app.core.update;

import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** YUEL 3.2.0 应用内检测更新 / 下载更新 / 引导安装。
 *  版本清单走仓库 version.json（GitHub 主源 + Gitee 备源），APK 走系统 DownloadManager 真实下载，
 *  不依赖任何第三方更新 SDK，也不改动发布签名。 */
public final class YuelUpdate {
    public static final int LOCAL_CODE = 24;
    public static final String LOCAL_NAME = "3.11.0";
    private static final String CHECK_MAIN =
            "https://raw.githubusercontent.com/lyu323/YUEL/main/version.json";
    private static final String CHECK_MIRROR =
            "https://cdn.jsdelivr.net/gh/lyu323/YUEL@main/version.json";
    private static final String CHECK_GITEE =
            "https://gitee.com/lyu23/yuegchat/raw/lyu/version.json";
    public static final String APK_URL =
            "https://raw.githubusercontent.com/lyu323/YUEL/main/YUEL.apk";
    private static final String MIME = "application/vnd.android.package-archive";

    private YuelUpdate() {}

    public static final class Info {
        public int code = 0;
        public String name = "", apk = "", changelog = "", time = "", source = "";
        public boolean newer() { return code > LOCAL_CODE; }
    }
    public interface Callback { void onResult(Info info, String error); }

    /** 异步检查：线程里 GET 版本清单，结果回主线程；主源失败自动切备源 */
    public static void check(final Context c, final Callback cb) {
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                Info best = null;
                String[] urls = {CHECK_MAIN, CHECK_MIRROR, CHECK_GITEE};
                for (int i = 0; i < urls.length; i++) {
                    try {
                        String text = get(urls[i]);
                        JSONObject j = new JSONObject(text);
                        Info in = new Info();
                        in.code = j.optInt("versionCode", 0);
                        in.name = j.optString("versionName", "");
                        in.apk = j.optString("apk", APK_URL);
                        in.changelog = j.optString("changelog", "");
                        in.time = j.optString("time", "");
                        in.source = i == 0 ? "GitHub 主源" : (i == 1 ? "jsDelivr 镜像" : "Gitee 备源");
                        if (in.code > 0 && (best == null || in.code > best.code)) best = in;
                    } catch (Throwable t) {
                        err = t.getClass().getSimpleName();
                    }
                    if (best != null) break;
                }
                final Info r = best;
                final String e = best == null ? (err == null ? "未取到版本清单" : err) : null;
                h.post(new Runnable() {
                    @Override public void run() { cb.onResult(r, e); }
                });
            }
        }, "yuel-update-check").start();
    }
    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000); c.setReadTimeout(8000);
        c.setRequestProperty("Accept", "application/json, text/plain, */*");
        c.setRequestProperty("User-Agent", "YUEL/" + LOCAL_NAME);
        try {
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP " + c.getResponseCode());
            InputStream in = c.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            in.close();
            return new String(o.toByteArray(), "UTF-8");
        } finally { c.disconnect(); }
    }

    /** 真实下载：系统 DownloadManager，通知栏可见进度，返回 downloadId */
    public static long download(Context c, Info info) {
        try {
            String name = "YUEL-" + (info == null || info.name.isEmpty() ? LOCAL_NAME : info.name) + ".apk";
            DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) return -1;
            DownloadManager.Request q = new DownloadManager.Request(
                    Uri.parse(info == null || info.apk.isEmpty() ? APK_URL : info.apk));
            q.setTitle("YUEL 更新");
            q.setDescription("正在下载 YUEL " + (info == null ? LOCAL_NAME : info.name) + " 安装包");
            q.setMimeType(MIME);
            q.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            q.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            q.setAllowedOverMetered(true);
            return dm.enqueue(q);
        } catch (Throwable t) { return -1; }
    }
    /** 下载进度：0..100，未开始或已结束返回 -1 由调用方判定 */
    public static int progress(Context c, long id) {
        if (id <= 0) return -1;
        try {
            DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
            DownloadManager.Query q = new DownloadManager.Query().setFilterById(id);
            Cursor cu = dm.query(q);
            try {
                if (cu == null || !cu.moveToFirst()) return -1;
                int st = cu.getInt(cu.getColumnIndex(DownloadManager.COLUMN_STATUS));
                long total = cu.getLong(cu.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                long done = cu.getLong(cu.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                if (st == DownloadManager.STATUS_SUCCESSFUL) return 100;
                if (st == DownloadManager.STATUS_FAILED) return -2;
                return total > 0 ? (int) (done * 100 / total) : 0;
            } finally { if (cu != null) cu.close(); }
        } catch (Throwable t) { return -1; }
    }
    /** 下载完成后调起系统安装界面；需用户在系统弹窗里允许本应用安装未知应用 */
    public static boolean install(Context c, long id) {
        try {
            DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
            Uri uri = dm == null ? null : dm.getUriForDownloadedFile(id);
            if (uri == null) return false;
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, MIME);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Throwable t) { return false; }
    }
    /** 注册下载完成广播，自动调起安装（页面销毁时需反注册） */
    public static BroadcastReceiver onComplete(final Context c, final Runnable onDone) {
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) {
                long id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (id > 0) install(c, id);
                if (onDone != null) onDone.run();
            }
        };
        try {
            if (Build.VERSION.SDK_INT >= 33)
                c.registerReceiver(r, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                        Context.RECEIVER_NOT_EXPORTED);
            else c.registerReceiver(r, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
        } catch (Throwable ignored) {}
        return r;
    }
    public static String localVersion(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName
                    + " (" + c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode + ")";
        } catch (PackageManager.NameNotFoundException e) { return LOCAL_NAME + " (" + LOCAL_CODE + ")"; }
    }
    public static String sources() { return CHECK_MAIN + "\n" + CHECK_MIRROR + "\n" + CHECK_GITEE; }
}
