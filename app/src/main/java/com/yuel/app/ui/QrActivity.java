package com.yuel.app.ui;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelQr;

/** 真实二维码名片 / 收款码：ZXing core 现场编码。 */
public final class QrActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 24), UiKit.dp(this, 20), UiKit.dp(this, 20));
        String title = getIntent().getStringExtra("title");
        if (title == null) title = "我的 YUEL 二维码";
        String content = getIntent().getStringExtra("content");
        if (content == null) {
            YuelRepo r = YuelRepo.get(this);
            content = "YUEL:ADD:" + r.selfId() + ":" + r.selfName();
        }
        TextView t = UiKit.text(this, title, 20, UiKit.text(), true);
        t.setPadding(0, 0, 0, UiKit.dp(this, 18)); root.addView(t);
        Bitmap bm = YuelQr.encode(content, 660);
        ImageView iv = new ImageView(this);
        if (bm != null) iv.setImageBitmap(bm);
        LinearLayout card = UiKit.card(this);
        card.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 16), UiKit.dp(this, 16), UiKit.dp(this, 16));
        card.addView(iv, new LinearLayout.LayoutParams(-1, UiKit.dp(this, 260)));
        root.addView(card);
        TextView d = UiKit.text(this, "对端用「扫一扫」识别即可添加 / 收款\n" + content, 12, UiKit.sub(), false);
        d.setPadding(0, UiKit.dp(this, 16), 0, UiKit.dp(this, 16)); root.addView(d);
        TextView back = UiKit.button(this, "返回", UiKit.brand());
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        root.addView(back);
        setContentView(root);
    }
}
