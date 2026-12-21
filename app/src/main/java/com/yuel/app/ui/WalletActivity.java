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
import com.yuel.app.net.YuelQr;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 钱包系统：本地账本 + 付款/收款 + 收款码生成 + 扫码付款 + 流水删除 + 收支统计。 */
public final class WalletActivity extends AppCompatActivity implements com.yuel.app.data.YuelBus.Listener {
    private LinearLayout box;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 20), UiKit.dp(this, 16), UiKit.dp(this, 16));
        root.addView(UiKit.text(this, "收付款 · 本地账本", 18, UiKit.text(), true));
        final EditText amt = new EditText(this); amt.setHint("金额");
        amt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amt.setTextColor(UiKit.text()); root.addView(amt);
        final EditText to = new EditText(this); to.setHint("对象 / 备注"); to.setTextColor(UiKit.text()); root.addView(to);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        TextView pay = UiKit.button(this, "付款", UiKit.brand());
        pay.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        pay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { book(false, amt, to); }
        });
        row.addView(pay);
        TextView recv = UiKit.button(this, "收款", UiKit.green());
        recv.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        recv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { book(true, amt, to); }
        });
        row.addView(recv);
        TextView top = UiKit.button(this, "充值", UiKit.brand());
        top.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        top.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { recharge(); }
        });
        row.addView(top);
        root.addView(row);
        TextView qr = UiKit.button(this, "生成收款码", UiKit.brand());
        qr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                double a = parse(amt.getText().toString());
                YuelRepo r = YuelRepo.get(WalletActivity.this);
                Intent i = new Intent(WalletActivity.this, QrActivity.class);
                i.putExtra("title", a > 0 ? "收款码 ¥" + a : "收款码");
                i.putExtra("content", "YUEL:PAY:" + (a > 0 ? a : 0) + ":" + r.selfName());
                startActivity(i);
            }
        });
        root.addView(qr);
        TextView scan = UiKit.button(this, "扫码付款（打开扫一扫）", UiKit.green());
        scan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(WalletActivity.this, ScanActivity.class)); }
        });
        root.addView(scan);
        box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); root.addView(box);
        setContentView(root);
        render();
        com.yuel.app.data.YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { com.yuel.app.data.YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { if ("wallet".equals(reason)) render(); }
    private void book(final boolean income, EditText amt, EditText to) {
        double a = parse(amt.getText().toString());
        if (a <= 0) { toast("请输入有效金额"); return; }
        String note = to.getText().toString().trim();
        YuelRepo r = YuelRepo.get(this);
        if (income) r.receive("收款 · " + note, a, note); else r.pay("付款 · " + note, a, note);
        r.insertLocalMessage(r.findOrCreateConv("u_wallet", "收付款记录", 0),
                (income ? "收款 ¥" : "付款 ¥") + a + (note.isEmpty() ? "" : "（" + note + "）"), 0);
        amt.setText(""); render();
    }
    /** 充值（本地账本）：金额 + 渠道，真实落库并写入收付款记录会话 */
    private void recharge() {
        final EditText e = new EditText(this);
        e.setHint("充值金额"); e.setTextColor(UiKit.text());
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 10), UiKit.dp(this, 20), 0);
        final String[] channels = {"本地零钱", "银行卡", "支付宝", "微信"};
        final int[] pick = {0};
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("充值（本地账本记账，不产生真实资金）")
            .setSingleChoiceItems(channels, 0, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) { pick[0] = w; }
            })
            .setView(e)
            .setPositiveButton("确认充值", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    double a = parse(e.getText().toString());
                    if (a <= 0) { toast("请输入有效金额"); return; }
                    boolean ok = YuelRepo.get(WalletActivity.this).recharge(a, channels[pick[0]]);
                    toast(ok ? "充值 ¥" + a + " 已记入本地账本" : "充值失败");
                    if (ok) render();
                }
            }).setNegativeButton("取消", null).show();
    }
    private static double parse(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 0; } }
    private void render() {
        box.removeAllViews();
        YuelRepo r = YuelRepo.get(this);
        List<YuelModels.WalletEntry> ws = r.db().wallet();
        double in = 0, out = 0;
        for (YuelModels.WalletEntry w : ws) { if (w.amount >= 0) in += w.amount; else out -= w.amount; }
        LinearLayout head = UiKit.card(this);
        head.addView(UiKit.text(this, String.format(Locale.CHINA, "余额 ¥%.2f", r.balance()), 22, UiKit.brand(), true));
        head.addView(UiKit.text(this, String.format(Locale.CHINA, "收入 ¥%.2f · 支出 ¥%.2f · %d 笔流水", in, out, ws.size()),
                12, UiKit.sub(), false));
        head.addView(UiKit.text(this, String.format(Locale.CHINA,
                "累计充值 ¥%.2f · %d 笔（本地账本，不涉真实资金）", r.rechargeTotal(), r.walletRechargeCount()),
                12, UiKit.sub(), false));
        box.addView(head);
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "账本（长按可删除，SQLite 真实记录）", 14, UiKit.text(), true));
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        for (final YuelModels.WalletEntry w : ws) {
            TextView t = UiKit.text(this, f.format(new Date(w.ts)) + "  " + w.title
                    + "  " + (w.amount >= 0 ? "+" : "") + String.format(Locale.CHINA, "%.2f", w.amount),
                    12, UiKit.sub(), false);
            t.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 6));
            t.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    new androidx.appcompat.app.AlertDialog.Builder(WalletActivity.this)
                        .setTitle("删除流水").setMessage(w.title)
                        .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int x) {
                                r.db().exec("DELETE FROM wallet WHERE id=?", w.id);
                                com.yuel.app.data.YuelBus.get().post("wallet"); render();
                            }
                        }).setNegativeButton("取消", null).show();
                    return true;
                }
            });
            c.addView(t);
        }
        if (ws.isEmpty()) c.addView(UiKit.text(this, "暂无流水", 12, UiKit.sub(), false));
        box.addView(c);
    }
    private void toast(String s) { try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
