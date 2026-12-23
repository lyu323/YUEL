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
    private TextView title, status, timer, muteBtn, speakerBtn, cameraBtn, shareBtn, detail, peerLabel;
    private ImageView remote;
    private TextView avatarText, waiting;
    private TextureView local;
    private LinearLayout controls, voicePanel, root;
    private FrameLayout host;
    private TextView qualityPill, addCallBtn, permLabel, voiceName, voiceTimer, voiceAvatar;
    private LinearLayout metaRow;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean speaker = false, outgoing = false;
    /** 3.12.0 图5 微信式：大框默认对面画面，点小窗后大小画面互换 */
    private boolean swapped = false;
    private String designMode = "video";
    /** 3.13.0 按钮按当前行的列数自适应宽度，杜绝挂断按钮被白色控制板裁掉 */
    private int controlCols = 5;
    /** 3.12.1 通话页 UI 就绪标志：避免半初始化状态下收到引擎回调 */
    private volatile boolean uiReady = false;
    /** 小窗白描边用独立普通 View，绝不给 TextureView 设背景 */
    private View smallBorder;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        YuelNotify.stopRing(this); // 全屏来电页已打开：停铃声但保留通知动作，切后台仍可接听
        String mode = getIntent().getStringExtra("mode");
        outgoing = !"incoming".equals(mode);
        String kind = getIntent().getStringExtra("kind");
        if (kind == null) kind = YuelCall.K_VOICE;

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF142238, 0xFF1C3358, 0xFF0E1728});
        root.setBackground(bg);
        root.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 30), UiKit.dp(this, 20), UiKit.dp(this, 28));

        title = UiKit.text(this, kindLabel(kind), 22, 0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER); root.addView(title);
        peerLabel = UiKit.text(this, outgoing ? "正在呼叫 " + YuelCall.get().peerNameSafe()
                : YuelCall.get().peerName() + " 邀请你" + kindLabel(kind), 14, 0xFFB9C9E8, false);
        peerLabel.setGravity(Gravity.CENTER); root.addView(peerLabel);
        timer = UiKit.text(this, "", 13, 0xFF9FB4D8, false);
        timer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = UiKit.dp(this, 6); timer.setLayoutParams(tp); root.addView(timer);

        // 3.12.0 图4 语音通话设计：浅色底 + 大蓝圆头像与波纹 + 姓名 + 正在通话 + 通话质量胶囊
        voicePanel = new LinearLayout(this);
        voicePanel.setOrientation(LinearLayout.VERTICAL);
        voicePanel.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, 0, 1f);
        vp.topMargin = UiKit.dp(this, 26); voicePanel.setLayoutParams(vp);
        LinearLayout avRow = new LinearLayout(this);
        avRow.setOrientation(LinearLayout.HORIZONTAL); avRow.setGravity(Gravity.CENTER);
        TextView waveL = UiKit.text(this, "(((", 30, 0xFF2D7DFF, true);
        waveL.setPadding(UiKit.dp(this, 8), 0, UiKit.dp(this, 8), 0); avRow.addView(waveL);
        voiceAvatar = UiKit.text(this, "", 44, 0xFFFFFFFF, true);
        voiceAvatar.setGravity(Gravity.CENTER);
        GradientDrawable vab = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF4C93FF, 0xFF2D6BE0});
        vab.setShape(GradientDrawable.OVAL); voiceAvatar.setBackground(vab);
        voiceAvatar.setLayoutParams(new LinearLayout.LayoutParams(UiKit.dp(this, 132), UiKit.dp(this, 132)));
        String pn = YuelCall.get().incoming() ? YuelCall.get().peerName() : YuelCall.get().peerNameSafe();
        voiceAvatar.setText(pn.isEmpty() ? "Y" : pn.substring(0, 1));
        avRow.addView(voiceAvatar);
        TextView waveR = UiKit.text(this, ")))", 30, 0xFF2D7DFF, true);
        waveR.setPadding(UiKit.dp(this, 8), 0, UiKit.dp(this, 8), 0); avRow.addView(waveR);
        voicePanel.addView(avRow);
        voiceName = UiKit.text(this, pn.isEmpty() ? "YUEL 用户" : pn, 32, 0xFF1A1A1A, true);
        voiceName.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vnp = new LinearLayout.LayoutParams(-1, -2);
        vnp.topMargin = UiKit.dp(this, 26); voiceName.setLayoutParams(vnp);
        voicePanel.addView(voiceName);
        voiceTimer = UiKit.text(this, "正在通话 00:00", 18, 0xFF2D7DFF, true);
        voiceTimer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vtp = new LinearLayout.LayoutParams(-1, -2);
        vtp.topMargin = UiKit.dp(this, 8); voiceTimer.setLayoutParams(vtp);
        voicePanel.addView(voiceTimer);
        // 3.14.0 通话质量改为真实链路指标，每秒随 tick 刷新，不再写死「良好」
        qualityPill = UiKit.pill(this, "●  检测中…", 0xFF4A4A4A, 0xFFEAEAEA);
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-2, -2);
        qp.topMargin = UiKit.dp(this, 18); qualityPill.setLayoutParams(qp);
        voicePanel.addView(qualityPill);
        root.addView(voicePanel);

        // 3.3.0 媒体区：语音通话显示姓名圆头像（不再是一整块黑屏），视频/共享屏幕显示远端画面
        host = new FrameLayout(this);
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
        GradientDrawable rb = new GradientDrawable(); rb.setColor(0xFF142238);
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
        // 3.12.1 TextureView 不支持 background drawable（API24+ 直接抛
        // UnsupportedOperationException），小窗圆角描边改由独立普通 View 承担，点击透传给小窗。
        smallBorder = new View(this);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(0x00000000); sb.setCornerRadius(UiKit.dp(this, 10));
        sb.setStroke(UiKit.dp(this, 2), 0xFFFFFFFF);
        smallBorder.setBackground(sb);
        smallBorder.setClickable(false);
        smallBorder.setVisibility(View.GONE);
        host.addView(smallBorder);
        root.addView(host);
        applyMediaMode(kind);

        status = UiKit.text(this, "", 12, 0xFF9FB4D8, false);
        status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(status);
        // 3.14.0 两行小字合并成一行胶囊，减少通话页文字堆叠
        metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mrp = new LinearLayout.LayoutParams(-1, -2);
        mrp.topMargin = UiKit.dp(this, 6); metaRow.setLayoutParams(mrp);
        // 3.3.0：诊断长串不再直接铺在通话页，点「链路详情」才展开
        detail = UiKit.pill(this, "链路详情 ›", 0xFF2D7DFF, 0xFFFFFFFF);
        detail.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showDiagnostics(); }
        });
        metaRow.addView(detail);
        // 3.8.0 来电权限自检：把 Android 13/14 的通知与全屏来电限制显式呈现并可直达系统设置
        permLabel = UiKit.pill(this, "来电权限自检 ›", 0xFF2D7DFF, 0xFFFFFFFF);
        TextView perm = permLabel;
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
        pp.leftMargin = UiKit.dp(this, 8); perm.setLayoutParams(pp);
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
        metaRow.addView(perm);
        root.addView(metaRow);

        controls = new LinearLayout(this); controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = UiKit.dp(this, 18); controls.setLayoutParams(cp);
        root.addView(controls);
        addCallBtn = UiKit.text(this, "添加通话", 16, 0xFF1A1A1A, true);
        addCallBtn.setGravity(Gravity.CENTER);
        GradientDrawable ab = new GradientDrawable(); ab.setColor(0xFFFFFFFF);
        ab.setCornerRadius(UiKit.dp(this, 30)); addCallBtn.setBackground(ab);
        LinearLayout.LayoutParams abp = new LinearLayout.LayoutParams(-1, UiKit.dp(this, 54));
        abp.topMargin = UiKit.dp(this, 20); addCallBtn.setLayoutParams(abp);
        addCallBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { addCall(); }
        });
        root.addView(addCallBtn);
        setContentView(root);
        uiReady = true;
        YuelCall.get().setListener(this); // 3.12.1 UI 全部构建完成后才接引擎回调
        applyDesign(kind);
        requestPerms();
        h.post(tick);
        if (outgoing && YuelCall.K_SCREEN.equals(kind))
            h.postDelayed(new Runnable() {
                @Override public void run() { requestScreen(); }
            }, 700);
    }
    /** 3.14.0 完整诊断不再内联撑爆胶囊行，改为可复制的弹层 */
    private void showDiagnostics() {
        final String s = YuelCall.get().status() + "\n\n" + YuelRepo.get(this).status();
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("链路诊断 · " + YuelCall.get().qualityLabel())
            .setMessage(s)
            .setPositiveButton("复制", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    try {
                        ((android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                            .setText(s);
                        toast("诊断已复制");
                    } catch (Throwable ignored) {}
                }
            }).setNegativeButton("关闭", null).show();
    }
    /** 3.14.0 「添加通话」真实可用：双人直连不支持多方，列出在线对端，选择后结束当前并真实呼叫 */
    private void addCall() {
        final java.util.List<com.yuel.app.data.YuelModels.Peer> ps = new java.util.ArrayList<>();
        try {
            for (com.yuel.app.data.YuelModels.Peer p : YuelRepo.get(this).activePeers())
                if (p.id != null && !p.id.isEmpty() && !p.id.equals(YuelCall.get().peerId())
                        && p.ip != null && !p.ip.startsWith("bt:")) ps.add(p);
        } catch (Throwable ignored) {}
        if (ps.isEmpty()) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("添加通话")
                .setMessage("当前为双人直连通话，暂未发现其他同一 WiFi 下在线的对端。\n"
                        + "让第三台设备打开 YUEL 并完成局域网发现后，可在此选择呼叫。")
                .setPositiveButton("知道了", null).show();
            return;
        }
        String[] names = new String[ps.size()];
        for (int i = 0; i < ps.size(); i++)
            names[i] = ps.get(i).name + " · " + ps.get(i).ip;
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("添加通话 · 选择在线对端")
            .setMessage("双人直连不支持多方会议，选择后将结束当前通话并呼叫对方。")
            .setItems(names, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    final com.yuel.app.data.YuelModels.Peer p = ps.get(w);
                    YuelCall.get().hangup();
                    String err = YuelCall.get().invite(CallActivity.this, p.id,
                            YuelCall.get().kind(), p.name);
                    if (!err.isEmpty()) { toast(err); return; }
                    Intent i = new Intent(CallActivity.this, CallActivity.class);
                    i.putExtra("mode", "outgoing"); i.putExtra("kind", YuelCall.get().kind());
                    i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(i);
                    finish();
                }
            }).setNegativeButton("取消", null).show();
    }
    /** 3.14.0 通话质量胶囊按真实链路指标刷新，颜色随等级变化 */
    private void refreshQuality() {
        if (qualityPill == null) return;
        int q = YuelCall.get().mediaQuality();
        int fg = q == 0 ? 0xFF1F7A3C : q == 1 ? 0xFFB26A00 : 0xFFC0392B;
        int bg = q == 0 ? 0xFFE7F6EC : q == 1 ? 0xFFFFF2DC : 0xFFFFE9E6;
        String label = "●  " + YuelCall.get().qualityLabel();
        qualityPill.setText(label);
        qualityPill.setTextColor(fg);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg); d.setCornerRadius(UiKit.dp(this, 999));
        d.setStroke(Math.max(1, UiKit.dp(this, 1)), UiKit.line());
        qualityPill.setBackground(d);
    }

    /** 3.12.0 图4/图5 两套设计：语音浅色卡片、视频深色全屏画面 + 白色圆角控制板 */
    private void applyDesign(String k) {
        try {
        boolean voice = YuelCall.K_VOICE.equals(k);
        designMode = voice ? "voice" : "video";
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                voice ? new int[]{0xFFF8F8F6, 0xFFF1F1EE, 0xFFFAFAF8}
                      : new int[]{0xFF142238, 0xFF1C3358, 0xFF0E1728});
        root.setBackground(bg);
        if (title != null) title.setTextColor(voice ? 0xFF1A1A1A : 0xFFFFFFFF);
        if (peerLabel != null) peerLabel.setTextColor(voice ? 0xFF8A8A8A : 0xFFB9C9E8);
        if (timer != null) timer.setTextColor(voice ? 0xFF9A9A9A : 0xFF9FB4D8);
        if (status != null) status.setTextColor(voice ? 0xFF9A9A9A : 0xFF9FB4D8);
        // 3.14.0 两个诊断胶囊是白底，文字色固定为品牌蓝，不随深色主题变淡
        if (detail != null) detail.setTextColor(0xFF2D7DFF);
        if (permLabel != null) permLabel.setTextColor(0xFF2D7DFF);
        if (voicePanel != null) voicePanel.setVisibility(voice ? View.VISIBLE : View.GONE);
        if (host != null) host.setVisibility(voice ? View.GONE : View.VISIBLE);
        if (addCallBtn != null) addCallBtn.setVisibility(voice ? View.VISIBLE : View.GONE);
        GradientDrawable cb = new GradientDrawable();
        cb.setColor(voice ? 0x00000000 : 0xFFFFFFFF);
        cb.setCornerRadius(UiKit.dp(this, 28));
        controls.setBackground(cb);
        controls.setPadding(voice ? 0 : UiKit.dp(this, 12), UiKit.dp(this, 12),
                voice ? 0 : UiKit.dp(this, 12), UiKit.dp(this, 14));
        buildControls();
        applyMediaMode(k);
        applyVideoLayout();
        } catch (Throwable t) { YuelCall.get().reportUiError("applyDesign", t); }
    }
    /** 大框默认对端画面、小窗本机画面；点击小窗即互换（不销毁 TextureView，避免摄像头重建） */
    private void applyVideoLayout() {
        if (host == null || remote == null || local == null) return;
        final View big = swapped ? local : remote;
        final View small = swapped ? remote : local;
        big.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(
                UiKit.dp(this, 96), UiKit.dp(this, 128), Gravity.END | Gravity.TOP);
        sp.rightMargin = UiKit.dp(this, 12); sp.topMargin = UiKit.dp(this, 12);
        small.setLayoutParams(sp);
        small.bringToFront();
        // 3.12.1 不再给 TextureView/ImageView 设背景或 clipToOutline：
        // TextureView.setBackground 在 API24+ 抛 UnsupportedOperationException，正是 3.12.0
        // 通话页一打开即崩、振动一下就退回聊天界面的根因。描边交给独立 smallBorder。
        if (smallBorder != null) {
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                    UiKit.dp(this, 96), UiKit.dp(this, 128), Gravity.END | Gravity.TOP);
            bp.rightMargin = UiKit.dp(this, 12); bp.topMargin = UiKit.dp(this, 12);
            smallBorder.setLayoutParams(bp);
            smallBorder.bringToFront();
            smallBorder.setVisibility(small.getVisibility());
        }
        small.setTag("small"); big.setTag("big");
    }
    private final View.OnClickListener swapViews = new View.OnClickListener() {
        @Override public void onClick(View v) {
            if (!"small".equals(v.getTag())) return; // 只有点小窗才切换主/小画面
            swapped = !swapped;
            applyVideoLayout();
            toast(swapped ? "已切换：大框为本机画面" : "已切换：大框为对方画面");
        }
    };
    /** 3.12.0 采集就绪守护：接听后/动态授权后 TextureView 的 surface 可能早已 available，
     *  一次性回调不会再触发；这里主动把预览纹理交给引擎并触发限频重试。 */
    private void ensureLocalCamera() {
        try {
        YuelCall call = YuelCall.get();
        call.guardScreen();
        if (!"video".equals(designMode) || !call.active()) return;
        if (!YuelCall.K_VIDEO.equals(call.kind())) return;
        if (local != null && local.isAvailable() && !call.cameraAlive())
            call.bindLocalPreview(local.getSurfaceTexture());
        call.guardCamera();
        } catch (Throwable t) { YuelCall.get().reportUiError("ensureLocalCamera", t); }
    }

    /** 语音显示头像，视频/共享屏幕显示画面；收到首帧时自动切到画面 */
    private void applyMediaMode(String k) {
        boolean voice = YuelCall.K_VOICE.equals(k);
        if (avatarText != null) avatarText.setVisibility(voice ? View.VISIBLE : View.GONE);
        if (remote != null) remote.setVisibility(voice ? View.GONE : View.VISIBLE);
        // 3.10.0 微信式：视频通话显示本端摄像头小窗；共享屏幕时本端不采集摄像头，小窗隐藏
        if (local != null) local.setVisibility(voice || YuelCall.K_SCREEN.equals(k)
                ? View.GONE : View.VISIBLE);
        refreshWaiting();
        if (remote != null) remote.setOnClickListener(swapViews);
        if (local != null) local.setOnClickListener(swapViews);
        applyVideoLayout();
        if (smallBorder != null) smallBorder.setVisibility(
                (voice || YuelCall.K_SCREEN.equals(k)) ? View.GONE
                        : (swapped ? remote : local).getVisibility());
    }
    /** 3.10.0 未收到远端画面时给出真实原因，不再让用户对着黑框猜 */
    private void refreshWaiting() {
        if (waiting == null) return;
        YuelCall call = YuelCall.get();
        boolean voice = YuelCall.K_VOICE.equals(call.kind());
        if (voice) { waiting.setVisibility(View.GONE); return; }
        if (remote != null && remote.getDrawable() != null) { waiting.setVisibility(View.GONE); return; }
        // 3.13.0 共享方不再显示「等待对方共享屏幕」（旧版两端都这么说，实际是角色错位）
        if (call.isShareHost()) {
            String ss = call.screenStatus();
            if (ss.contains("失败") || ss.contains("尚未授权") || ss.contains("收回")) {
                waiting.setVisibility(View.VISIBLE);
                waiting.setText("本机屏幕采集未就绪\n点「共享屏幕」重新允许系统弹窗");
            } else {
                waiting.setVisibility(View.VISIBLE);
                waiting.setText("正在共享本机屏幕\n对方可在通话页观看，挂断后自动停止采集");
            }
            return;
        }
        waiting.setVisibility(View.VISIBLE);
        waiting.setText(YuelCall.K_SCREEN.equals(call.kind())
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
        if (isTerminal(YuelCall.get().state())) {
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controlCols = 1;
            controls.addView(btn("关闭", 0xFFE4483C, new View.OnClickListener() {
                @Override public void onClick(View v) { finishAfterCall(); }
            }));
            return;
        }
        boolean voiceDesign = "voice".equals(designMode);
        controls.setOrientation(voiceDesign ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        controlCols = voiceDesign ? 2 : 5;
        if (!YuelCall.get().active() && (YuelCall.get().incoming()
                || "inviting".equals(YuelCall.get().state()))) {
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controlCols = YuelCall.get().incoming() ? 2 : 1;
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
        boolean voice = "voice".equals(designMode);
        // 3.13.0 图4 语音页：2×2 灰圆按钮网格，不再挤成一行
        LinearLayout row1 = voice ? new LinearLayout(this) : null;
        LinearLayout row2 = voice ? new LinearLayout(this) : null;
        if (voice) {
            row1.setOrientation(LinearLayout.HORIZONTAL); row1.setGravity(Gravity.CENTER);
            row2.setOrientation(LinearLayout.HORIZONTAL); row2.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.topMargin = UiKit.dp(this, 8); row1.setLayoutParams(rp);
            row2.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        }
        muteBtn = btn(voice ? "静麦机" : "静音频", 0xFF3A4C6B, new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean m = !YuelCall.get().muted(); YuelCall.get().setMuted(m);
                muteBtn.setText(m ? "取消静音" : ("voice".equals(designMode) ? "静麦机" : "静音频"));
            }
        });
        if (voice) row1.addView(muteBtn); else controls.addView(muteBtn);
        // 3.12.0 图4 语音页：转视频；图5 视频页：切镜头（关闭/开启摄像头）
        if (voice) {
            cameraBtn = btn("转视频", 0xFF3A4C6B, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    YuelCall.get().switchKind(YuelCall.K_VIDEO);
                    if (title != null) title.setText(kindLabel(YuelCall.K_VIDEO));
                    applyDesign(YuelCall.K_VIDEO); ensureLocalCamera();
                }
            });
            row1.addView(cameraBtn);
        } else {
            cameraBtn = btn("切镜头", 0xFF3A4C6B, new View.OnClickListener() {
                @Override public void onClick(View v) { YuelCall.get().switchCamera(); }
            });
            controls.addView(cameraBtn);
        }
        speakerBtn = btn("免提", 0xFF3A4C6B, new View.OnClickListener() {
            @Override public void onClick(View v) {
                speaker = !speaker;
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null) try { am.setSpeakerphoneOn(speaker); } catch (Throwable ignored) {}
                speakerBtn.setText(speaker ? "听筒" : "免提");
            }
        });
        if (voice) row2.addView(speakerBtn); else controls.addView(speakerBtn);
        if (voice) {
            row2.addView(btn("挂断", 0xFFE4483C, new View.OnClickListener() {
                @Override public void onClick(View v) { YuelCall.get().hangup(); finish(); }
            }));
            controls.addView(row1); controls.addView(row2);
            return;
        }
        controls.addView(btn("转语通话", 0xFF3A4C6B, new View.OnClickListener() {
            @Override public void onClick(View v) {
                YuelCall.get().switchKind(YuelCall.K_VOICE);
                if (title != null) title.setText(kindLabel(YuelCall.K_VOICE));
                applyDesign(YuelCall.K_VOICE);
            }
        }));
        shareBtn = btn("共享屏幕", 0xFF3A4C6B, new View.OnClickListener() {
            @Override public void onClick(View v) { requestScreen(); }
        });
        controls.addView(shareBtn);
        controls.addView(btn("挂断", 0xFFE4483C, new View.OnClickListener() {
            @Override public void onClick(View v) { YuelCall.get().hangup(); finish(); }
        }));
    }
    /** 图4 灰圆深色字 / 图5 白圆蓝字 + 红色挂断 */
    private TextView btn(String label, int color, View.OnClickListener l) {
        boolean voice = "voice".equals(designMode);
        boolean hang = color == 0xFFE4483C;
        int bg = hang ? 0xFFE4483C : (voice ? 0xFFECECEC : 0xFFFFFFFF);
        int fg = hang ? 0xFFFFFFFF : (voice ? 0xFF333333 : 0xFF2D7DFF);
        TextView t = UiKit.text(this, label, 11, fg, true);
        GradientDrawable d = new GradientDrawable(); d.setShape(GradientDrawable.OVAL); d.setColor(bg);
        if (!hang && !voice) { d.setStroke(UiKit.dp(this, 1), 0xFFE6ECF7); }
        t.setBackground(d); t.setGravity(Gravity.CENTER);
        // 3.13.0 按屏宽与列数收缩圆按钮，保证 5 个视频按钮（含挂断）完整落在控制板内
        int pad = voice ? 0 : UiKit.dp(this, 12);
        int avail = getResources().getDisplayMetrics().widthPixels
                - UiKit.dp(this, 20) * 2 - pad * 2;
        int mg = UiKit.dp(this, 4);
        int cols = Math.max(1, controlCols);
        int sz = Math.min(UiKit.dp(this, voice ? 68 : 58), avail / cols - mg * 2);
        sz = Math.max(UiKit.dp(this, 40), sz);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(sz, sz);
        p.leftMargin = mg; p.rightMargin = mg; t.setLayoutParams(p);
        t.setOnClickListener(l); return t;
    }
    @Override protected void onResume() {
        super.onResume();
        ensureLocalCamera();
    }
    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }
    @Override public void onRequestPermissionsResult(int req, String[] ps, int[] gr) {
        super.onRequestPermissionsResult(req, ps, gr);
        // 3.8.0 动态授权前 startMedia 已跑过一次，授权后必须重启音频/摄像头采集
        if (req == REQ_PERM && gr != null && gr.length > 0
                && gr[0] == PackageManager.PERMISSION_GRANTED) {
            YuelCall.get().restartMedia();
        }
        ensureLocalCamera();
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
                                status.setText("屏幕共享 · " + YuelCall.get().screenStatus());
                            } catch (Throwable t) { status.setText("屏幕采集授权失败：" + t.getMessage()); }
                        } else h.postDelayed(this, 100L);
                    }
                });
            } catch (Throwable t) { status.setText("屏幕采集授权失败"); }
        }
    }
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!uiReady) return; // 3.16.0 结束态不再自续，避免已 finish 页面被 Handler 持有
            tickSafe(); h.postDelayed(this, 1000);
        }
    };
    /** 3.12.1 通话页任何重绘异常只隔离本页，绝不冒泡成进程闪退 */
    private void tickSafe() {
        com.yuel.app.core.yec.YecStabilityGuard.guardUi(root, new Runnable() {
            @Override public void run() {
            if (!uiReady) return;
            YuelCall call = YuelCall.get();
            // 3.16.0 结束态兜底：即便 onCallState 被护栏拦截，tick 也保证页面关闭
            if (isTerminal(call.state())) { finishAfterCall(); return; }
            long s = call.elapsedMs() / 1000;
            String clock = String.format(java.util.Locale.CHINA, "%02d:%02d", s / 60, s % 60);
            timer.setText(call.active() ? clock : "");
            if (voiceTimer != null) voiceTimer.setText("正在通话 " + clock);
            status.setText(call.shortStatus());
            if (call.active() && peerLabel != null) {
                String who = outgoing ? call.peerNameSafe() : call.peerName();
                peerLabel.setText("与 " + (who == null || who.isEmpty() ? "好友" : who) + " 通话中");
            }
            // 3.12.0 采集就绪守护：授权/接听/切模式后摄像头或屏幕采集若没起来，持续重试并显示真实原因
            ensureLocalCamera();
            if (waiting != null && waiting.getVisibility() == View.VISIBLE) refreshWaiting();
            call.guardMedia();
            refreshQuality();
            if (isTerminal(call.state())) finishAfterCall();
            }
        });
    }
    @Override public void onCallState(final String callState, final String info) {
        // 3.16.0 结束态必须在任何 UI 重建之前收尾：旧实现把 finish() 放在 guardUi
        // 的 Runnable 末尾，applyDesign/ensureLocalCamera 任一抛异常被护栏吞掉后
        // finish 不执行，页面就停在「已结束」还挂着接听/拒绝与小窗空框（图二）。
        if (isTerminal(callState)) { finishAfterCall(); return; }
        com.yuel.app.core.yec.YecStabilityGuard.guardUi(root, new Runnable() {
            @Override public void run() {
        if (!uiReady) return;
        // 3.12.1 对端切画面类型时标题/主题同步刷新，不再出现标题串台
        String k = YuelCall.get().kind();
        if (title != null) title.setText(kindLabel(k));
        if (peerLabel != null) {
            if ("connected".equals(callState)) {
                String who = outgoing ? YuelCall.get().peerNameSafe() : YuelCall.get().peerName();
                peerLabel.setText("与 " + (who == null || who.isEmpty() ? "好友" : who) + " 通话中");
            } else peerLabel.setText(outgoing ? "正在呼叫 " + YuelCall.get().peerNameSafe()
                    : YuelCall.get().peerName() + " 邀请你" + kindLabel(k));
        }
        applyDesign(k);
        ensureLocalCamera();
        if (info != null && !info.isEmpty()) status.setText(info);
        if (isTerminal(callState)) finishAfterCall();
            }
        });
    }
    private boolean isTerminal(String st) {
        return "ended".equals(st) || "busy".equals(st) || "noanswer".equals(st)
                || "idle".equals(st);
    }
    /** 3.16.0 通话结束统一收尾：停铃声通知、隐藏小窗与边框、关闭页面 */
    private void finishAfterCall() {
        uiReady = false;
        h.removeCallbacks(tick);
        try { YuelNotify.stopRing(this); YuelNotify.clearCall(this); } catch (Throwable ignored) {}
        try { if (local != null) local.setVisibility(View.GONE); } catch (Throwable ignored) {}
        try { if (smallBorder != null) smallBorder.setVisibility(View.GONE); } catch (Throwable ignored) {}
        try { if (waiting != null) waiting.setVisibility(View.GONE); } catch (Throwable ignored) {}
        try { stopService(new Intent(this, com.yuel.app.net.YuelProjectionService.class)); }
        catch (Throwable ignored) {}
        try { if (!isFinishing()) finish(); } catch (Throwable ignored) {}
    }
    @Override public void onRemoteFrame(final Bitmap bm) {
        com.yuel.app.core.yec.YecStabilityGuard.guardUi(root, new Runnable() {
            @Override public void run() {
        if (!uiReady) return;
        if (remote == null) return;
        if (remote.getVisibility() != View.VISIBLE) {
            remote.setVisibility(View.VISIBLE);
            if (avatarText != null) avatarText.setVisibility(View.GONE);
        }
        // 3.15.0 18fps 下回收上一帧，避免每帧 Bitmap 堆积触发 GC 卡顿
        android.graphics.drawable.Drawable old = remote.getDrawable();
        remote.setImageBitmap(bm);
        if (old instanceof android.graphics.drawable.BitmapDrawable) {
            android.graphics.Bitmap prev = ((android.graphics.drawable.BitmapDrawable) old).getBitmap();
            if (prev != null && prev != bm && !prev.isRecycled()) try { prev.recycle(); } catch (Throwable ignored) {}
        }
        if (waiting != null) waiting.setVisibility(View.GONE);
            }
        });
    }
    @Override protected void onDestroy() {
        uiReady = false;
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
