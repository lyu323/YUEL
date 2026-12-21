package com.yuel.app.core;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.yuel.app.core.yec.YecRuntime;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelBt;
import com.yuel.app.net.YuelTransport;
import com.yuel.app.ui.UiKit;

/** YUEL 2.3.0 Application：两个核心系统 + 真实数据层 + 真实局域网传输串行启动。 */
public final class YuelApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try { YecStabilityGuard.install(); } catch (Throwable ignored) {}
        try { YecRuntime.init(this); } catch (Throwable ignored) {}
        try {
            YuelRepo repo = YuelRepo.get(this);
            UiKit.dark = "1".equals(repo.setting("night", "0"));
            AppCompatDelegate.setDefaultNightMode(UiKit.dark
                    ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        } catch (Throwable ignored) {}
        try { YuelTransport.get().start(this); } catch (Throwable ignored) {}
        try { YuelBt.get().start(this); } catch (Throwable ignored) {}
    }
}
