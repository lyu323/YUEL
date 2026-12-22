package com.yuel.app.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelCall;
import com.yuel.app.net.YuelNotify;

/** YUEL 3.0.0 通话页：语音 / 视频 / 共享屏幕，真实 UDP 媒体帧与系统采集权限。 */
public final class CallActivity extends AppCompatActivity implements YuelCall.Listener {
    private static final int REQ_PERM = 91, REQ_SCREEN = 96;
    private TextView title, status, timer, muteBtn, speakerBtn, cameraBtn, shareBtn;
    private ImageView remote;
    private TextureView local;
    private LinearLayout controls;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean speaker = false, outgoing = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        YuelNotify.clearCall(this);
        YuelCall.get().setListener(this);
        String mode = getIntent().getStringExtra("mode");
        outgoing = !"incoming".equals(mode);
        String kind = getIntent().getStringExtra("kind");
        if (kind == null) kind = YuelCall.K_VOICE;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF142238, 0xFF1C3358, 0xFF0E1728});
        root.setBackground(bg);
        root.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 30), UiKit.dp(this, 20), UiKit.dp(this, 28));

        title = UiKit.text(this, kindLabel(kind), 22, 0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER); root.addView(title);
        TextView peer = UiKit.text(this, outgoing ? "正在呼叫 " + YuelCall.get().peerNameSafe()
                : YuelCall.get().peerName() + " 邀请你" + kindLabel(kind), 14, 0xFFB9C9E8, false);
        peer.setGravity(Gravity.CENTER); root.addView(peer);
        timer = UiKit.text(this, "", 13, 0xFF9FB4D8, false);
        timer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = UiKit.dp(this, 6); timer.setLayoutParams(tp); root.addView(timer);

        // 远端画面：视频/共享屏幕时填充满；语音通话时隐藏
        remote = new ImageView(this);
        remote.setScaleType(ImageView.ScaleType.FIT_CENTER);
        GradientDrawable rb = new GradientDrawable(); rb.setColor(0xFF0B1420);
        rb.setCornerRadius(UiKit.dp(this, 16)); remote.setBackground(rb);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1f);
        rp.topMargin = UiKit.dp(this, 20); rp.bottomMargin = UiKit.dp(this, 14); remote.setLayoutParams(rp);
        root.addView(remote);

        // 本地小窗：TextureView 提供真实 SurfaceTexture 给摄像头
        local = new TextureView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(UiKit.dp(this, 96), UiKit.dp(this, 128));
        lp.gravity = Gravity.END; local.setLayoutParams(lp);
        local.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                if (YuelCall.get().active() && YuelCall.K_VIDEO.equals(YuelCall.get().kind()))
                    YuelCall.get().bindLocalPreview(st);
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}
        });
        root.addView(local);

        status = UiKit.text(this, "", 12, 0xFF9FB4D8, false);
        status.setGravity(Gravity.CENTER); root.addView(status);

        controls = new LinearLayout(this); controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = UiKit.dp(this, 18); controls.setLayoutParams(cp);
        root.addView(controls);
        setContentView(root);
        buildControls();
        requestPerms();
        h.post(tick);
        if (outgoing && YuelCall.K_SCREEN.equals(kind))
            h.postDelayed(new Runnable() {
                @Override public void run() { requestScreen(); }
            }, 700);
    }
    private String kindLabel(String k) {
        return YuelCall.K_SCREEN.equals(k) ? "共享屏幕" : YuelCall.K_VIDEO.equals(k) ? "视频通话" : "语音通话";
    }
    private void requestPerms() {
        String[] ps = {Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA};
        boolean ok = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        if (!ok) ActivityCompat.requestPermissions(this, ps, REQ_PERM);
    }
    private void buildControls() {
        controls.removeAllViews();
        if (!YuelCall.get().active() && YuelCall.get().incoming()) {
            controls.addView(btn("接听", 0xFF07C160, new View.OnClickListener() {
                @Override public void onClick(View v) { YuelCall.get().accept(); buildControls(); }
            }));
            controls.addView(btn("拒绝", 0xFFE4483C, new View.OnClickListener() {
                @Override public void onClick(View v) { YuelCall.get().reject(); finish(); }
            }));
            return;
        }
        muteBtn = btn("静音", 0xFF3A4C6B, new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean m = !YuelCall.get().muted(); YuelCall.get().setMuted(m);
                muteBtn.setText(m ? "取消静音" : "静音");
            }
        });
        controls.addView(muteBtn);
        speakerBtn = btn("免提", 0xFF3A4C6B, new View.OnClickListener() {
            @Override public void onClick(View v) {
                speaker = !speaker;
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null) try { am.setSpeakerphoneOn(speaker); } catch (Throwable ignored) {}
                speakerBtn.setText(speaker ? "听筒" : "免提");
            }
        });
        controls.addView(speakerBtn);
        cameraBtn = btn("切镜头", 0xFF3A4C6B, new View.OnClickListener() {
            @Override public void onClick(View v) { YuelCall.get().switchCamera(); }
        });
        controls.addView(cameraBtn);
        shareBtn = btn("共享屏幕", 0xFF3A4C6B, new View.OnClickListener() {
            @Override public void onClick(View v) { requestScreen(); }
        });
        controls.addView(shareBtn);
        controls.addView(btn("挂断", 0xFFE4483C, new View.OnClickListener() {
            @Override public void onClick(View v) { YuelCall.get().hangup(); finish(); }
        }));
    }
    private TextView btn(String label, int color, View.OnClickListener l) {
        TextView t = UiKit.text(this, label, 12, 0xFFFFFFFF, true);
        GradientDrawable d = new GradientDrawable(); d.setShape(GradientDrawable.OVAL); d.setColor(color);
        t.setBackground(d); t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(UiKit.dp(this, 58), UiKit.dp(this, 58));
        p.leftMargin = UiKit.dp(this, 5); p.rightMargin = UiKit.dp(this, 5); t.setLayoutParams(p);
        t.setOnClickListener(l); return t;
    }
    private void requestScreen() {
        try {
            MediaProjectionManager m = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(m.createScreenCaptureIntent(), REQ_SCREEN);
        } catch (Throwable t) { status.setText("此设备不支持屏幕采集"); }
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_SCREEN && res == RESULT_OK && data != null) {
            try {
                com.yuel.app.net.YuelProjectionService.ensure(CallActivity.this);
                MediaProjectionManager m = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                DisplayMetrics dm = getResources().getDisplayMetrics();
                int w = dm.widthPixels, hh = dm.heightPixels;
                YuelCall.get().switchKind(YuelCall.K_SCREEN);
                YuelCall.get().startScreen(m.getMediaProjection(res, data), w, hh, dm.densityDpi);
                status.setText("正在共享本机屏幕");
            } catch (Throwable t) { status.setText("屏幕采集授权失败"); }
        }
    }
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            YuelCall call = YuelCall.get();
            long s = call.elapsedMs() / 1000;
            timer.setText(call.active() ? String.format(java.util.Locale.CHINA, "%02d:%02d", s / 60, s % 60) : "");
            status.setText(call.status() + " · " + YuelRepo.get(CallActivity.this).status());
            h.postDelayed(this, 1000);
        }
    };
    @Override public void onCallState(String state, String info) {
        buildControls();
        if ("ended".equals(state) || "busy".equals(state)) finish();
    }
    @Override public void onRemoteFrame(Bitmap bm) { remote.setImageBitmap(bm); }
    @Override protected void onDestroy() {
        h.removeCallbacks(tick);
        try { stopService(new Intent(this, com.yuel.app.net.YuelProjectionService.class)); }
        catch (Throwable ignored) {}
        YuelCall.get().setListener(null);
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (YuelCall.get().active() || YuelCall.get().incoming()) YuelCall.get().hangup();
        super.onBackPressed();
    }
}
