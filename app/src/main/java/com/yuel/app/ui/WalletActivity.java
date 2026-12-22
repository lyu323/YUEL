package com.yuel.app.ui;

import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 钱包系统（重制 UI）：渐变余额卡 + 三列统计 + 圆形快捷操作 + 圆角输入卡 + 可筛选流水。
 *  本地账本 + 付款/收款/充值 + 收款码 + 扫码付款 + 账单复制 + 流水删除。 */
public final class WalletActivity extends AppCompatActivity implements com.yuel.app.data.YuelBus.Listener {
    private static final int BRAND = 0xFF2D7DFF, GREEN = 0xFF07C160;
    private LinearLayout box;
    private EditText amtInput, noteInput;
    private TextView balanceText, statIn, statOut, statTop;
    private int filter = 0; // 0 全部 1 收入 2 支出 3 充值

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(UiKit.bg());
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dd(16), dd(18), dd(16), dd(26));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this); back.setImageResource(R.drawable.ic_back);
        back.setLayoutParams(new LinearLayout.LayoutParams(dd(24), dd(24)));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        top.addView(back);
        TextView title = UiKit.text(this, "收付款 · 本地账本", 19, UiKit.text(), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dd(12); title.setLayoutParams(tlp); top.addView(title);
        TextView copy = smallPill("复制账单", 0xFFEAF2FF, BRAND);
        copy.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { copyBill(); } });
        top.addView(copy);
        root.addView(top);
        root.addView(UiKit.gap(this, 16));

        // 渐变余额卡
        FrameLayout hero = new FrameLayout(this);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF5B9BFF, 0xFF2D7DFF, 0xFF1A63E8});
        gd.setCornerRadius(dd(20)); hero.setBackground(gd);
        hero.setPadding(dd(20), dd(22), dd(20), dd(20));
        LinearLayout heroBody = new LinearLayout(this); heroBody.setOrientation(LinearLayout.VERTICAL);
        heroBody.addView(UiKit.text(this, "可用余额（本地账本）", 12, 0xCCEAF2FF, false));
        balanceText = UiKit.text(this, "¥ 0.00", 34, 0xFFFFFFFF, true);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.topMargin = dd(6); balanceText.setLayoutParams(blp); heroBody.addView(balanceText);
        heroBody.addView(UiKit.text(this, "本地账本 · 不涉真实资金", 11, 0xB3FFFFFF, false));
        hero.addView(heroBody);
        ImageView icon = new ImageView(this); icon.setImageResource(R.drawable.ic_feat_wallet);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dd(62), dd(62));
        ip.gravity = Gravity.END | Gravity.CENTER_VERTICAL; ip.rightMargin = dd(6);
        hero.addView(icon, ip);
        root.addView(hero, new LinearLayout.LayoutParams(-1, -2));
        root.addView(UiKit.gap(this, 12));

        // 三列统计
        LinearLayout stats = new LinearLayout(this); stats.setOrientation(LinearLayout.HORIZONTAL);
        statIn = statItem(stats, "收入", BRAND);
        statOut = statItem(stats, "支出", 0xFFFF7A45);
        statTop = statItem(stats, "累计充值", 0xFF9B6BFF);
        root.addView(stats);
        root.addView(UiKit.gap(this, 12));

        // 快捷操作
        LinearLayout quick = cardBox();
        quick.addView(UiKit.text(this, "快捷操作", 14, UiKit.text(), true));
        LinearLayout grid = new LinearLayout(this); grid.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
        glp.topMargin = dd(14); grid.setLayoutParams(glp);
        grid.addView(circleAction("付款", 0xFF2D7DFF, R.drawable.ic_feat_wallet,
            new View.OnClickListener() { @Override public void onClick(View v) { book(false); } }));
        grid.addView(circleAction("收款", GREEN, R.drawable.ic_feat_wallet,
            new View.OnClickListener() { @Override public void onClick(View v) { book(true); } }));
        grid.addView(circleAction("充值", 0xFF9B6BFF, R.drawable.ic_feat_wallet,
            new View.OnClickListener() { @Override public void onClick(View v) { recharge(); } }));
        grid.addView(circleAction("收款码", 0xFFFFB020, R.drawable.ic_qrcode,
            new View.OnClickListener() { @Override public void onClick(View v) { showQr(); } }));
        quick.addView(grid);
        root.addView(quick);
        root.addView(UiKit.gap(this, 12));

        // 圆角输入卡
        LinearLayout input = cardBox();
        input.addView(UiKit.text(this, "记账金额与备注", 14, UiKit.text(), true));
        LinearLayout amtRow = inputRow();
        amtRow.addView(UiKit.text(this, "¥", 18, BRAND, true));
        amtInput = field("金额", true);
        amtRow.addView(amtInput);
        input.addView(amtRow);
        LinearLayout noteRow = inputRow();
        noteRow.addView(UiKit.text(this, "✎", 15, UiKit.sub(), false));
        noteInput = field("对象 / 备注", false);
        noteRow.addView(noteInput);
        input.addView(noteRow);
        root.addView(input);
        root.addView(UiKit.gap(this, 12));

        // 扫码付款宽条
        TextView scan = UiKit.text(this, "扫码付款（打开扫一扫）", 15, 0xFFFFFFFF, true);
        GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF07C160, 0xFF20CF8A});
        sg.setCornerRadius(dd(16)); scan.setBackground(sg);
        scan.setGravity(Gravity.CENTER); scan.setPadding(dd(14), dd(14), dd(14), dd(14));
        scan.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        scan.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(WalletActivity.this, ScanActivity.class)); }
        });
        root.addView(scan);
        root.addView(UiKit.gap(this, 16));

        // 流水筛选
        LinearLayout chips = new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        final String[] names = {"全部", "收入", "支出", "充值"};
        final TextView[] cs = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            cs[i] = smallPill(names[i], 0xFFFFFFFF, 0xFFE9EEF8);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dd(8); cs[i].setLayoutParams(cp);
            cs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    filter = idx; render();
                    for (int j = 0; j < cs.length; j++) {
                        cs[j].setBackground(pill(j == filter ? 0xFFEAF2FF : 0xFFFFFFFF, 999));
                        cs[j].setTextColor(j == filter ? BRAND : UiKit.sub());
                    }
                }
            });
            chips.addView(cs[i]);
        }
        cs[0].setBackground(pill(0xFFEAF2FF, 999)); cs[0].setTextColor(BRAND);
        root.addView(chips);
        root.addView(UiKit.gap(this, 10));

        box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        root.addView(box);
        setContentView(scroll);
        render();
        com.yuel.app.data.YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { com.yuel.app.data.YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { if ("wallet".equals(reason)) render(); }

    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable pill(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color);
        d.setCornerRadius(dd(radiusDp)); d.setStroke(Math.max(1, dd(1)), UiKit.line());
        return d;
    }
    private TextView smallPill(String s, int textColor, int bgColor) {
        TextView t = UiKit.text(this, s, 12, textColor, true);
        t.setBackground(pill(bgColor, 999));
        t.setPadding(dd(12), dd(6), dd(12), dd(6));
        t.setGravity(Gravity.CENTER);
        return t;
    }
    private LinearLayout cardBox() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = pill(UiKit.surface(), 16);
        l.setBackground(d); l.setPadding(dd(16), dd(14), dd(16), dd(14));
        l.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return l;
    }
    private LinearLayout inputRow() {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable d = new GradientDrawable(); d.setColor(UiKit.surface2());
        d.setCornerRadius(dd(12)); d.setStroke(Math.max(1, dd(1)), UiKit.line());
        r.setBackground(d); r.setPadding(dd(14), dd(4), dd(14), dd(4));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dd(10); r.setLayoutParams(p);
        return r;
    }
    private EditText field(String hint, boolean number) {
        EditText e = new EditText(this); e.setHint(hint);
        e.setHintTextColor(UiKit.sub()); e.setTextColor(UiKit.text()); e.setTextSize(15);
        e.setBackground(null); e.setSingleLine(true);
        e.setPadding(dd(10), dd(10), dd(4), dd(10));
        if (number) e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        return e;
    }
    private TextView statItem(LinearLayout parent, String label, int color) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setBackground(pill(UiKit.surface(), 16));
        v.setPadding(dd(12), dd(14), dd(10), dd(14));
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, -2, 1f);
        vp.rightMargin = dd(8); v.setLayoutParams(vp);
        v.addView(UiKit.text(this, label, 11, UiKit.sub(), false));
        TextView t = UiKit.text(this, "¥0.00", 16, color, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dd(6); t.setLayoutParams(tp); v.addView(t);
        parent.addView(v);
        return t;
    }
    private LinearLayout circleAction(String label, int color, int iconRes, View.OnClickListener click) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout circle = new FrameLayout(this);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{color, darker(color)});
        d.setCornerRadius(dd(23)); circle.setBackground(d);
        circle.setLayoutParams(new LinearLayout.LayoutParams(dd(46), dd(46)));
        ImageView iv = new ImageView(this); iv.setImageResource(iconRes);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dd(24), dd(24));
        ip.gravity = Gravity.CENTER; circle.addView(iv, ip);
        v.addView(circle);
        TextView t = UiKit.text(this, label, 11, UiKit.text(), false);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dd(8); t.setLayoutParams(lp); v.addView(t);
        v.setOnClickListener(click);
        return v;
    }
    private int darker(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        return 0xFF000000 | ((r * 78 / 100) << 16) | ((g * 78 / 100) << 8) | (b * 78 / 100);
    }
    private void showQr() {
        double a = parse(amtInput.getText().toString());
        YuelRepo r = YuelRepo.get(this);
        Intent i = new Intent(this, QrActivity.class);
        i.putExtra("title", a > 0 ? "收款码 ¥" + a : "收款码");
        i.putExtra("content", "YUEL:PAY:" + (a > 0 ? a : 0) + ":" + r.selfName());
        startActivity(i);
    }
    private void book(final boolean income) {
        double a = parse(amtInput.getText().toString());
        if (a <= 0) { toast("请输入有效金额"); return; }
        String note = noteInput.getText().toString().trim();
        YuelRepo r = YuelRepo.get(this);
        if (income) r.receive("收款 · " + note, a, note); else r.pay("付款 · " + note, a, note);
        r.insertLocalMessage(r.findOrCreateConv("u_wallet", "收付款记录", 0),
                (income ? "收款 ¥" : "付款 ¥") + a + (note.isEmpty() ? "" : "（" + note + "）"), 0);
        amtInput.setText(""); render();
    }
    /** 充值（本地账本）：金额 + 渠道，真实落库并写入收付款记录会话 */
    private void recharge() {
        final EditText e = new EditText(this);
        e.setHint("充值金额"); e.setTextColor(UiKit.text()); e.setHintTextColor(UiKit.sub());
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setPadding(dd(20), dd(10), dd(20), 0);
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
    /** 新增：把真实账本流水拼成文本复制到剪贴板 */
    private void copyBill() {
        YuelRepo r = YuelRepo.get(this);
        List<YuelModels.WalletEntry> ws = r.db().wallet();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA);
        StringBuilder sb = new StringBuilder("YUEL 本地账本（不涉真实资金）\n");
        for (YuelModels.WalletEntry w : ws)
            sb.append(f.format(new Date(w.ts))).append("  ").append(w.title).append("  ")
              .append(String.format(Locale.CHINA, "%+.2f", w.amount)).append('\n');
        sb.append("余额 ¥").append(String.format(Locale.CHINA, "%.2f", r.balance()));
        try {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setText(sb.toString());
            toast("账单已复制（" + ws.size() + " 笔）");
        } catch (Throwable ignored) { toast("复制失败"); }
    }
    private static double parse(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 0; } }

    private void render() {
        if (box == null) return;
        com.yuel.app.core.yec.YecStabilityGuard.guardUi(box, new Runnable() {
            @Override public void run() { drawLedger(); }
        });
    }
    private void drawLedger() {
        box.removeAllViews();
        YuelRepo r = YuelRepo.get(this);
        List<YuelModels.WalletEntry> ws = r.db().wallet();
        double in = 0, out = 0;
        for (YuelModels.WalletEntry w : ws) { if (w.amount >= 0) in += w.amount; else out -= w.amount; }
        if (balanceText != null) balanceText.setText(String.format(Locale.CHINA, "¥ %.2f", r.balance()));
        if (statIn != null) statIn.setText(String.format(Locale.CHINA, "¥%.2f", in));
        if (statOut != null) statOut.setText(String.format(Locale.CHINA, "¥%.2f", out));
        if (statTop != null) statTop.setText(String.format(Locale.CHINA, "¥%.2f", r.rechargeTotal()));

        List<YuelModels.WalletEntry> show = new ArrayList<>();
        for (YuelModels.WalletEntry w : ws) {
            boolean top = w.title != null && w.title.startsWith("充值 · ");
            if (filter == 1 && w.amount < 0) continue;
            if (filter == 2 && w.amount >= 0) continue;
            if (filter == 3 && !top) continue;
            show.add(w);
        }
        LinearLayout c = cardBox();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = UiKit.text(this, "账本（长按可删除，SQLite 真实记录）", 14, UiKit.text(), true);
        h.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); head.addView(h);
        head.addView(UiKit.text(this, show.size() + " 笔", 12, UiKit.sub(), false));
        c.addView(head);
        c.addView(UiKit.text(this, String.format(Locale.CHINA,
                "收入 ¥%.2f · 支出 ¥%.2f · %d 笔流水 · 累计充值 ¥%.2f · %d 笔（本地账本，不涉真实资金）",
                in, out, ws.size(), r.rechargeTotal(), r.walletRechargeCount()), 11, UiKit.sub(), false));
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        for (final YuelModels.WalletEntry w : show) {
            boolean top = w.title != null && w.title.startsWith("充值 · ");
            int color = w.amount >= 0 ? (top ? 0xFF9B6BFF : GREEN) : 0xFFFF7A45;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dd(10), 0, dd(10));
            TextView dot = UiKit.text(this, top ? "充" : w.amount >= 0 ? "收" : "支", 12, 0xFFFFFFFF, true);
            dot.setGravity(Gravity.CENTER);
            GradientDrawable dg = new GradientDrawable(); dg.setColor(color); dg.setCornerRadius(dd(999));
            dot.setBackground(dg);
            dot.setLayoutParams(new LinearLayout.LayoutParams(dd(30), dd(30)));
            row.addView(dot);
            LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
            mp.leftMargin = dd(12); mid.setLayoutParams(mp);
            mid.addView(UiKit.text(this, w.title == null ? "流水" : w.title, 13, UiKit.text(), true));
            mid.addView(UiKit.text(this, f.format(new Date(w.ts))
                    + (w.note == null || w.note.isEmpty() ? "" : "  ·  " + w.note), 11, UiKit.sub(), false));
            row.addView(mid);
            TextView amount = UiKit.text(this, (w.amount >= 0 ? "+" : "")
                    + String.format(Locale.CHINA, "%.2f", w.amount), 15, color, true);
            row.addView(amount);
            row.setOnLongClickListener(new View.OnLongClickListener() {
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
            c.addView(row);
            View line = new View(this); line.setBackgroundColor(UiKit.line());
            line.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dd(1))));
            c.addView(line);
        }
        if (show.isEmpty()) c.addView(UiKit.text(this, "暂无流水，记一笔或充值试试", 12, UiKit.sub(), false));
        box.addView(c);
    }
    private void toast(String s) { try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
