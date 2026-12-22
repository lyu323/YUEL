package com.yuel.app.net;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.yuel.app.ui.CallActivity;

/** 3.3.0 来电通知动作：接听/拒绝走广播，不需要后台启动 Activity（Android 10+ 后台启动限制）。 */
public final class YuelCallActionReceiver extends BroadcastReceiver {
    public static final String A_ACCEPT = "com.yuel.app.action.CALL_ACCEPT";
    public static final String A_REJECT = "com.yuel.app.action.CALL_REJECT";
    public static final String EXTRA_CALL = "call";
    public static final String EXTRA_KIND = "kind";

    @Override public void onReceive(Context c, Intent i) {
        if (c == null || i == null) return;
        try {
            YuelCall.get().attach(c.getApplicationContext());
            String a = i.getAction();
            String call = i.getStringExtra(EXTRA_CALL);
            if (A_ACCEPT.equals(a)) {
                // 只接受仍然处于「响铃」状态的那通电话，避免过期通知误接
                if ("incoming".equals(YuelCall.get().state())
                        && (call == null || call.isEmpty() || call.equals(YuelCall.get().callId()))) {
                    YuelNotify.stopRing(c);
                    YuelNotify.clearCall(c);
                    YuelCall.get().accept();
                    Intent open = new Intent(c, CallActivity.class);
                    open.putExtra("mode", "incoming"); open.putExtra("kind", YuelCall.get().kind());
                    open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    try { c.startActivity(open); } catch (Throwable ignored) {}
                }
            } else if (A_REJECT.equals(a)) {
                YuelNotify.stopRing(c);
                YuelNotify.clearCall(c);
                if ("incoming".equals(YuelCall.get().state())) YuelCall.get().reject();
            }
        } catch (Throwable ignored) {}
    }
}
