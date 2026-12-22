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
        findViewById(R.id.btn_send).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = input.getText().toString().trim();
                if (s.isEmpty()) { toast("输入点内容吧"); return; }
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
            YuelRepo.get(this).send(convId, "🖼 拍照 | " + cameraPath, 1);
            toast("照片已发送"); render();
        }
        if (req == 80 && res == RESULT_OK && data != null && data.getData() != null)
            sendUri(data.getData(), "voice_", ".audio", 3);
        if (req == 81 && res == RESULT_OK && data != null && data.getData() != null)
            sendUri(data.getData(), "video_", ".mp4", 3);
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
        updateState();
    }
    @Override protected void onPause() { YuelRepo.setActiveConv(""); super.onPause(); }
    @Override protected void onDestroy() { YuelRepo.setActiveConv(""); YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { render(); }

    /** 顶部状态：按局域网对端/联系人在线状态真实显示 */
    private void updateState() {
        if (state == null) return;
        YuelRepo r = YuelRepo.get(this);
        YuelModels.Conv cv = r.conv(convId);
        String pid = cv == null ? "" : (cv.peerId == null ? "" : cv.peerId);
        boolean found = false;
        for (YuelModels.Peer p : r.db().peers()) if (p.id.equals(pid)) found = true;
        state.setText(found ? "在线 · 局域网可达" : cv != null && cv.kind == 2 ? "频道广播中" : "等待对方上线");
        state.setTextColor(found ? 0xFF07C160 : UiKit.sub());
    }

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
            LinearLayout row = UiKit.bubble(this, m.mine == 1, m.type, m.body, 1, m.delivered == 1);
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

    // ---------- 2.9.0 加号扩展面板（对应参考图）：横向两页 + 页码指示 + 全部接真实能力 ----------
    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable rnd(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dd(r)); return d;
    }
    private void setupPlusPanel() {
        plusPanel = findViewById(R.id.plus_panel);
        plusPager = findViewById(R.id.plus_pager);
        plusIndicator = findViewById(R.id.plus_indicator);
        if (plusPanel == null || plusPager == null) return;
        pageWidth = getResources().getDisplayMetrics().widthPixels;
        LinearLayout pages = new LinearLayout(this); pages.setOrientation(LinearLayout.HORIZONTAL);
        pages.addView(pageOne(), new LinearLayout.LayoutParams(pageWidth, -2));
        pages.addView(pageTwo(), new LinearLayout.LayoutParams(pageWidth, -2));
        plusPager.addView(pages);
        buildIndicator();
    }
    private void buildIndicator() {
        if (plusIndicator == null) return;
        plusIndicator.removeAllViews();
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            View seg = new View(this);
            seg.setBackground(rnd(i == plusPage ? UiKit.brand() : UiKit.line(), 999));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dd(i == plusPage ? 18 : 8), dd(4));
            p.leftMargin = dd(3); p.rightMargin = dd(3); seg.setLayoutParams(p);
            seg.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { goPlusPage(idx); }
            });
            plusIndicator.addView(seg);
        }
    }
    private void togglePlus() {
        if (plusPanel == null) return;
        if (plusPanel.getVisibility() == View.VISIBLE) { closePlus(); return; }
        plusPanel.setVisibility(View.VISIBLE);
        goPlusPage(0);
        try { input.clearFocus(); } catch (Throwable ignored) {}
    }
    private void closePlus() { if (plusPanel != null) plusPanel.setVisibility(View.GONE); }
    private void goPlusPage(int p) {
        plusPage = p;
        if (plusPager != null) plusPager.post(new Runnable() {
            @Override public void run() { plusPager.smoothScrollTo(plusPage * pageWidth, 0); }
        });
        buildIndicator();
    }
    /** 第一页：4 张大圆角功能卡 + 快捷添加行 */
    private LinearLayout pageOne() {
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dd(12), dd(4), dd(12), dd(4));
        final String[] names = {"相录", "拍摄", "语音通话", "位置"};
        final int[] icons = {R.drawable.ic_attach_album, R.drawable.ic_attach_camera,
                R.drawable.ic_attach_phone, R.drawable.ic_attach_pin};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            row.addView(panelCard(names[i], icons[i], new View.OnClickListener() {
                @Override public void onClick(View v) { attachAction(names[idx]); }
            }));
        }
        page.addView(row, new LinearLayout.LayoutParams(-1, -2));
        // 快捷行：宽胶囊 + 两个 "+" 圆钮（真实跳第二页 / 打开自定义）
        LinearLayout quick = new LinearLayout(this); quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setGravity(Gravity.CENTER_VERTICAL);
        quick.setPadding(dd(14), dd(10), dd(14), dd(4));
        TextView wide = UiKit.text(this, "更多功能 · 左右滑动切换", 12, UiKit.sub(), false);
        wide.setBackground(rnd(UiKit.surface2(), 14));
        wide.setPadding(dd(14), dd(12), dd(14), dd(12));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1f); wide.setLayoutParams(wp);
        wide.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goPlusPage(1); }
        });
        quick.addView(wide);
        for (int k = 0; k < 2; k++) {
            TextView circle = UiKit.text(this, "+", 20, UiKit.text(), false);
            GradientDrawable cd = rnd(UiKit.surface(), 999);
            cd.setStroke(Math.max(1, dd(1)), 0xFFB8C0CE); circle.setBackground(cd);
            circle.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dd(40), dd(40));
            cp.leftMargin = dd(8); circle.setLayoutParams(cp);
            circle.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { goPlusPage(1); }
            });
            quick.addView(circle);
        }
        page.addView(quick, new LinearLayout.LayoutParams(-1, -2));
        return page;
    }
    /** 第二页：2 行 × 4 列网格，带竖分隔线 */
    private LinearLayout pageTwo() {
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        final String[] names = {"相册", "相机", "文件", "红包", "转账", "位置", "语音", "视频"};
        final int[] icons = {R.drawable.ic_attach_album, R.drawable.ic_attach_camera,
                R.drawable.ic_attach_file, R.drawable.ic_attach_hongbao,
                R.drawable.ic_attach_transfer, R.drawable.ic_attach_pin,
                R.drawable.ic_attach_mic, R.drawable.ic_attach_video};
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dd(8), dd(6), dd(8), dd(6));
            for (int c = 0; c < 4; c++) {
                final int idx = r * 4 + c;
                row.addView(panelGrid(names[idx], icons[idx], new View.OnClickListener() {
                    @Override public void onClick(View v) { attachAction(names[idx]); }
                }));
                if (c < 3) {
                    View div = new View(this); div.setBackgroundColor(UiKit.line());
                    row.addView(div, new LinearLayout.LayoutParams(Math.max(1, dd(1)), -1));
                }
            }
            page.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        return page;
    }
    private LinearLayout panelCard(String label, int icon, View.OnClickListener l) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER); v.setBackground(rnd(UiKit.surface2(), 14));
        v.setPadding(dd(8), dd(16), dd(8), dd(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dd(5), dd(4), dd(5), dd(4)); v.setLayoutParams(lp);
        ImageView iv = new ImageView(this); iv.setImageResource(icon);
        v.addView(iv, new LinearLayout.LayoutParams(dd(34), dd(34)));
        TextView t = UiKit.text(this, label, 12, UiKit.text(), false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dd(10); t.setLayoutParams(tp); v.addView(t);
        v.setOnClickListener(l); return v;
    }
    private LinearLayout panelGrid(String label, int icon, View.OnClickListener l) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER); v.setPadding(dd(2), dd(8), dd(2), dd(8));
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView iv = new ImageView(this); iv.setImageResource(icon);
        v.addView(iv, new LinearLayout.LayoutParams(dd(30), dd(30)));
        TextView t = UiKit.text(this, label, 12, UiKit.text(), false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dd(8); t.setLayoutParams(tp); v.addView(t);
        v.setOnClickListener(l); return v;
    }
    /** 面板动作统一入口：每个入口都触发真实系统能力或真实本地账本/位置数据 */
    private void attachAction(String label) {
        closePlus();
        if ("相录".equals(label) || "相册".equals(label)) { pickImage(); return; }
        if ("拍摄".equals(label) || "相机".equals(label)) { takePhoto(); return; }
        if ("文件".equals(label)) { startActivity(new Intent(this, TransferActivity.class)); return; }
        if ("位置".equals(label)) { sendLocation(); return; }
        if ("语音".equals(label)) { pickAudio(); return; }
        if ("视频".equals(label)) { pickVideo(); return; }
        if ("红包".equals(label)) { moneyDialog("发红包", "红包 · "); return; }
        if ("转账".equals(label)) { moneyDialog("转账", "转账 · "); return; }
        if ("语音通话".equals(label)) {
            new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("语音通话")
                .setMessage("当前版本用 YEC 加密文本链路承载消息，真语音通话未启用。\n"
                        + "可查看链路诊断确认双链路状态，或用「语音」发送真实录音文件。")
                .setPositiveButton("链路诊断", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        FeatureActivity.open(ChatActivity.this, "diagnostics");
                    }
                }).setNegativeButton("关闭", null).show();
        }
    }
    private void moneyDialog(final String title, final String prefix) {
        final LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dd(20), dd(10), dd(20), 0);
        final EditText amt = new EditText(this); amt.setHint("金额（元）");
        amt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amt.setTextColor(UiKit.text()); amt.setHintTextColor(UiKit.sub()); box.addView(amt);
        final EditText note = new EditText(this); note.setHint("对象 / 备注");
        note.setTextColor(UiKit.text()); note.setHintTextColor(UiKit.sub()); box.addView(note);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title + "（本地账本记账）")
            .setView(box)
            .setPositiveButton("确认", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    double a = 0; try { a = Double.parseDouble(amt.getText().toString()); }
                    catch (Exception ignored) {}
                    if (a <= 0) { toast("金额无效"); return; }
                    String n = note.getText().toString().trim();
                    YuelRepo r = YuelRepo.get(ChatActivity.this);
                    String t = prefix + (n.isEmpty() ? "未备注" : n);
                    r.pay(t, a, n);
                    r.insertLocalMessage(r.findOrCreateConv("u_wallet", "收付款记录", 0),
                            title + " ¥" + a + (n.isEmpty() ? "" : "（" + n + "）"), 0);
                    toast(title + " ¥" + a + " 已记入本地账本");
                }
            }).setNegativeButton("取消", null).show();
    }
    private void takePhoto() {
        try {
            java.io.File dir = new java.io.File(getFilesDir(), "yuel_images");
            if (!dir.exists()) dir.mkdirs();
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
    /** 真实位置：LocationManager 上次定位，走系统权限，不做假坐标 */
    private void sendLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION}, 95);
            return;
        }
        try {
            android.location.LocationManager lm =
                    (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
            android.location.Location loc = null;
            if (lm != null) {
                for (String p : lm.getProviders(true)) {
                    android.location.Location l = lm.getLastKnownLocation(p);
                    if (l != null && (loc == null || l.getTime() > loc.getTime())) loc = l;
                }
            }
            if (loc == null) { toast("暂无定位缓存，请开启定位后重试"); return; }
            String body = "[位置] " + String.format(Locale.CHINA, "%.6f, %.6f",
                    loc.getLatitude(), loc.getLongitude())
                    + " · 精度 " + (int) loc.getAccuracy() + "m";
            YuelRepo.get(this).send(convId, body, 0);
            toast("已发送真实位置"); render();
        } catch (Throwable t) { toast("定位不可用"); }
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == 95 && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) sendLocation();
    }
    /** Uri → App 私有目录真实落盘，再按既有文件/图片/语音协议发送 */
    private void sendUri(Uri u, String prefix, String ext, int type) {
        try {
            java.io.File dir = new java.io.File(getFilesDir(), "yuel_files");
            if (!dir.exists()) dir.mkdirs();
            java.io.File out = new java.io.File(dir, prefix + System.currentTimeMillis() + ext);
            java.io.InputStream in = getContentResolver().openInputStream(u);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) fo.write(b, 0, n);
            fo.close(); in.close();
            YuelRepo.get(this).send(convId, (type == 1 ? "🖼 " : "📎 ") + out.getName()
                    + " | " + out.getAbsolutePath(), type);
            toast("已发送 " + out.getName()); render();
        } catch (Throwable t) { toast("读取文件失败"); }
    }
    @Override public void onBackPressed() {
        if (plusPanel != null && plusPanel.getVisibility() == View.VISIBLE) { closePlus(); return; }
        super.onBackPressed();
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "选择图片"), 78);
    }
    /** 图片落到私有目录后按既有 YEC 图片消息协议发送（缩略图来自真实文件） */
    private void sendPickedImage(android.net.Uri u) {
        try {
            java.io.File dir = new java.io.File(getFilesDir(), "yuel_images");
            if (!dir.exists()) dir.mkdirs();
            String name = "img_" + System.currentTimeMillis() + ".jpg";
            java.io.File out = new java.io.File(dir, name);
            java.io.InputStream in = getContentResolver().openInputStream(u);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) fo.write(b, 0, n);
            fo.close(); in.close();
            YuelRepo.get(this).send(convId, "🖼 " + name + " | " + out.getAbsolutePath(), 1);
            toast("图片消息已通过 YEC 加密发送"); render();
        } catch (Throwable t) { toast("发送图片失败"); }
    }

    /** 会话操作：真实查看/清记录/删会话 */
    private void more() {
        final YuelRepo r = YuelRepo.get(this);
        final YuelModels.Conv cv = r.conv(convId);
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(cv == null ? "会话" : cv.name)
            .setItems(new String[]{"会话信息", "清空聊天记录", "删除会话"},
                new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) {
                            toast("会话 " + (cv == null ? convId : cv.name)
                                    + " · 类型 " + (cv == null ? 0 : cv.kind)
                                    + " · 消息 " + r.db().messages(convId).size() + " 条");
                        } else if (w == 1) {
                            r.db().exec("DELETE FROM messages WHERE conv_id=?", convId);
                            r.db().exec("UPDATE conversations SET badge=0,summary='' WHERE id=?", convId);
                            YuelBus.get().post("message"); render(); toast("已清空");
                        } else {
                            r.deleteConv(convId); finish(); toast("已删除会话");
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
