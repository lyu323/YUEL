package com.yuel.app.ui;

import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelQr;
import com.yuel.app.net.YuelRouter;

/** 2.9.0 二维码系统页：名片 / 收款（带签名）/ 频道邀请 / 文本码 / 卡券五类真实生成，
 *  支持保存相册、复制内容、系统分享、跳转扫一扫与扫码记录；全部走统一 ZXing 编解码与路由。 */
public final class QrActivity extends AppCompatActivity {
    private LinearLayout card, descBox;
    private TextView desc, titleView;
    private String content, title = "我的 YUEL 二维码";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        final YuelRepo r = YuelRepo.get(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.bg());
        root.setPadding(dp(18), dp(8), dp(18), dp(24));
        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(10), 0, dp(14));
        ImageView back = new ImageView(this); back.setImageResource(R.drawable.ic_back);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        top.addView(back);
        titleView = UiKit.text(this, title, 20, UiKit.text(), true);
        titleView.setGravity(Gravity.CENTER);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); top.addView(titleView);
        ImageView scan = new ImageView(this); scan.setImageResource(R.drawable.ic_feat_scan);
        scan.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
        scan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(QrActivity.this, ScanActivity.class)); }
        });
        top.addView(scan);
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        content = getIntent().getStringExtra("content");
        if (content == null || content.isEmpty()) content = "YUEL:ADD:" + r.selfId() + ":" + r.selfName();
        String t = getIntent().getStringExtra("title");
        if (t != null && !t.isEmpty()) { title = t; titleView.setText(title); }

        // 五类协议切换
        LinearLayout types = new LinearLayout(this); types.setOrientation(LinearLayout.HORIZONTAL);
        final String[] names = {"名片", "收款", "频道", "文本", "卡券"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView btn = UiKit.text(this, names[i], 13, i == 0 ? 0xFFFFFFFF : UiKit.text(), i == 0);
            btn.setBackground(rnd(i == 0 ? UiKit.brand() : UiKit.surface(), 999));
            btn.setGravity(Gravity.CENTER); btn.setPadding(dp(8), dp(9), dp(8), dp(9));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            p.rightMargin = dp(6); btn.setLayoutParams(p);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { onType(idx); }
            });
            types.addView(btn);
        }
        root.addView(types, new LinearLayout.LayoutParams(-1, -2));
        root.addView(UiKit.gap(this, 14));

        card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable cd = rnd(UiKit.surface(), 18);
        cd.setStroke(Math.max(1, dp(1)), UiKit.line()); card.setBackground(cd);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        root.addView(card, new LinearLayout.LayoutParams(-1, -2));

        descBox = new LinearLayout(this); descBox.setOrientation(LinearLayout.VERTICAL);
        descBox.setPadding(dp(4), dp(14), dp(4), dp(14));
        desc = UiKit.text(this, "", 12, UiKit.sub(), false);
        descBox.addView(desc);
        root.addView(descBox);

        root.addView(actionBtn("保存二维码到相册", UiKit.brand(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                Bitmap bm = YuelQr.encodeStyled(content, 660, 0xFF10141C, 0xFFFFFFFF);
                toast(YuelQr.saveToAlbum(QrActivity.this, bm, "YUEL_" + System.currentTimeMillis())
                        ? "已保存到 相册/Pictures/YUEL" : "保存失败，检查存储权限");
            }
        }));
        root.addView(actionBtn("复制二维码内容", UiKit.green(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setText(content); toast("已复制"); }
                catch (Throwable ignored) {}
            }
        }));
        root.addView(actionBtn("分享二维码内容", 0xFF9B6BFF, new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TEXT, content);
                    startActivity(Intent.createChooser(i, "分享 YUEL 二维码"));
                } catch (Throwable ignored) { toast("分享不可用"); }
            }
        }));
        root.addView(actionBtn("查看扫码记录", UiKit.sub(), new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(QrActivity.this, "scans"); }
        }));
        setContentView(root);
        render();
    }
    private int dp(int v) { return UiKit.dp(this, v); }
    private GradientDrawable rnd(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(r)); return d;
    }
    private TextView actionBtn(String s, int color, View.OnClickListener l) {
        TextView t = UiKit.text(this, s, 14, 0xFFFFFFFF, true);
        t.setBackground(rnd(color, 14)); t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(10); t.setLayoutParams(p); t.setOnClickListener(l); return t;
    }
    private void onType(int idx) {
        final YuelRepo r = YuelRepo.get(this);
        if (idx == 0) {
            content = "YUEL:ADD:" + r.selfId() + ":" + r.selfName();
            title = "我的名片"; render(); return;
        }
        final EditText e = new EditText(this);
        e.setHint(idx == 1 ? "收款金额（元）" : idx == 2 ? "频道名称 / 已有频道 ID"
                : idx == 3 ? "文本内容" : "卡券名称");
        e.setTextColor(UiKit.text()); e.setHintTextColor(UiKit.sub());
        e.setPadding(dp(20), dp(10), dp(20), 0);
        final String[] labels = {"", "收款码", "频道邀请", "文本码", "卡券"};
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(labels[idx]).setView(e)
            .setPositiveButton("生成", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    String x = e.getText().toString().trim();
                    if (idx == 1) {
                        double a = 0; try { a = Double.parseDouble(x); } catch (Exception ignored) {}
                        if (a <= 0) { toast("金额无效"); return; }
                        content = YuelQr.signedPay(a, r.selfName());
                        title = "收款码 ¥" + a;
                    } else if (idx == 2) {
                        String n = x.isEmpty() ? "新频道" : x;
                        content = "YUEL:JOIN:" + (n.startsWith("c_") || n.startsWith("ch_") ? n : "")
                                + ":" + n;
                        title = "频道邀请";
                    } else if (idx == 3) {
                        content = "YUEL:MSG:" + x; title = "文本码";
                    } else {
                        String n = x.isEmpty() ? "扫码卡券" : x;
                        content = "YUEL:CARD:" + n + ":YUEL" + System.currentTimeMillis();
                        title = "卡券";
                    }
                    titleView.setText(title); render();
                }
            }).setNegativeButton("取消", null).show();
    }
    private void render() {
        card.removeAllViews();
        Bitmap bm = YuelQr.encodeStyled(content, 660, 0xFF10141C, 0xFFFFFFFF);
        ImageView iv = new ImageView(this);
        if (bm != null) iv.setImageBitmap(bm);
        card.addView(iv, new LinearLayout.LayoutParams(-1, dp(250)));
        String kind = YuelQr.kindOf(content);
        String verify = "pay".equals(kind) ? " · 签名" + (YuelQr.verifyPay(content) ? "有效" : "无效") : "";
        desc.setText("协议 " + kind + " · " + YuelRouter.protocolList() + "\n" + content + verify
                + "\n对端用「扫一扫」识别即可添加 / 收款 / 加入 / 收录（同码 10 分钟内幂等）");
    }
    private void toast(String s) { try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
