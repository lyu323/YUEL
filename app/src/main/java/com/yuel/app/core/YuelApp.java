package com.yuel.app.core;

import android.app.Application;

import com.yuel.app.core.yec.YecRuntime;
import com.yuel.app.core.yec.YecStabilityGuard;

/** YUEL Application：只启动两个核心系统，串行、轻量、不开后台线程。 */
public final class YuelApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try { YecStabilityGuard.install(); } catch (Throwable ignored) {}
        try { YecRuntime.init(this); } catch (Throwable ignored) {}
    }
}
