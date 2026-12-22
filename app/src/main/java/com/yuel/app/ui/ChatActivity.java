package com.yuel.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 聊天页（2.6.0 重制）：消息来自 SQLite，发送走 YEC 加密 + WiFi/蓝牙双链路；含时间分隔与真实会话操作。 */
public class ChatActivity extends AppCompatActivity implements YuelBus.Listener {
    protected String convId;
    private LinearLayout msgList;
    private ScrollView scroll;
    private EditText input;
    private TextView state;
    private LinearLayout plusPanel, plusIndicator;
    private HorizontalScrollView plusPager;
    private int plusPage = 0, pageWidth = 0;
    private String cameraPath = "";
    private android.media.MediaRecorder voiceRecorder;
    private java.io.File voiceFile;
    private long voiceStart = 0;
    private volatile boolean voiceStopOk = false;
    /** 3.11.0 本机账本/系统会话：只读，不发网络消息，避免跨设备串台 */
    private boolean localConv = false;
    private final android.os.Handler voiceHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_chat);
        YecLifecycleContract.onEnter(this);
        convId = getIntent().getStringExtra("conv");
        if (convId == null) convId = "";
        YuelRepo.get(this).clearBadge(convId);
        YuelRepo.setActiveConv(convId);
        YuelModels.Conv c = YuelRepo.get(this).conv(convId);
        ((TextView) findViewById(R.id.chat_title)).setText(c == null ? "会话" : c.name);
        state = (TextView) findViewById(R.id.chat_state);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        findViewById(R.id.btn_more).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { more(); }
        });
        msgList = findViewById(R.id.msg_list);
        scroll = findViewById(R.id.msg_scroll);
        input = findViewById(R.id.input);
        localConv = convId.startsWith("u_") || (c != null && c.peerId != null && c.peerId.startsWith("u_"));
        if (localConv) {
            input.setHint("本机账本会话 · 仅记录，不能发消息");
            state.setText("本机账本 · 与好友聊天请回到会话列表");
        }
        findViewById(R.id.btn_send).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = input.getText().toString().trim();
                if (s.isEmpty()) { toast("输入点内容吧"); return; }
                if (localConv) { toast("这是本机账本会话，请回到与好友的聊天页再发消息"); return; }
                boolean ok = YuelRepo.get(ChatActivity.this).sendText(convId, s);
                if (!ok) { toast("YEC 封装/发送失败，已拒绝"); return; }
                input.setText("");
                render();
            }
        });
        View plus = findViewById(R.id.btn_plus);
        if (plus != null) plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePlus(); }
        });
        setupPlusPanel();
        View mic = findViewById(R.id.btn_voice);
        if (mic != null) mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleVoice(); }
        });
        View emoji = findViewById(R.id.btn_emoji);
        if (emoji != null) emoji.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.openForResult(ChatActivity.this, "emoji", 77); }
        });
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 78 && res == RESULT_OK && data != null && data.getData() != null) {
            sendPickedImage(data.getData());
        }
        if (req == 79 && res == RESULT_OK && !cameraPath.isEmpty()) {
            java.io.File f = new java.io.File(cameraPath);
            boolean ok = YuelRepo.get(this).sendMedia(convId, f, 1, "拍照.jpg");
            toast(ok ? "照片已发送（真实文件）" : "发送失败"); render();
        }
        if (req == 80 && res == RESULT_OK && data != null && data.getData() != null)
            sendUri(data.getData(), "voice_", ".audio");
        if (req == 81 && res == RESULT_OK && data != null && data.getData() != null)
            sendUri(data.getData(), "video_", ".mp4");
        if (req == 82 && res == RESULT_OK && data != null && data.getData() != null)
            sendUri(data.getData(), "file_", "");
        if (req == 77 && res == RESULT_OK && data != null) {
            String e = data.getStringExtra("emoji");
            if (e != null) input.setText(input.getText().toString() + e);
        }
    }
    @Override protected void onResume() {
        super.onResume();
        YuelRepo.setActiveConv(convId);
        YuelRepo.get(this).clearBadge(convId); // 已读即清红标，并广播刷新会话列表
        try { com.yuel.app.net.YuelService.ensure(this); } catch (Throwable ignored) {}
        try { YuelRepo.get(this).wakeLink(); } catch (Throwable ignored) {}
        tickHandler.post(tick);
        updateState();
    }
    @Override protected void onPause() {
        tickHandler.removeCallbacks(tick);
        YuelRepo.setActiveConv(""); super.onPause();
    }
    @Override protected void onDestroy() {
        stopVoice(false); UiKit.stopAudio();
        try { if (locManager != null && locListener != null) locManager.removeUpdates(locListener); }
        catch (Throwable ignored) {}
        voiceHandler.removeCallbacksAndMessages(null);
        YuelRepo.setActiveConv(""); YuelBus.get().unregister(this); super.onDestroy();
    }
    @Override public void onDataChanged(String reason) { render(); }

    /** 顶部状态：按局域网对端/联系人在线状态真实显示 */
    private void updateState() {
        if (state == null || localConv) return; // 3.11.0 本机账本会话固定提示，不被在线状态覆盖
        YuelRepo r = YuelRepo.get(this);
        YuelModels.Conv cv = r.conv(convId);
        String pid = cv == null ? "" : (cv.peerId == null ? "" : cv.peerId);
        YuelModels.Peer hit = null;
        for (YuelModels.Peer p : r.activePeers()) if (p.id.equals(pid)) { hit = p; break; }
        // 3.8.0：状态默认值与前缀一致时不再重复拼接，避免标题出现两次在线
        String st = hit == null || hit.status == null || hit.status.isEmpty()
                || "在线".equals(hit.status) ? "" : " · " + hit.status;
        String ct = hit == null || hit.city == null || hit.city.isEmpty() ? "" : " · " + hit.city;
        state.setText(hit != null ? "在线" + st + ct
                : cv != null && cv.kind == 2 ? "频道广播中" : "等待对方上线");
        state.setTextColor(hit != null ? 0xFF07C160 : UiKit.sub());
    }

    private final android.os.Handler tickHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { render(); tickHandler.postDelayed(this, 3000L); }
    };

    protected void render() {
        if (msgList == null) return;
        YecStabilityGuard.guardUi(msgList, new Runnable() {
            @Override public void run() { drawMessages(); }
        });
    }
    private void drawMessages() {
        msgList.removeAllViews();
        updateState();
        final java.util.List<YuelModels.Message> ms = YuelRepo.get(this).db().messages(convId);
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        long prev = 0;
        for (final YuelModels.Message m : ms) {
            // 间隔超过 5 分钟（或首条）插入居中时间分隔，聊天层次更清楚
            if (prev == 0 || m.ts - prev > 5 * 60 * 1000L) {
                TextView sep = UiKit.text(this, f.format(new Date(m.ts)), 11, UiKit.sub(), false);
                sep.setGravity(Gravity.CENTER);
                android.graphics.drawable.GradientDrawable sd = UiKit.round(UiKit.surface2(), 999);
                sep.setBackground(sd);
                sep.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 4), UiKit.dp(this, 10), UiKit.dp(this, 4));
                LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-2, -2);
                sp2.gravity = Gravity.CENTER_HORIZONTAL;
                sp2.topMargin = UiKit.dp(this, 8); sp2.bottomMargin = UiKit.dp(this, 8);
                sep.setLayoutParams(sp2);
                msgList.addView(sep);
            }
            prev = m.ts;
            LinearLayout row = UiKit.bubble(this, m.mine == 1, m.type, m.body, 1,
                    m.delivered == 1, m.id, m.ts, m.local != 0);
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    new androidx.appcompat.app.AlertDialog.Builder(ChatActivity.this)
                        .setTitle("消息操作")
                        .setItems(new String[]{"加入收藏", "转发到会话", "删除消息"},
                            new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    YuelRepo r = YuelRepo.get(ChatActivity.this);
                                    if (w == 0) { r.favoriteMessage(m.id); toast("已加入收藏"); }
                                    else if (w == 1) forward(m.body);
                                    else { r.db().exec("DELETE FROM messages WHERE id=?", m.id); render(); toast("已删除"); }
                                }
                            }).show();
                    return true;
                }
            });
            msgList.addView(row);
        }
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    // ---------- 2.9.1 加号面板：位于输入栏下方（微信式），两页 2×4 网格 + 底部页码点 ----------
    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable rnd(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dd(r)); return d;
    }
    private static final String[] P1 = {"相册","拍摄","语音通话","位置","红包","礼物","转账","文件"};
    private static final int[] I1 = {R.drawable.ic_panel_album,R.drawable.ic_panel_camera,
            R.drawable.ic_panel_call,R.drawable.ic_panel_pin,R.drawable.ic_panel_hongbao,
            R.drawable.ic_panel_gift,R.drawable.ic_panel_transfer,R.drawable.ic_panel_file};
    /** 3.3.0 每项独立渐变色，图标统一白色 tint，面板从黑白线稿升级为彩色卡片 */
    private static final int[][] C1 = {
        {0xFF4CA9FF,0xFF2D7DFF}, {0xFF5FD4C4,0xFF12A88F}, {0xFF5BD08A,0xFF07B35A}, {0xFFFFB35C,0xFFF08A24},
        {0xFFFF7B72,0xFFE4483C}, {0xFFC08BFF,0xFF8A4FE8}, {0xFF5B9BFF,0xFF3A63D8}, {0xFF8FA6C8,0xFF5C7099}};
    private static final int[][] C2 = {
        {0xFF7E9BFF,0xFF4A63E8}, {0xFF53C7E8,0xFF1E8FC7}, {0xFF5BD08A,0xFF07B35A}, {0xFF4CA9FF,0xFF2D7DFF},
        {0xFFFFC95C,0xFFEFA821}, {0xFFFF9BA8,0xFFE4607A}, {0xFFC08BFF,0xFF8A4FE8}, {0xFF9BACC4,0xFF657895}};
    private static final String[] P2 = {"视频通话","共享屏幕","收款码","扫一扫","录音","视频文件","名片","设置"};
    private static final int[] I2 = {R.drawable.ic_panel_video,R.drawable.ic_panel_cards,
            R.drawable.ic_panel_qr,R.drawable.ic_panel_scan,R.drawable.ic_panel_mic,
            R.drawable.ic_panel_file,R.drawable.ic_panel_card,R.drawable.ic_panel_settings};
    private void setupPlusPanel() {
        plusPanel = findViewById(R.id.plus_panel);
        plusPager = findViewById(R.id.plus_pager);
        plusIndicator = findViewById(R.id.plus_indicator);
        if (plusPanel == null || plusPager == null) return;
        pageWidth = getResources().getDisplayMetrics().widthPixels;
        LinearLayout pages = new LinearLayout(this); pages.setOrientation(LinearLayout.HORIZONTAL);
        pages.addView(gridPage(P1, I1, C1), new LinearLayout.LayoutParams(pageWidth, -2));
        pages.addView(gridPage(P2, I2, C2), new LinearLayout.LayoutParams(pageWidth, -2));
        plusPager.addView(pages);
        plusPager.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_UP)
                    plusPager.post(new Runnable() {
                        @Override public void run() {
                            int p = (plusPager.getScrollX() + pageWidth / 2) / pageWidth;
                            if (p != plusPage) { plusPage = Math.max(0, Math.min(1, p)); buildIndicator(); }
                        }
                    });
                return false;
            }
        });
        buildIndicator();
        View collapse = findViewById(R.id.plus_collapse);
        if (collapse != null) collapse.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closePlus(); }
        });
        // 3.3.0：键盘与面板互斥，避免图三那种"面板 + 数字键盘"上下挤占
        input.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closePlus(); }
        });
        input.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) { if (hasFocus) closePlus(); }
        });
    }
    /** 3.3.0 两行四列彩色渐变卡片，无竖分隔线，点击有按压反馈 */
    private LinearLayout gridPage(final String[] names, final int[] icons, final int[][] colors) {
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dd(12), dd(4), dd(12), dd(2));
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dd(5), 0, dd(5));
            for (int c = 0; c < 4; c++) {
                final int idx = r * 4 + c;
                row.addView(panelGrid(names[idx], icons[idx], colors[idx], new View.OnClickListener() {
                    @Override public void onClick(View v) { attachAction(names[idx]); }
                }));
            }
            page.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        return page;
    }
    private LinearLayout panelGrid(String label, int icon, int[] colors, View.OnClickListener l) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL); v.setPadding(dd(2), dd(4), dd(2), dd(4));
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        g.setCornerRadius(dd(17)); card.setBackground(g);
        card.setLayoutParams(new LinearLayout.LayoutParams(dd(52), dd(52)));
        ImageView iv = new ImageView(this); iv.setImageResource(icon);
        iv.setColorFilter(0xFFFFFFFF); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        card.addView(iv, new LinearLayout.LayoutParams(dd(27), dd(27)));
        v.addView(card);
        TextView t = UiKit.text(this, label, 11, UiKit.text(), false);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = dd(5); t.setLayoutParams(tp); v.addView(t);
        v.setClickable(true);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View x, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) x.setAlpha(0.65f);
                else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                        || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) x.setAlpha(1f);
                return false;
            }
        });
        v.setOnClickListener(l); return v;
    }
    private void buildIndicator() {
        if (plusIndicator == null) return;
        plusIndicator.removeAllViews();
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable(); d.setShape(GradientDrawable.OVAL);
            d.setColor(i == plusPage ? 0xFF7A8494 : 0xFFD7DCE4);
            dot.setBackground(d);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    i == plusPage ? dd(14) : dd(6), dd(6));
            p.leftMargin = dd(5); p.rightMargin = dd(5); dot.setLayoutParams(p);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { goPlusPage(idx); }
            });
            plusIndicator.addView(dot);
        }
    }
    private void togglePlus() {
        if (plusPanel == null) return;
        if (plusPanel.getVisibility() == View.VISIBLE) { closePlus(); return; }
        plusPanel.setVisibility(View.VISIBLE); // 在输入栏下方展开，消息列表由 weight 自动上推
        goPlusPage(0);
        try { input.clearFocus(); } catch (Throwable ignored) {}
        try {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Throwable ignored) {}
        try { scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        }); } catch (Throwable ignored) {}
    }
    private void closePlus() { if (plusPanel != null) plusPanel.setVisibility(View.GONE); }
    private void goPlusPage(int p) {
        plusPage = p;
        if (plusPager != null) plusPager.post(new Runnable() {
            @Override public void run() { plusPager.smoothScrollTo(plusPage * pageWidth, 0); }
        });
        buildIndicator();
    }
    /** 面板动作统一入口：全部触发真实系统能力或真实到账/位置/媒体协议 */
    private void attachAction(String label) {
        closePlus();
        if (localConv && !"设置".equals(label) && !"扫一扫".equals(label) && !"收款码".equals(label)
                && !"名片".equals(label) && !"收藏".equals(label) && !"卡包".equals(label)) {
            toast("这是本机账本会话，请回到与好友的聊天页再使用"); return;
        }
        if ("相册".equals(label)) { pickImage(); return; }
        if ("拍摄".equals(label)) { takePhoto(); return; }
        if ("文件".equals(label)) { pickFile(); return; }
        if ("录音".equals(label)) { pickAudio(); return; }
        if ("视频文件".equals(label)) { pickVideo(); return; }
        if ("位置".equals(label)) { sendLocation(); return; }
        if ("语音".equals(label)) { pickAudio(); return; }
        if ("红包".equals(label)) { moneyDialog("发红包", true); return; }
        if ("礼物".equals(label)) { moneyDialog("送礼物", true); return; }
        if ("转账".equals(label)) { moneyDialog("转账", false); return; }
        if ("收款码".equals(label) || "名片".equals(label)) {
            Intent i = new Intent(this, QrActivity.class);
            if ("收款码".equals(label)) i.putExtra("title", "收款码（点「收款」输入金额）");
            startActivity(i); return;
        }
        if ("扫一扫".equals(label)) { startActivity(new Intent(this, ScanActivity.class)); return; }
        if ("收藏".equals(label)) { FeatureActivity.open(this, "favorites"); return; }
        if ("卡包".equals(label)) { FeatureActivity.open(this, "cards"); return; }
        if ("设置".equals(label)) { startActivity(new Intent(this, SettingsActivity.class)); return; }
        if ("视频通话".equals(label)) { startCall(com.yuel.app.net.YuelCall.K_VIDEO); return; }
        if ("语音通话".equals(label)) { startCall(com.yuel.app.net.YuelCall.K_VOICE); return; }
        if ("共享屏幕".equals(label)) { startCall(com.yuel.app.net.YuelCall.K_SCREEN); return; }
    }
    /** 发起真实局域网通话：校验对端可达 → UDP 邀请信令 → 全屏通话页（音频/摄像头/屏幕采集） */
    private void startCall(String kind) {
        YuelRepo r = YuelRepo.get(this);
        YuelModels.Conv cv = r.conv(convId);
        String peer = cv == null || cv.peerId == null ? "" : cv.peerId;
        if (peer.isEmpty() || peer.startsWith("u_")) {
            toast("这是本机账本会话，请回到与好友的聊天页再发起通话"); return; }
        String err = com.yuel.app.net.YuelCall.get().invite(this, peer, kind,
                cv == null || cv.name == null ? "" : cv.name);
        if (!err.isEmpty()) { toast(err); return; }
        Intent i = new Intent(this, CallActivity.class);
        i.putExtra("mode", "outgoing"); i.putExtra("kind", kind);
        startActivity(i);
    }

    /** 转账/红包：本机扣款 + 加密到账包，对端收到后自动入账 */
    private void moneyDialog(final String title, final boolean gift) {
        final LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dd(20), dd(10), dd(20), 0);
        final EditText amt = new EditText(this); amt.setHint("金额（元）");
        amt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amt.setTextColor(UiKit.text()); amt.setHintTextColor(UiKit.sub()); box.addView(amt);
        final EditText note = new EditText(this); note.setHint("对象 / 备注");
        note.setTextColor(UiKit.text()); note.setHintTextColor(UiKit.sub()); box.addView(note);
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(title + "（本机先扣款 · 对方领取后才到账）")
            .setView(box)
            .setPositiveButton("确认", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    double a = 0; try { a = Double.parseDouble(amt.getText().toString()); }
                    catch (Exception ignored) {}
                    if (a <= 0) { toast("金额无效"); return; }
                    String n = note.getText().toString().trim();
                    boolean ok = YuelRepo.get(ChatActivity.this).transfer(convId, a, n, gift);
                    toast(ok ? title + " ¥" + a + " 已发出，等待对方领取（24小时未领自动退还）"
                            : "发送失败，未扣款");
                    render();
                }
            }).setNegativeButton("取消", null).show();
    }
    private void takePhoto() {
        try {
            java.io.File dir = mediaDir();
            java.io.File out = new java.io.File(dir, "cam_" + System.currentTimeMillis() + ".jpg");
            cameraPath = out.getAbsolutePath();
            Uri u = FileProvider.getUriForFile(this, "com.yuel.yuel.fileprovider", out);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, u); i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i, 79);
        } catch (Throwable t) { toast("相机不可用，改用相册选图"); pickImage(); }
    }
    private void pickAudio() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("audio/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "选择录音"), 80);
        } catch (Throwable t) { toast("本机无音频选择器"); }
    }
    private void pickVideo() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("video/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "选择视频"), 81);
        } catch (Throwable t) { toast("本机无视频选择器"); }
    }
    private void pickFile() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("*/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "选择文件"), 82);
        } catch (Throwable t) { toast("本机无文件选择器"); }
    }
    /** 3.6.0 真实录音：MediaRecorder 录 AAC/M4A 到 App 私有目录 → TCP 字节流 + YEC 索引消息（type=2） */
    private void toggleVoice() {
        if (voiceRecorder != null) { stopVoice(true); return; }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 96);
            return;
        }
        try {
            voiceFile = new java.io.File(mediaDir(), "voice_" + System.currentTimeMillis() + ".m4a");
            voiceRecorder = new android.media.MediaRecorder();
            voiceRecorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC);
            voiceRecorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4);
            voiceRecorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC);
            voiceRecorder.setAudioSamplingRate(44100);
            voiceRecorder.setAudioEncodingBitRate(64000);
            voiceRecorder.setOutputFile(voiceFile.getAbsolutePath());
            voiceRecorder.prepare(); voiceRecorder.start();
            voiceStopOk = false;
            voiceStart = System.currentTimeMillis();
            toast("录音中…再点麦克风结束并发送");
            voiceHandler.postDelayed(new Runnable() {
                @Override public void run() { if (voiceRecorder != null) stopVoice(true); }
            }, 60000L); // 最长 60 秒自动结束，避免无限占用麦克风
        } catch (Throwable t) { stopVoice(false); toast("录音启动失败，请检查麦克风权限"); }
    }
    private void stopVoice(boolean send) {
        voiceHandler.removeCallbacksAndMessages(null);
        voiceStopOk = false;
        if (voiceRecorder != null) {
            // 3.9.0：MPEG_4/AAC 的 moov atom 只有 stop() 成功才写入；短于约 1 秒时 stop()
            // 常抛异常。旧代码把 stop/release 放同一个 try，异常时既没释放也没写全文件头，
            // 于是录出来的 m4a 本机和对方都「播放不了」。这里分开处理并只发有效文件。
            try { voiceRecorder.stop(); voiceStopOk = true; } catch (Throwable ignored) {}
            try { voiceRecorder.release(); } catch (Throwable ignored) {}
        }
        voiceRecorder = null;
        java.io.File f = voiceFile; voiceFile = null;
        if (send) {
            if (!voiceStopOk || f == null || !f.exists() || f.length() < 1024L) {
                // 太短或容器未写完：宁可提示重录，也不把坏文件发出去
                if (f != null && f.exists() && f.length() > 0) try { f.delete(); } catch (Throwable ignored) {}
                toast("录音太短或编码未完成，请按住稍长一点再发");
                return;
            }
            long sec = Math.max(1L, (System.currentTimeMillis() - voiceStart) / 1000L);
            boolean ok = YuelRepo.get(this).sendMedia(convId, f, 2, "语音 " + sec + "秒.m4a");
            toast(ok ? "语音已发送（" + sec + "秒 · 真实文件）" : "语音发送失败");
            render();
        }
    }

    /** 3.6.0 真实位置：先取缓存，缓存陈旧/为空时主动请求单次定位更新（12 秒超时兜底） */
    private android.location.LocationManager locManager;
    private android.location.LocationListener locListener;
    private Runnable locTimeout;
    private boolean locSent = false;
    private void sendLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION}, 95);
            return;
        }
        try {
            locManager = (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
            if (locManager == null) { toast("本机无定位服务"); return; }
            android.location.Location cached = bestCachedLocation(locManager);
            if (cached != null && System.currentTimeMillis() - cached.getTime() < 120000L) {
                publishLocation(cached); return;
            }
            String provider = locManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)
                    ? android.location.LocationManager.GPS_PROVIDER
                    : (locManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
                    ? android.location.LocationManager.NETWORK_PROVIDER : "");
            if (provider.isEmpty()) { toast("请先在系统中开启定位服务"); return; }
            toast("正在定位…（最多 12 秒）"); locSent = false;
            final android.location.LocationManager lm = locManager;
            locListener = new android.location.LocationListener() {
                @Override public void onLocationChanged(android.location.Location l) {
                    if (locSent) return;
                    locSent = true;
                    try { lm.removeUpdates(this); } catch (Throwable ignored) {}
                    if (locTimeout != null) voiceHandler.removeCallbacks(locTimeout);
                    publishLocation(l);
                }
                @Override public void onStatusChanged(String p, int st, android.os.Bundle e) {}
                @Override public void onProviderEnabled(String p) {}
                @Override public void onProviderDisabled(String p) {}
            };
            if (cached != null) publishLocation(cached); // 有旧缓存先发一版，避免用户干等
            lm.requestLocationUpdates(provider, 0L, 0f, locListener,
                    android.os.Looper.getMainLooper());
            locTimeout = new Runnable() {
                @Override public void run() {
                    try { if (locListener != null) lm.removeUpdates(locListener); } catch (Throwable ignored) {}
                    if (!locSent) toast("定位超时，请到开阔处或开启 GPS 后重试");
                }
            };
            voiceHandler.postDelayed(locTimeout, 12000L);
        } catch (Throwable t) { toast("定位不可用"); }
    }
    private android.location.Location bestCachedLocation(android.location.LocationManager lm) {
        android.location.Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                android.location.Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (Throwable ignored) {}
        return best;
    }
    private void publishLocation(android.location.Location loc) {
        boolean ok = YuelRepo.get(this).sendLocationMsg(convId,
                loc.getLatitude(), loc.getLongitude(), loc.getAccuracy());
        toast(ok ? "已发送真实位置" : "位置发送失败");
        render();
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (g == null || g.length == 0 || g[0] != PackageManager.PERMISSION_GRANTED) return;
        if (r == 95) sendLocation();
        else if (r == 96) toggleVoice();
    }
    private java.io.File mediaDir() {
        java.io.File dir = new java.io.File(getFilesDir(), "yuel_media");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }
    private String displayName(Uri u, String fallback) {
        try {
            android.database.Cursor c = getContentResolver().query(u, null, null, null, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) {
                        int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        if (i >= 0) { String n = c.getString(i); if (n != null && !n.isEmpty()) return n; }
                    }
                } finally { c.close(); }
            }
        } catch (Throwable ignored) {}
        return fallback;
    }
    /** Uri → App 私有 yuel_media 真实落盘 → TCP 字节流 + YEC 索引消息 */
    private void sendUri(Uri u, String prefix, String ext) {
        try {
            String name = displayName(u, prefix + System.currentTimeMillis() + ext);
            java.io.File out = new java.io.File(mediaDir(),
                    prefix + System.currentTimeMillis() + "_" + name.replace('/', '_'));
            java.io.InputStream in = getContentResolver().openInputStream(u);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) fo.write(b, 0, n);
            fo.close(); in.close();
            // 3.6.0：音频走语音气泡（type=2），视频/其它走文件卡片（type=3）
            int kind = ".audio".equals(ext) || (name != null && (name.endsWith(".m4a")
                    || name.endsWith(".mp3") || name.endsWith(".aac") || name.endsWith(".wav"))) ? 2 : 3;
            boolean ok = YuelRepo.get(this).sendMedia(convId, out, kind, name);
            toast(ok ? "已发送 " + name + "（真实文件）" : "发送失败"); render();
        } catch (Throwable t) { toast("读取文件失败"); }
    }
    @Override public void onBackPressed() {
        UiKit.stopAudio();
        if (plusPanel != null && plusPanel.getVisibility() == View.VISIBLE) { closePlus(); return; }
        super.onBackPressed();
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "选择图片"), 78);
    }
    /** 图片落到 yuel_media 后：真实 TCP 字节流 + YEC 索引消息，对端能解码出真图 */
    private void sendPickedImage(android.net.Uri u) {
        try {
            String name = displayName(u, "img_" + System.currentTimeMillis() + ".jpg");
            java.io.File out = new java.io.File(mediaDir(),
                    "img_" + System.currentTimeMillis() + "_" + name.replace('/', '_'));
            java.io.InputStream in = getContentResolver().openInputStream(u);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) fo.write(b, 0, n);
            fo.close(); in.close();
            boolean ok = YuelRepo.get(this).sendMedia(convId, out, 1, name);
            toast(ok ? "图片已发送（真实文件）" : "发送图片失败"); render();
        } catch (Throwable t) { toast("发送图片失败"); }
    }

    /** 会话操作：真实查看/清记录/删会话 */
    private void more() {
        final YuelRepo r = YuelRepo.get(this);
        final YuelModels.Conv cv = r.conv(convId);
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(cv == null ? "会话" : cv.name)
            .setItems(new String[]{"会话信息", "清空聊天记录", "删除会话",
                    "清空本机账本记录（仅本会话）"},
                new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) {
                            YuelModels.Peer peer = null;
                            if (cv != null && cv.peerId != null)
                                for (YuelModels.Peer p : r.activePeers())
                                    if (p.id.equals(cv.peerId)) { peer = p; break; }
                            new androidx.appcompat.app.AlertDialog.Builder(ChatActivity.this)
                                .setTitle("会话信息")
                                .setMessage("名称：" + (cv == null ? convId : cv.name)
                                        + "\n类型：" + (cv == null || cv.kind == 0 ? "单聊"
                                            : cv.kind == 1 ? "群聊" : "频道")
                                        + "\n消息：" + r.db().messages(convId).size() + " 条"
                                        + "\n对端：" + (cv == null || cv.peerId == null ? "无" : cv.peerId)
                                        + (peer == null ? "" : "\n在线 IP：" + peer.ip
                                            + "\n心跳：" + (System.currentTimeMillis() - peer.lastSeen) / 1000L + " 秒前"))
                                .setPositiveButton("关闭", null).show();
                        } else if (w == 1) {
                            r.db().exec("DELETE FROM messages WHERE conv_id=?", convId);
                            r.db().exec("UPDATE conversations SET badge=0,summary='' WHERE id=?", convId);
                            YuelBus.get().post("message"); render(); toast("已清空");
                        } else if (w == 2) {
                            r.deleteConv(convId); finish(); toast("已删除会话");
                        } else {
                            // 3.9.0 收付款记录是本机账本会话，历史「本地记录」可一键清理
                            r.db().exec("DELETE FROM messages WHERE conv_id=? AND local<>0", convId);
                            YuelBus.get().post("message"); render(); toast("已清空本机账本记录");
                        }
                    }
                }).show();
    }
    private void forward(final String body) {
        final java.util.List<YuelModels.Conv> cs = YuelRepo.get(this).db().convs(0);
        String[] names = new String[cs.size()];
        for (int i = 0; i < cs.size(); i++) names[i] = cs.get(i).name;
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("转发到")
            .setItems(names, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    YuelRepo.get(ChatActivity.this).send(cs.get(w).id, body, 0);
                    toast("已转发");
                }
            }).show();
    }
    protected void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
    }
}
