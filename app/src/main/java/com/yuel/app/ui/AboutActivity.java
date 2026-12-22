package com.yuel.app.ui;

import android.content.BroadcastReceiver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.core.update.YuelUpdate;
import com.yuel.app.core.yec.Yec;
import com.yuel.app.core.yec.YecKeyVault;
import com.yuel.app.core.yec.YecRuntime;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.core.yus.YuShield;

/** 关于 YUEL：真实版本/签名/双系统状态 + 应用内检测更新、下载更新与引导安装。 */
public final class AboutActivity extends AppCompatActivity {
    private TextView statusText, progressText;
    private final Handler h = new Handler(Looper.getMainLooper());
    private long downloadId = 0;
    private boolean downloading = false;
    private BroadcastReceiver completeReceiver;
    private YuelUpdate.Info latest;

    private static final String CHANGELOG =
            "3.2.0\n· 新增关于界面、应用内检测更新与下载安装\n"
          + "· 修复新装/清数据后数据库缺列导致 YEC 自检与 YU盾 报告双双异常\n"
          + "· 修复充值弹窗看不到金额输入框、无法确认充值\n"
          + "· 本地账本不允许透支，余额不足引导先充值\n\n"
          + "3.1.0\n· 安装纪元隔离防重放窗口 + resync 重封装自愈\n"
          + "· 通话媒体逐帧 AES-256-GCM、控制包 HMAC-SHA256\n"
          + "· 充值回主页、抽屉直达安全中心、未送达可点按重试";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.bg());
        root.addView(toolbar());
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 26));
        box.addView(versionCard());
        box.addView(updateCard());
        box.addView(changelogCard());
        box.addView(sourceCard());
        android.widget.ScrollView sv = new android.widget.ScrollView(this); sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        completeReceiver = YuelUpdate.onComplete(this, new Runnable() {
            @Override public void run() {
                downloading = false;
                if (progressText != null) progressText.setText("下载完成，已调起系统安装界面");
            }
        });
        checkUpdate();
    }

    private View toolbar() {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.HORIZONTAL); t.setGravity(Gravity.CENTER_VERTICAL);
        t.setBackgroundColor(UiKit.surface());
        t.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 12), UiKit.dp(this, 16), UiKit.dp(this, 12));
        TextView back = UiKit.text(this, "‹", 30, UiKit.text(), false);
        back.setPadding(0, 0, UiKit.dp(this, 14), 0);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        t.addView(back);
        t.addView(UiKit.text(this, "关于 YUEL", 20, UiKit.text(), true));
        return t;
    }
    private LinearLayout versionCard() {
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "YUEL", 22, UiKit.text(), true));
        c.addView(UiKit.text(this, "当前版本 " + YuelUpdate.localVersion(this)
                + " · 包名 com.yuel.yuel", 13, UiKit.sub(), false));
        c.addView(UiKit.text(this, "签名 B8:38:B9:B3:63:95:C4:D3:98:67:57:C9\n"
                + "固定发布签名，可直接覆盖升级", 12, UiKit.sub(), false));
        c.addView(UiKit.text(this, YecRuntime.status(), 12, UiKit.sub(), false));
        c.addView(UiKit.text(this, Yec.SIGNATURE + " · " + YuShield.SIGNATURE
                + " · 纪元 " + YecKeyVault.epoch(this), 12, UiKit.sub(), false));
        c.addView(UiKit.text(this, YecStabilityGuard.status(), 11, UiKit.sub(), false));
        return c;
    }
    private LinearLayout updateCard() {
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "检测更新", 17, UiKit.text(), true));
        statusText = UiKit.text(this, "正在检查新版本…", 13, UiKit.sub(), false);
        c.addView(statusText);
        progressText = UiKit.text(this, "", 12, UiKit.sub(), false);
        c.addView(progressText);
        TextView btn = UiKit.button(this, "检查更新", UiKit.brand());
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkUpdate(); }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = UiKit.dp(this, 10); btn.setLayoutParams(p);
        c.addView(btn);
        return c;
    }
    private LinearLayout changelogCard() {
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "更新日志", 17, UiKit.text(), true));
        c.addView(UiKit.text(this, CHANGELOG, 13, UiKit.sub(), false));
        return c;
    }
    private LinearLayout sourceCard() {
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "更新源", 17, UiKit.text(), true));
        c.addView(UiKit.text(this, "版本清单：GitHub 主源 / Gitee 备源（自动切换）\n"
                + "安装包：系统下载管理器下载，完成后调起安装\n"
                + YuelUpdate.sources(), 12, UiKit.sub(), false));
        return c;
    }

    private void checkUpdate() {
        statusText.setText("正在检查新版本…");
        YuelUpdate.check(this, new YuelUpdate.Callback() {
            @Override public void onResult(final YuelUpdate.Info info, String error) {
                if (error != null) {
                    statusText.setText("检查失败：" + error + "（请检查网络后重试）");
                    return;
                }
                latest = info;
                if (!info.newer()) {
                    statusText.setText("已是最新版本 " + info.name + "（" + info.code + "）· " + info.source);
                    return;
                }
                statusText.setText("发现新版本 " + info.name + "（" + info.code + "）· " + info.source);
                new androidx.appcompat.app.AlertDialog.Builder(AboutActivity.this)
                        .setTitle("发现新版本 " + info.name)
                        .setMessage((info.time.isEmpty() ? "" : "发布时间：" + info.time + "\n\n")
                                + (info.changelog.isEmpty() ? "有新版本可用，是否下载更新？" : info.changelog))
                        .setPositiveButton("下载更新", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int w) { startDownload(); }
                        }).setNegativeButton("稍后", null).show();
            }
        });
    }
    private void startDownload() {
        if (downloading) { toast("正在下载中，请稍候"); return; }
        downloadId = YuelUpdate.download(this, latest);
        if (downloadId < 0) { toast("下载启动失败，请检查网络或存储空间"); return; }
        downloading = true;
        progressText.setText("下载中 0%");
        h.post(progressTick);
    }
    private final Runnable progressTick = new Runnable() {
        @Override public void run() {
            if (!downloading) return;
            int p = YuelUpdate.progress(AboutActivity.this, downloadId);
            if (p >= 0 && p <= 100) progressText.setText("下载中 " + p + "%");
            if (p == 100) {
                progressText.setText("下载完成，正在调起安装…");
                downloading = false;
                YuelUpdate.install(AboutActivity.this, downloadId);
                return;
            }
            if (p == -2) { progressText.setText("下载失败，请重试"); downloading = false; return; }
            h.postDelayed(this, 700L);
        }
    };
    private void toast(String s) {
        try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); }
        catch (Throwable ignored) {}
    }
    @Override protected void onDestroy() {
        h.removeCallbacks(progressTick); downloading = false;
        try { if (completeReceiver != null) unregisterReceiver(completeReceiver); }
        catch (Throwable ignored) {}
        super.onDestroy();
    }
}
