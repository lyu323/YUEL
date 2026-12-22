package com.yuel.app.core;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.yuel.app.core.yec.YecRuntime;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelBt;
import com.yuel.app.net.YuelService;
import com.yuel.app.net.YuelTransport;
import com.yuel.app.ui.UiKit;
import com.yuel.app.ui.YuelDress;

/** YUEL 2.9.1 Application：两个核心系统 + 真实数据层 + 真实局域网传输串行启动。 */
public final class YuelApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try { YecStabilityGuard.install(); } catch (Throwable ignored) {}
        // 夜间语义色必须在首个 Activity 创建前定好，其余重活全部移到后台，降低 OriginOS 冷启动 ANR/被杀概率
        try {
            YuelRepo repo = YuelRepo.get(this);
            UiKit.dark = "1".equals(repo.setting("night", "0"));
            YuelDress.sync(this);
            AppCompatDelegate.setDefaultNightMode(UiKit.dark
                    ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        } catch (Throwable ignored) {}
        final android.content.Context app = getApplicationContext();
        Thread boot = new Thread(new Runnable() {
            @Override public void run() {
                try { YecRuntime.init(app); } catch (Throwable ignored) {}
                try { YuelTransport.get().start(app); } catch (Throwable ignored) {}
                try { YuelBt.get().start(app); } catch (Throwable ignored) {}
            }
        }, "yuel-boot");
        boot.setDaemon(true); boot.setPriority(Thread.NORM_PRIORITY - 1);
        boot.start();
        // 前台服务保证后台/被滑掉后监听与补发仍在；启动受限时上面的守护线程继续兜底
        try { YuelService.ensure(app); } catch (Throwable ignored) {}
    }
}
