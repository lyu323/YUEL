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
import android.widget.FrameLayout;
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
    private TextView title, status, timer, muteBtn, speakerBtn, cameraBtn, shareBtn, detail;
    private ImageView remote;
    private TextView avatarText, waiting;
    private TextureView local;
    private LinearLayout controls;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean speaker = false, outgoing = false, detailOpen = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        YuelNotify.stopRing(this); // 全屏来电页已打开：停铃声但保留通知动作，切后台仍可接听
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

        // 3.3.0 媒体区：语音通话显示姓名圆头像（不再是一整块黑屏），视频/共享屏幕显示远端画面
        FrameLayout host = new FrameLayout(this);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, 0, 1f);
        hp.topMargin = UiKit.dp(this, 20); hp.bottomMargin = UiKit.dp(this, 14); host.setLayoutParams(hp);
        avatarText = UiKit.text(this, "", 34, 0xFFFFFFFF, true);
        avatarText.setGravity(Gravity.CENTER);
        GradientDrawable av = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF3C72D9, 0xFF1C3358});
        av.setShape(GradientDrawable.OVAL); avatarText.setBackground(av);
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(
                UiKit.dp(this, 108), UiKit.dp(this, 108), Gravity.CENTER);
        avatarText.setLayoutParams(ap);
        String n = YuelCall.get().incoming() ? YuelCall.get().peerName() : YuelCall.get().peerNameSafe();
        avatarText.setText(n.isEmpty() ? "Y" : n.substring(0, 1));
        host.addView(avatarText);
        remote = new ImageView(this);
        remote.setScaleType(ImageView.ScaleType.FIT_CENTER);
        GradientDrawable rb = new GradientDrawable(); rb.setColor(0xFF0B1420);
        rb.setCornerRadius(UiKit.dp(this, 16)); remote.setBackground(rb);
        remote.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        host.addView(remote);
        // 3.10.0 不再是一块纯黑：没收到画面时明确提示状态与排查方向
        waiting = UiKit.text(this, "", 13, 0xFF9FB4D8, false);
        waiting.setGravity(Gravity.CENTER);
        waiting.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 12), UiKit.dp(this, 20), UiKit.dp(this, 12));
        FrameLayout.LayoutParams wp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        waiting.setLayoutParams(wp); host.addView(waiting);

        // 本地小窗：像 QQ/微信一样浮在远端画面右下角，TextureView 提供真实 SurfaceTexture 给摄像头
        local = new TextureView(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                UiKit.dp(this, 96), UiKit.dp(this, 128), Gravity.END | Gravity.BOTTOM);
        lp.rightMargin = UiKit.dp(this, 10); lp.bottomMargin = UiKit.dp(this, 10);
        local.setLayoutParams(lp);
        local.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                if (YuelCall.get().active() && YuelCall.K_VIDEO.equals(YuelCall.get().kind()))
                    YuelCall.get().bindLocalPreview(st);
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {}
        });
        host.addView(local);
        root.addView(host);
        applyMediaMode(kind);

        status = UiKit.text(this, "", 12, 0xFF9FB4D8, false);
        status.setGravity(Gravity.CENTER); root.addView(status);
        // 3.3.0：诊断长串不再直接铺在通话页，点「链路详情」才展开
        detail = UiKit.text(this, "链路详情 ›", 11, 0xFF7F96BE, false);
        detail.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = UiKit.dp(this, 4); detail.setLayoutParams(dlp);
        detail.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                detailOpen = !detailOpen;
                detail.setText(detailOpen ? YuelRepo.get(CallActivity.this).status()
                        + "\n点此收起 ‹" : "链路详情 ›");
                detail.setGravity(detailOpen ? Gravity.START : Gravity.CENTER);
            }
        });
        root.addView(detail);
        // 3.8.0 来电权限自检：把 Android 13/14 的通知与全屏来电限制显式呈现并可直达系统设置
        TextView perm = UiKit.text(this, "来电权限自检 ›", 11, 0xFF7F96BE, false);
        perm.setGravity(Gravity.CENTER);
        perm.setPadding(0, UiKit.dp(this, 4), 0, 0);
        perm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String r = com.yuel.app.net.YuelCallPermissions.report(CallActivity.this);
                new androidx.appcompat.app.AlertDialog.Builder(CallActivity.this)
                    .setTitle(com.yuel.app.net.YuelCallPermissions.allOk(CallActivity.this)
                            ? "来电权限正常" : "来电可能不显示 · 建议开启")
                    .setMessage(r + "\n\n若对方来电本机无弹窗，请在系统设置中允许「全屏通知」、"
                            + "通知权限与后台运行，并保持两台设备在同一 WiFi。")
                    .setPositiveButton("去系统设置开启", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            com.yuel.app.net.YuelCallPermissions.openSettings(CallActivity.this);
                        }
                    }).setNegativeButton("关闭", null).show();
            }
        });
        root.addView(perm);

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
    /** 语音显示头像，视频/共享屏幕显示画面；收到首帧时自动切到画面 */
    private void applyMediaMode(String k) {
        boolean voice = YuelCall.K_VOICE.equals(k);
        if (avatarText != null) avatarText.setVisibility(voice ? View.VISIBLE : View.GONE);
        if (remote != null) remote.setVisibility(voice ? View.GONE : View.VISIBLE);
        // 3.10.0 微信式：视频通话显示本端摄像头小窗；共享屏幕时本端不采集摄像头，小窗隐藏
        if (local != null) local.setVisibility(voice || YuelCall.K_SCREEN.equals(kind)
                ? View.GONE : View.VISIBLE);
        refreshWaiting();
    }
    /** 3.10.0 未收到远端画面时给出真实原因，不再让用户对着黑框猜 */
    private void refreshWaiting() {
        if (waiting == null) return;
        boolean voice = YuelCall.K_VOICE.equals(YuelCall.get().kind());
        if (voice) { waiting.setVisibility(View.GONE); return; }
        if (remote != null && remote.getDrawable() != null) { waiting.setVisibility(View.GONE); return; }
        waiting.setVisibility(View.VISIBLE);
        waiting.setText(YuelCall.K_SCREEN.equals(YuelCall.get().kind())
                ? "等待对方共享屏幕…\n对方需在系统弹窗中允许屏幕采集"
                : "等待对方画面…\n双方需在同一 WiFi，且已允许相机权限");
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
        if (!YuelCall.get().active() && (YuelCall.get().incoming()
                || "inviting".equals(YuelCall.get().state()))) {
            if (YuelCall.get().incoming()) {
                controls.addView(btn("接听", 0xFF07C160, new View.OnClickListener() {
                    @Override public void onClick(View v) { YuelCall.get().accept(); buildControls(); }
                }));
                controls.addView(btn("拒绝", 0xFFE4483C, new View.OnClickListener() {
                    @Override public void onClick(View v) { YuelCall.get().reject(); finish(); }
                }));
            } else {
                controls.addView(btn("取消呼叫", 0xFFE4483C, new View.OnClickListener() {
                    @Override public void onClick(View v) { YuelCall.get().hangup(); finish(); }
                }));
            }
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
    @Override public void onRequestPermissionsResult(int req, String[] ps, int[] gr) {
        super.onRequestPermissionsResult(req, ps, gr);
        // 3.8.0 动态授权前 startMedia 已跑过一次，授权后必须重启音频/摄像头采集
        if (req == REQ_PERM && gr != null && gr.length > 0
                && gr[0] == PackageManager.PERMISSION_GRANTED)
            YuelCall.get().restartMedia();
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
                final MediaProjectionManager m = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                final DisplayMetrics dm = getResources().getDisplayMetrics();
                final int w = dm.widthPixels, hh = dm.heightPixels;
                final Intent granted = data;
                // 3.8.0 Android 14 要求 mediaProjection 前台服务真正 startForeground 后才能取
                // MediaProjection；startForegroundService 是异步的，等到服务就绪再取，避免 SecurityException
                h.post(new Runnable() {
                    private int tries = 0;
                    @Override public void run() {
                        if (com.yuel.app.net.YuelProjectionService.up() || tries++ > 20) {
                            try {
                                YuelCall.get().switchKind(YuelCall.K_SCREEN);
                                YuelCall.get().startScreen(m.getMediaProjection(RESULT_OK, granted),
                                        w, hh, dm.densityDpi);
                                applyMediaMode(YuelCall.K_SCREEN);
                                status.setText("正在共享本机屏幕");
                            } catch (Throwable t) { status.setText("屏幕采集授权失败：" + t.getMessage()); }
                        } else h.postDelayed(this, 100L);
                    }
                });
            } catch (Throwable t) { status.setText("屏幕采集授权失败"); }
        }
    }
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            YuelCall call = YuelCall.get();
            long s = call.elapsedMs() / 1000;
            timer.setText(call.active() ? String.format(java.util.Locale.CHINA, "%02d:%02d", s / 60, s % 60) : "");
            status.setText(call.status());
            if (waiting != null && waiting.getVisibility() == View.VISIBLE) refreshWaiting();
            if (detailOpen) detail.setText(YuelRepo.get(CallActivity.this).status() + "\n点此收起 ‹");
            if ("noanswer".equals(call.state())) finish();
            h.postDelayed(this, 1000);
        }
    };
    @Override public void onCallState(String state, String info) {
        // 3.10.0 对端中途切到共享屏幕/视频时，本端画面布局与小窗也要跟着变
        applyMediaMode(YuelCall.get().kind());
        buildControls();
        if (info != null && !info.isEmpty()) status.setText(info);
        if ("ended".equals(state) || "busy".equals(state) || "noanswer".equals(state)) finish();
    }
    @Override public void onRemoteFrame(Bitmap bm) {
        if (remote == null) return;
        if (remote.getVisibility() != View.VISIBLE) {
            remote.setVisibility(View.VISIBLE);
            if (avatarText != null) avatarText.setVisibility(View.GONE);
        }
        remote.setImageBitmap(bm);
        if (waiting != null) waiting.setVisibility(View.GONE);
    }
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
