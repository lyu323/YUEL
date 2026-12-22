package com.yuel.app.ui;

import com.yuel.app.R;

/** 图二图三裁剪出来的 8 枚功能图标（drawable-nodpi），按功能名取用。 */
public final class YuelIcons {
    private YuelIcons() {}
    public static int of(String name) {
        switch (name) {
            case "设置": return R.drawable.ic_feat_settings;
            case "钱包": case "收付款": return R.drawable.ic_feat_wallet;
            case "收藏": return R.drawable.ic_feat_favorite;
            case "相册": return R.drawable.ic_feat_album;
            case "卡包": return R.drawable.ic_feat_cards;
            case "表情": return R.drawable.ic_feat_emoji;
            case "扫一扫": return R.drawable.ic_feat_scan;
            case "搜索": return R.drawable.ic_feat_search;
            case "文件": return R.drawable.ic_feat_cards;
            case "会员中心": return R.drawable.ic_feat_favorite;
            case "个性装扮": return R.drawable.ic_feat_settings;
            case "账号安全中心": return R.drawable.ic_set_shield;
            case "创建群聊": case "创建频道": case "加好友/群":
                return R.drawable.ic_feat_search;
            default: return R.drawable.ic_feat_settings; // 3.6.0 杜绝 0 资源导致的空图标/崩溃
        }
    }
    public static final int[] ALL = {
        R.drawable.ic_feat_settings, R.drawable.ic_feat_wallet,
        R.drawable.ic_feat_favorite, R.drawable.ic_feat_album,
        R.drawable.ic_feat_cards, R.drawable.ic_feat_emoji,
        R.drawable.ic_feat_scan, R.drawable.ic_feat_search
    };
}
