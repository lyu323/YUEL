package com.yuel.app.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.core.yec.Yec;
import com.yuel.app.core.yec.YecCrypto;
import com.yuel.app.core.yec.YecKeyVault;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.core.yec.YecProtocol;
import com.yuel.app.core.yec.YecRuntime;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.core.yus.YuShield;
import com.yuel.app.core.yus.YuShieldPolicy;
import com.yuel.app.core.yus.YuShieldReport;
import com.yuel.app.data.YuelRepo;

/** 安全中心：两个核心系统（YEC/1 自研加密系统与 YU盾）的自检、加密覆盖与链路修复可视化。
 *  3.1.0：逐卡异常隔离 + 整页 guardUi 兜底，任何自检异常都不会闪退回抽屉。 */
public final class SecurityActivity extends AppCompatActivity {
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_security);
        YecLifecycleContract.onEnter(this);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        list = findViewById(R.id.report_list);
        YecStabilityGuard.guardUi(list, new Runnable() {
            @Override public void run() { buildReport(); }
        });
    }

    private void safeCard(String title, String detail, int color) {
        try { list.addView(UiKit.reportCard(this, title, detail, color)); }
        catch (Throwable t) {
            TextView v = UiKit.text(this, title + "（该项渲染异常，已跳过）", 12, UiKit.sub(), false);
            list.addView(v);
        }
    }
    private TextView section(String s) {
        TextView v = UiKit.text(this, s, 13, UiKit.brand(), true);
        v.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 12), 0, UiKit.dp(this, 4));
        return v;
    }
    private void buildReport() {
        final YuelRepo r = YuelRepo.get(this);
        Yec.Result res;
        String selfErr = "";
        try { res = Yec.selfTest(this); }
        catch (Throwable t) { res = null; selfErr = t.getClass().getSimpleName() + ": " + t.getMessage(); }
        int safe = YuShieldPolicy.levelColor(YuShieldPolicy.LEVEL_SAFE);
        int notice = YuShieldPolicy.levelColor(YuShieldPolicy.LEVEL_NOTICE);
        final String brief = res == null ? "自检异常，已隔离展示（" + selfErr + "）" : res.brief();
        final int color = res != null && res.allPass() ? safe : notice;

        safeCard("YUEL 安全中心",
                "YEC/1 自研加密系统 × YU盾\n" + YecRuntime.status()
                        + "\n自检结论：" + brief
                        + "\n" + YecStabilityGuard.status()
                        + "\n" + com.yuel.app.net.YuelTransport.get().status()
                        + "\n数据源：SQLite 11 表 · 事件 " + com.yuel.app.data.YuelBus.get().events(),
                color);

        // 3.1.0 加密覆盖：把「用上加密」做成可核对的真实计数，而不是一句口号
        try {
            safeCard("加密覆盖守护",
                    YecCrypto.coverage()
                            + "\n" + YecKeyVault.status(this)
                            + "\n消息本体：AES-256-GCM（msg 域）+ 单调序号 + 按对端纪元防重放"
                            + "\n媒体帧：AES-256-GCM（voip 域）逐帧加密，语音/视频/共享屏幕同密钥派生"
                            + "\n控制包：hello / ack / resync / purse / call 全部 HMAC-SHA256 防篡改"
                            + "\n安装纪元隔离防重放窗口，对端重装或清数据后不会永久拒收", safe);
        } catch (Throwable ignored) {}

        // 一键重连与补发：链路异常时用户可自己修复，不必退出重进
        TextView fix = UiKit.text(this, "一键重连 · 立即补发待送达包", 14, UiKit.brand(), true);
        fix.setGravity(Gravity.CENTER);
        fix.setBackground(UiKit.round(0xFFEAF2FF, 999));
        fix.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12));
        fix.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    r.wakeLink();
                    int n = r.retryUndelivered();
                    android.widget.Toast.makeText(SecurityActivity.this,
                            "已宣告上线并补发 " + n + " 个待送达包", android.widget.Toast.LENGTH_SHORT).show();
                    list.removeAllViews(); buildReport();
                } catch (Throwable ignored) {}
            }
        });
        list.addView(fix);

        try {
            list.addView(section("YEC/1 自研加密系统 · 自检结论"));
            YuShieldReport report = YuShield.report(this);
            for (YuShieldReport.Item it : report.items())
                safeCard(it.title, it.detail, YuShieldPolicy.levelColor(it.level));
        } catch (Throwable t) {
            safeCard("YU盾 报告", "报告生成异常，已隔离：" + t.getClass().getSimpleName()
                    + " · " + t.getMessage(), notice);
        }
        TextView v = UiKit.text(this, "YUEL 3.16.0 · " + Yec.SIGNATURE + " · " + YuShield.SIGNATURE
                        + " · 纪元 " + YecKeyVault.epoch(this) + " · 协议签名 "
                        + (YecProtocol.selfTest() ? "就绪" : "异常"),
                12, UiKit.SUB, false);
        v.setPadding(UiKit.dp(this, 6), UiKit.dp(this, 8), 0, UiKit.dp(this, 20));
        list.addView(v);
    }
}
