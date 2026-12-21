package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 真实本地账本：收付款码（ZXing）+ 付款/收款落 SQLite wallet 表。 */
public final class WalletActivity extends AppCompatActivity {
    private LinearLayout box;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 20), UiKit.dp(this, 16), UiKit.dp(this, 16));
        root.addView(UiKit.text(this, "收付款 · 本地账本", 18, UiKit.text(), true));
        final EditText amt = new EditText(this); amt.setHint("金额"); amt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amt.setTextColor(UiKit.text()); root.addView(amt);
        final EditText to = new EditText(this); to.setHint("对象 / 备注"); to.setTextColor(UiKit.text()); root.addView(to);
        TextView pay = UiKit.button(this, "付款（记账）", UiKit.brand());
        pay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                double a = parse(amt.getText().toString());
                YuelRepo r = YuelRepo.get(WalletActivity.this);
                r.pay("付款 · " + to.getText().toString().trim(), a, to.getText().toString().trim());
                r.insertLocalMessage(r.findOrCreateConv("u_wallet", "收付款记录", 0), "付款 ¥" + a, 0);
                render();
            }
        });
        root.addView(pay);
        TextView qr = UiKit.button(this, "生成收款码", UiKit.green());
        qr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                double a = parse(amt.getText().toString());
                YuelRepo r = YuelRepo.get(WalletActivity.this);
                Intent i = new Intent(WalletActivity.this, QrActivity.class);
                i.putExtra("title", "收款码 ¥" + a);
                i.putExtra("content", "YUEL:PAY:" + a + ":" + r.selfName());
                startActivity(i);
            }
        });
        root.addView(qr);
        box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); root.addView(box);
        setContentView(root);
        render();
    }
    private static double parse(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 0; } }
    private void render() {
        box.removeAllViews();
        YuelRepo r = YuelRepo.get(this);
        LinearLayout head = UiKit.card(this);
        head.addView(UiKit.text(this, String.format(Locale.CHINA, "余额 ¥%.2f", r.balance()), 22, UiKit.brand(), true));
        box.addView(head);
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "账本（SQLite 真实记录）", 14, UiKit.text(), true));
        List<YuelModels.WalletEntry> ws = r.db().wallet();
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        for (YuelModels.WalletEntry w : ws)
            c.addView(UiKit.text(this, f.format(new Date(w.ts)) + "  " + w.title
                    + "  " + (w.amount >= 0 ? "+" : "") + String.format(Locale.CHINA, "%.2f", w.amount), 12, UiKit.sub(), false));
        if (ws.isEmpty()) c.addView(UiKit.text(this, "暂无流水", 12, UiKit.sub(), false));
        box.addView(c);
    }
}
