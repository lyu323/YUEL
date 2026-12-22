package com.yuel.app.ui;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.data.YuelStorage;
import com.yuel.app.net.YuelTransport;

/** 设置页（对应图4）：个人卡 + 分组设置卡 + 真实通知开关/存储用量 + 退出登录。
 *  所有入口继续接真实能力：安全中心、通用外观、链路诊断、文件页、图标切换等。 */
public final class SettingsActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        YecLifecycleContract.onEnter(this);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout list = findViewById(R.id.settings_list);
        YecStabilityGuard.guardUi(list, new Runnable() {
            @Override public void run() { build(list); }
        });
    }
    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable round(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dd(r));
        return d;
    }
    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = round(UiKit.surface(), 16);
        d.setStroke(Math.max(1, dd(1)), UiKit.line()); l.setBackground(d);
        l.setPadding(dd(14), dd(6), dd(14), dd(6));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dd(12); l.setLayoutParams(p); return l;
    }
    private void build(LinearLayout list) {
        list.removeAllViews();
        final YuelRepo r = YuelRepo.get(this);
        // 个人卡
        LinearLayout profile = card();
        profile.setPadding(dd(16), dd(16), dd(16), dd(16));
        LinearLayout prow = new LinearLayout(this); prow.setOrientation(LinearLayout.HORIZONTAL);
        prow.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout av = new FrameLayout(this);
        av.setBackground(round(0xFF2D7DFF, 999));
        av.setLayoutParams(new LinearLayout.LayoutParams(dd(56), dd(56)));
        TextView y = UiKit.text(this, "Y", 26, 0xFFFFFFFF, true); y.setGravity(Gravity.CENTER);
        av.addView(y, new FrameLayout.LayoutParams(-1, -1)); prow.addView(av);
        LinearLayout pm = new LinearLayout(this); pm.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mpp = new LinearLayout.LayoutParams(0, -2, 1f);
        mpp.leftMargin = dd(14); pm.setLayoutParams(mpp);
        pm.addView(UiKit.text(this, r.selfName(), 20, UiKit.text(), true));
        String net = YuelTransport.get().running()
                ? "在线 - WiFi · " + r.activePeers().size() + " 台在线对端" : "离线 · 链路未启动";
        pm.addView(UiKit.text(this, net, 13, UiKit.sub(), false));
        prow.addView(pm);
        prow.addView(UiKit.text(this, "›", 22, UiKit.sub(), false));
        prow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(SettingsActivity.this, "qqshow"); }
        });
        profile.addView(prow); list.addView(profile);

        LinearLayout card = card();
        add(card, "账号安全中心", R.drawable.ic_set_shield, new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, SecurityActivity.class));
            }
        }, true);
        notifyRow(card, r);
        add(card, "隐私", R.drawable.ic_set_lock, new View.OnClickListener() {
            @Override public void onClick(View v) { privacy(); }
        }, true);
        add(card, "通用", R.drawable.ic_set_gear, new View.OnClickListener() {
            @Override public void onClick(View v) { general(); }
        }, true);
        add(card, "辅助功能", R.drawable.ic_set_hand, new View.OnClickListener() {
            @Override public void onClick(View v) { auxiliary(); }
        }, true);
        storageRow(card);
        add(card, "关于YUEL", R.drawable.ic_set_info, new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, AboutActivity.class));
            }
        }, false);
        list.addView(card);
        // 退出登录：真实走生命周期清栈，本地数据完整保留
        TextView quit = UiKit.text(this, "退出登录", 17, 0xFFFFFFFF, true);
        quit.setBackground(round(0xFFFA5151, 14)); quit.setGravity(Gravity.CENTER);
        quit.setPadding(dd(14), dd(14), dd(14), dd(14));
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, -2);
        qp.topMargin = dd(8); qp.bottomMargin = dd(20); quit.setLayoutParams(qp);
        quit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { logout(); }
        });
        list.addView(quit);
    }
    /** 行工厂：保留透明主体图标与真实点击能力，箭头与细分隔线对齐参考图 */
    private void add(LinearLayout c, String name, int icon, View.OnClickListener l, boolean divider) {
        LinearLayout row = UiKit.iconRowIcon(this, icon, name, 26, l);
        row.setMinimumHeight(dd(56));
        row.setPadding(dd(4), dd(6), dd(4), dd(6));
        ((TextView) row.getChildAt(1)).setTextSize(16);
        c.addView(row);
        if (divider) c.addView(line());
    }
    private View line() {
        View v = new View(this); v.setBackgroundColor(UiKit.line());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dd(1)));
        p.leftMargin = dd(40); v.setLayoutParams(p); return v;
    }
    /** 消息通知：真实写设置表，开关同时控制收包通知 */
    private void notifyRow(LinearLayout c, final YuelRepo r) {
        LinearLayout row = UiKit.iconRowIcon(this, R.drawable.ic_set_bell, "消息通知", 26, null);
        row.setMinimumHeight(dd(56));
        row.setPadding(dd(4), dd(6), dd(4), dd(6));
        ((TextView) row.getChildAt(1)).setTextSize(16);
        row.removeViewAt(2); // 去掉箭头，换成开关
        final SwitchCompat sw = new SwitchCompat(this);
        boolean on = "1".equals(r.setting("notify", "1"));
        sw.setChecked(on);
        // 绿色开关：选中态品牌绿、未选中态描边灰
        try {
            int[][] states = {new int[]{android.R.attr.state_checked}, new int[0]};
            android.content.res.ColorStateList thumb = new android.content.res.ColorStateList(
                    states, new int[]{0xFF07C160, 0xFFE4E8F0});
            android.content.res.ColorStateList track = new android.content.res.ColorStateList(
                    states, new int[]{0x8807C160, 0x55C8CDD6});
            if (sw.getThumbDrawable() != null)
                androidx.core.graphics.drawable.DrawableCompat.setTintList(sw.getThumbDrawable(), thumb);
            if (sw.getTrackDrawable() != null)
                androidx.core.graphics.drawable.DrawableCompat.setTintList(sw.getTrackDrawable(), track);
        } catch (Throwable ignored) {}
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                r.setSetting("notify", checked ? "1" : "0");
                toast(checked ? "消息通知已开启" : "消息通知已关闭（消息仍正常落库）");
            }
        });
        row.addView(sw);
        c.addView(row); c.addView(line());
    }
    /** 存储空间：App 真实占用（私有目录递归求和）+ 5GB 软配额可视化，点击进文件页看明细 */
    private void storageRow(LinearLayout c) {
        long used = YuelStorage.appBytes(this);
        long files = YuelStorage.userBytes(YuelStorage.userFiles(this));
        LinearLayout row = UiKit.iconRowIcon(this, R.drawable.ic_set_cloud, "存储空间", 26,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(SettingsActivity.this, FilesActivity.class));
                    }
                });
        row.setMinimumHeight(dd(56));
        row.setPadding(dd(4), dd(6), dd(4), dd(6));
        ((TextView) row.getChildAt(1)).setTextSize(16);
        row.removeViewAt(2);
        LinearLayout right = new LinearLayout(this); right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        right.addView(UiKit.text(this, YuelStorage.fmt(used) + "/" + YuelStorage.fmt(YuelStorage.SOFT_QUOTA),
                12, UiKit.sub(), false));
        float ratio = YuelStorage.quotaRatio(used);
        LinearLayout track = new LinearLayout(this); track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(round(UiKit.surface2(), 999));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dd(64), dd(5));
        tp.topMargin = dd(4); track.setLayoutParams(tp);
        View fill = new View(this); fill.setBackground(round(0xFFFFB020, 999));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.02f, ratio)));
        track.addView(new View(this), new LinearLayout.LayoutParams(0, -1, Math.max(0f, 1f - ratio)));
        right.addView(track);
        row.addView(right);
        c.addView(row); c.addView(line());
        // 明细：App 内文件体积与数量，仍来自同一份真实口径
        TextView detail = UiKit.text(this, "YUEL 占用 " + YuelStorage.fmt(used)
                + " · App 文件 " + YuelStorage.userFiles(this).size() + " 个 / " + YuelStorage.fmt(files),
                11, UiKit.sub(), false);
        detail.setPadding(dd(40), 0, dd(4), dd(8)); c.addView(detail); c.addView(line());
    }
    private void privacy() {
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("隐私")
            .setMessage("YUEL 无云端与后端，聊天、账本、收藏、扫码记录全部留在本机 SQLite。\n"
                + "局域网消息使用随 APK 公开的协议级共享密钥做完整性/防篡改/防重放保护，"
                + "不是端到端私密加密；蓝牙需系统配对并授权 BLUETOOTH_CONNECT。")
            .setPositiveButton("查看安全中心", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    startActivity(new Intent(SettingsActivity.this, SecurityActivity.class));
                }
            }).setNegativeButton("关闭", null).show();
    }
    private void general() {
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("通用")
            .setItems(new String[]{"夜间模式（当前：" + (UiKit.dark ? "夜间" : "日间") + "）",
                    "切换 App 图标（当前：" + YuelIconSwitcher.label(this) + "）",
                    "恢复默认外观（主题 / 装扮 / 夜间 / 图标）"},
                new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) {
                            boolean to = !UiKit.dark;
                            YuelRepo.get(SettingsActivity.this).setSetting("night", to ? "1" : "0");
                            UiKit.dark = to;
                            AppCompatDelegate.setDefaultNightMode(to
                                    ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
                            YuelBus.get().post("night"); recreate();
                        } else if (w == 1) {
                            YuelIconSwitcher.use(SettingsActivity.this,
                                    !YuelIconSwitcher.isBlackGold(SettingsActivity.this));
                            toast("已切换为 " + YuelIconSwitcher.label(SettingsActivity.this) + "，桌面图标稍后刷新");
                            recreate();
                        } else {
                            // 3.9.0 升级后若觉得界面/颜色全变了，一键回到出厂外观（不碰聊天与账本数据）
                            YuelRepo r0 = YuelRepo.get(SettingsActivity.this);
                            for (String k : com.yuel.app.ui.YuelDress.SLOTS) r0.setSetting(k, "");
                            r0.setSetting("dress_active", "");
                            r0.setSetting("night", "0");
                            YuelDress.sync(SettingsActivity.this);
                            UiKit.dark = false;
                            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                            YuelIconSwitcher.use(SettingsActivity.this, false);
                            YuelBus.get().post("dress"); YuelBus.get().post("theme"); YuelBus.get().post("night");
                            toast("已恢复默认外观（聊天记录与账本不变）"); recreate();
                        }
                    }
                }).setNegativeButton("取消", null).show();
    }
    private void auxiliary() {
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("辅助功能")
            .setItems(new String[]{"链路诊断", "全局搜索", "扫码记录", "局域网状态"},
                new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) FeatureActivity.open(SettingsActivity.this, "diagnostics");
                        else if (w == 1) FeatureActivity.open(SettingsActivity.this, "search");
                        else if (w == 2) FeatureActivity.open(SettingsActivity.this, "scans");
                        else new androidx.appcompat.app.AlertDialog.Builder(SettingsActivity.this)
                            .setTitle("局域网状态（真实链路）")
                            .setMessage(YuelRepo.get(SettingsActivity.this).status())
                            .setPositiveButton("链路诊断", new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int x) {
                                    FeatureActivity.open(SettingsActivity.this, "diagnostics");
                                }
                            }).setNegativeButton("关闭", null).show();
                    }
                }).setNegativeButton("取消", null).show();
    }
    private void logout() {
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("退出登录")
            .setMessage("将清栈退出 YUEL，本地聊天记录、账本与收藏完整保留，下次打开自动恢复本机身份。")
            .setPositiveButton("退出登录", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    toast("已退出，本地数据保留"); YecLifecycleContract.exit(SettingsActivity.this);
                }
            }).setNegativeButton("取消", null).show();
    }
    private void toast(String s) { try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
