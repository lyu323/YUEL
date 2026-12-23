package com.yuel.app.net;

/** 3.15.0 实时画面画质档位：共享屏幕与视频通话共用，按真实链路指标自适应升降。
 *  旧实现把画面写死成 480 宽 / JPEG 40 / 11fps，且超限一刀切降到 360/q35，
 *  结果就是「模糊 + 卡顿 + 画质低」；这里把分辨率、质量、帧间隔统一收口。 */
public final class YuelVideoProfile {
    public static final String SIG = "yuel-video-profile-v1/3.15.0";
    private static final int[][] LEVELS = {
        {480, 50, 66},   // 0 流畅：弱网优先不卡
        {720, 68, 55},   // 1 均衡（默认）
        {960, 82, 45}    // 2 高清：链路好时
    };
    private static volatile int level = 1;
    private static volatile long lastChange = 0;
    private YuelVideoProfile() {}

    public static int level() { return level; }
    public static String name() { return new String[]{"流畅", "均衡", "高清"}[level]; }
    public static int targetWidth() { return LEVELS[level][0]; }
    public static int jpegQuality() { return LEVELS[level][1]; }
    /** 画面帧最小间隔 ms；音频帧不受此限 */
    public static int frameIntervalMs() { return LEVELS[level][2]; }
    /** 单帧字节上限：留足 TCP 200000 帧上限的余量 */
    public static int maxFrameBytes() { return 170000; }
    public static String desc() {
        return name() + " " + targetWidth() + "px/q" + jpegQuality()
                + "/" + (1000 / frameIntervalMs()) + "fps";
    }
    /** 依据 TCP 媒体失败率、解码失败与超限丢弃，限频升降档（3s 冷却） */
    public static void adapt(int mediaQuality, long tcpOk, long tcpFail, long decodeFail, long frameDrop) {
        long now = System.currentTimeMillis();
        if (now - lastChange < 3000L) return;
        long total = tcpOk + tcpFail;
        double failRate = total == 0 ? 0 : tcpFail / (double) total;
        int next = level;
        if (mediaQuality == 2 || failRate > 0.15 || decodeFail + frameDrop > 80) next = Math.max(0, level - 1);
        else if (mediaQuality == 0 && failRate < 0.03 && decodeFail + frameDrop < 8) next = Math.min(2, level + 1);
        if (next != level) { level = next; lastChange = now; }
    }
    public static void reset() { level = 1; lastChange = 0; }
    public static boolean selfTest() {
        int l = level();
        return LEVELS.length == 3 && targetWidth() >= 480 && jpegQuality() > 40
                && frameIntervalMs() < 90 && maxFrameBytes() > 150000
                && desc().contains("px/q") && l >= 0 && l <= 2;
    }
}
