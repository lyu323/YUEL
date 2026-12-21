package com.yuel.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.core.yec.Yec;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.core.yec.YecRuntime;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.core.yus.YuShield;
import com.yuel.app.core.yus.YuShieldPolicy;
import com.yuel.app.core.yus.YuShieldReport;

/** 安全中心：两个核心系统（YEC/1 与 YU盾）的自检与报告可视化。 */
public final class SecurityActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_security);
        YecLifecycleContract.onEnter(this);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout list = findViewById(R.id.report_list);
        Yec.Result res = Yec.selfTest(this);
        list.addView(UiKit.reportCard(this, "YUEL 安全中心",
                "YEC/1 自研加密系统 × YU盾\n" + YecRuntime.status()
                        + "\n自检结论：" + res.brief()
                        + "\n" + YecStabilityGuard.status()
                        + "\n" + com.yuel.app.net.YuelTransport.get().status()
                        + "\n数据源：SQLite 11 表 · 事件 " + com.yuel.app.data.YuelBus.get().events(),
                res.allPass() ? YuShieldPolicy.levelColor(YuShieldPolicy.LEVEL_SAFE)
                        : YuShieldPolicy.levelColor(YuShieldPolicy.LEVEL_NOTICE)));
        YuShieldReport r = YuShield.report(this);
        for (YuShieldReport.Item it : r.items()) {
            list.addView(UiKit.reportCard(this, it.title, it.detail,
                    YuShieldPolicy.levelColor(it.level)));
        }
        TextView v = UiKit.text(this, "YUEL 2.4.0 · " + Yec.SIGNATURE + " · " + YuShield.SIGNATURE,
                12, UiKit.SUB, false);
        v.setPadding(UiKit.dp(this, 6), UiKit.dp(this, 8), 0, UiKit.dp(this, 20));
        list.addView(v);
    }
}
