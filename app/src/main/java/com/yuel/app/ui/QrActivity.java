package com.yuel.app.ui;

import android.content.ClipboardManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelQr;

/** 二维码系统：名片 / 收款 / 频道邀请 / 文本码 四类真实生成，可保存相册与复制内容。 */
public final class QrActivity extends AppCompatActivity {
    private LinearLayout root;
    private LinearLayout card;
    private TextView desc;
    private String content;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 24), UiKit.dp(this, 20), UiKit.dp(this, 20));
        YuelRepo r = YuelRepo.get(this);
        content = getIntent().getStringExtra("content");
        if (content == null) content = "YUEL:ADD:" + r.selfId() + ":" + r.selfName();
        TextView t = UiKit.text(this, getIntent().getStringExtra("title") == null
                ? "我的 YUEL 二维码" : getIntent().getStringExtra("title"), 20, UiKit.text(), true);
        t.setPadding(0, 0, 0, UiKit.dp(this, 14)); root.addView(t);
        LinearLayout types = new LinearLayout(this); types.setOrientation(LinearLayout.HORIZONTAL);
        types.addView(typeBtn("名片", "YUEL:ADD:" + r.selfId() + ":" + r.selfName(), "我的名片"));
        types.addView(typeBtn("收款", null, "收款码"));
        types.addView(typeBtn("频道", null, "频道邀请"));
        types.addView(typeBtn("文本", null, "文本码"));
        root.addView(types);
        card = UiKit.card(this);
        card.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 16), UiKit.dp(this, 16), UiKit.dp(this, 16));
        root.addView(card);
        desc = UiKit.text(this, "", 12, UiKit.sub(), false);
        desc.setPadding(0, UiKit.dp(this, 16), 0, UiKit.dp(this, 16)); root.addView(desc);
        TextView save = UiKit.button(this, "保存二维码到相册", UiKit.green());
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Bitmap bm = YuelQr.encode(content, 660);
                toast(YuelQr.saveToAlbum(QrActivity.this, bm, "YUEL_" + System.currentTimeMillis())
                        ? "已保存到 相册/Pictures/YUEL" : "保存失败，检查存储权限");
            }
        });
        root.addView(save);
        TextView copy = UiKit.button(this, "复制二维码内容", UiKit.brand());
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setText(content); toast("已复制"); }
                catch (Throwable ignored) {}
            }
        });
        root.addView(copy);
        TextView back = UiKit.button(this, "返回", UiKit.brand());
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        root.addView(back);
        setContentView(root);
        render();
    }
    private TextView typeBtn(final String label, final String fixed, final String title) {
        TextView b = UiKit.chip(this, label);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.rightMargin = UiKit.dp(this, 6); b.setLayoutParams(p);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (fixed != null) { content = fixed; render(); return; }
                askText(title);
            }
        });
        return b;
    }
    private void askText(final String title) {
        final EditText e = new EditText(this); e.setTextColor(UiKit.text());
        e.setHint("收款" .equals(title) ? "金额" : "内容");
        e.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 10), UiKit.dp(this, 20), 0);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title).setView(e)
            .setPositiveButton("生成", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    String x = e.getText().toString().trim();
                    YuelRepo r = YuelRepo.get(QrActivity.this);
                    if ("收款码".equals(title)) {
                        double a = 0; try { a = Double.parseDouble(x); } catch (Exception ignored) {}
                        if (a <= 0) { toast("金额无效"); return; }
                        content = "YUEL:PAY:" + a + ":" + r.selfName();
                    } else if ("频道邀请".equals(title)) {
                        content = "YUEL:JOIN:" + (x.isEmpty() ? "新频道" : x);
                    } else {
                        content = "YUEL:MSG:" + x;
                    }
                    render();
                }
            }).setNegativeButton("取消", null).show();
    }
    private void render() {
        card.removeAllViews();
        Bitmap bm = YuelQr.encode(content, 660);
        ImageView iv = new ImageView(this);
        if (bm != null) iv.setImageBitmap(bm);
        card.addView(iv, new LinearLayout.LayoutParams(-1, UiKit.dp(this, 260)));
        desc.setText("对端用「扫一扫」识别即可添加 / 收款 / 加入\n" + content);
    }
    private void toast(String s) { try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
