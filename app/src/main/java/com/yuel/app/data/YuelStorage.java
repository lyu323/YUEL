package com.yuel.app.data;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** YUEL 2.8.0 · App 作用域存储中枢。
 *  只索引/统计本 App 私有目录里的文件（TCP 接收目录、App 内图片目录、数据库与缓存），
 *  不再读手机全局存储 StatFs 与 MediaStore 全量媒体；设置页/文件页/相册页共用同一份真实口径。 */
public final class YuelStorage {
    /** 进度条软配额（仅用于可视化，不是系统限制） */
    public static final long SOFT_QUOTA = 5L * 1024 * 1024 * 1024;
    public static final int IMG = 0, VID = 1, DOC = 2, AUD = 3, ZIP = 4, OTHER = 5;

    public static final class Item {
        public final String name, path, group;
        public final long size, ts;
        public final int kind;
        public Item(String name, String path, String group, long size, long ts, int kind) {
            this.name = name; this.path = path; this.group = group;
            this.size = size; this.ts = ts; this.kind = kind;
        }
    }
    private YuelStorage() {}

    /** 用户可见的 App 文件：files/yuel_files（局域网接收）+ files/yuel_images（App 内图片） */
    public static List<Item> userFiles(Context c) {
        List<Item> out = new ArrayList<>();
        File root = c.getFilesDir();
        scan(new File(root, "yuel_files"), "局域网接收", out);
        scan(new File(root, "yuel_images"), "App 内图片", out);
        scan(new File(root, "yuel_media"), "聊天媒体", out);
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) { return Long.compare(b.ts, a.ts); }
        });
        return out;
    }
    private static void scan(File dir, String group, List<Item> out) {
        try {
            File[] fs = dir.listFiles();
            if (fs == null) return;
            for (File f : fs) {
                if (!f.isFile()) continue;
                out.add(new Item(f.getName(), f.getAbsolutePath(), group,
                        f.length(), f.lastModified(), kindOf(f.getName())));
            }
        } catch (Throwable ignored) { /* 目录不可读时 fail-closed 返回空 */ }
    }
    /** 按目录分组的真实计数（相册分组卡用，不读 MediaStore） */
    public static List<String> groups(List<Item> items) {
        List<String> g = new ArrayList<>();
        for (Item it : items) if (!g.contains(it.group)) g.add(it.group);
        return g;
    }
    public static List<Item> byGroup(List<Item> items, String group) {
        List<Item> out = new ArrayList<>();
        for (Item it : items) if (group == null || group.equals(it.group)) out.add(it);
        return out;
    }
    /** App 真实占用空间：私有 files/（含 databases）+ cache/ + shared_prefs/ 递归求和 */
    public static long appBytes(Context c) {
        long n = 0;
        try {
            n += tree(c.getFilesDir());
            n += tree(c.getCacheDir());
            n += tree(new File(c.getApplicationInfo().dataDir, "shared_prefs"));
        } catch (Throwable ignored) {}
        return n;
    }
    private static long tree(File d) {
        long n = 0;
        try {
            File[] fs = d.listFiles();
            if (fs == null) return n;
            for (File f : fs) n += f.isDirectory() ? tree(f) : f.length();
        } catch (Throwable ignored) {}
        return n;
    }
    public static long userBytes(List<Item> items) {
        long n = 0; for (Item it : items) n += it.size; return n;
    }
    /** 相对 5GB 软配额的占用比，恒在 [0,1] */
    public static float quotaRatio(long bytes) {
        return Math.max(0f, Math.min(1f, bytes / (float) SOFT_QUOTA));
    }
    public static String fmt(long n) {
        if (n >= 1024L * 1024 * 1024) return String.format(Locale.CHINA, "%.1fGB", n / (1024f * 1024 * 1024));
        if (n >= 1024L * 1024) return String.format(Locale.CHINA, "%.1fMB", n / (1024f * 1024));
        if (n >= 1024L) return String.format(Locale.CHINA, "%.1fKB", n / 1024f);
        return n + "B";
    }
    public static String kindName(int k) {
        return k == IMG ? "图片" : k == VID ? "视频" : k == DOC ? "文档"
                : k == AUD ? "音频" : k == ZIP ? "压缩包" : "其他";
    }
    public static int kindOf(String n) {
        String s = n.toLowerCase(Locale.ROOT);
        if (s.matches(".*\\.(jpg|jpeg|png|gif|webp|bmp|heic)")) return IMG;
        if (s.matches(".*\\.(mp4|avi|mkv|mov|3gp|webm)")) return VID;
        if (s.matches(".*\\.(mp3|wav|m4a|aac|flac|ogg)")) return AUD;
        if (s.matches(".*\\.(zip|rar|7z|tar|gz)")) return ZIP;
        if (s.matches(".*\\.(pdf|doc|docx|txt|xls|xlsx|ppt|pptx|md|json|xml|csv)")) return DOC;
        return OTHER;
    }
    /** 供 YEC 自检：目录可达、分类互斥、比率有界、配额常量正确 */
    public static boolean selfTest(Context c) {
        try {
            File root = c.getFilesDir();
            if (root == null || !root.isDirectory()) return false;
            boolean map = kindOf("a.JPG") == IMG && kindOf("b.mp4") == VID
                    && kindOf("c.pdf") == DOC && kindOf("d.mp3") == AUD
                    && kindOf("e.zip") == ZIP && kindOf("f.bin") == OTHER;
            long b = appBytes(c);
            List<Item> l = userFiles(c);
            return SOFT_QUOTA == 5L * 1024 * 1024 * 1024 && map
                    && b >= 0 && userBytes(l) <= b + 1024L * 1024 * 1024
                    && quotaRatio(-1) == 0f && quotaRatio(Long.MAX_VALUE) == 1f
                    && fmt(1024L * 1024).contains("MB");
        } catch (Throwable t) { return false; }
    }
    public static String status(Context c) {
        List<Item> l = userFiles(c);
        return "App 占用 " + fmt(appBytes(c)) + " · 文件 " + l.size() + " 个 · "
                + fmt(userBytes(l)) + " · 软配额 " + fmt(SOFT_QUOTA);
    }
}
