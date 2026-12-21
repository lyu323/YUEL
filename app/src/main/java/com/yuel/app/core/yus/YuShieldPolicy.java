package com.yuel.app.core.yus;

/** YU盾 风险策略：等级 → 语义色 / 名称 / 权重。UI 语义色由此与 YEC 联动。 */
public final class YuShieldPolicy {
    public static final int LEVEL_SAFE = 0, LEVEL_NOTICE = 1, LEVEL_HIGH = 2;
    private YuShieldPolicy() {}

    public static int levelColor(int level) {
        switch (level) {
            case LEVEL_HIGH: return 0xFFFA5151;
            case LEVEL_NOTICE: return 0xFFFFB020;
            default: return 0xFF07C160;
        }
    }
    public static String levelName(int level) {
        switch (level) {
            case LEVEL_HIGH: return "高危";
            case LEVEL_NOTICE: return "注意";
            default: return "安全";
        }
    }
    public static int levelWeight(int level) { return level == LEVEL_HIGH ? 30 : level == LEVEL_NOTICE ? 10 : 1; }
    public static boolean selfTest() {
        return levelColor(LEVEL_HIGH) == 0xFFFA5151 && levelColor(LEVEL_SAFE) == 0xFF07C160
                && levelName(LEVEL_NOTICE).equals("注意") && levelWeight(LEVEL_HIGH) == 30;
    }
    public static String status() { return "YuShieldPolicy/1.0.0 · 安全/注意/高危 三级语义色"; }
}
