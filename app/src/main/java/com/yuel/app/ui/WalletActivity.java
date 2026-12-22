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
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 2.9.0 钱包系统（对应参考图）：总资产渐变卡 + 本月支出环 + 四宫格 + 最近交易 + 全部账单。
 *  所有数字来自 SQLite 真实账本 / 卡包，不写死任何演示金额；收付款、转账、红包、充值、
 *  收款码、扫码付款、账单复制与流水删除全部接真实能力。 */
public final class WalletActivity extends AppCompatActivity implements YuelBus.Listener {
    private static final int BRAND = 0xFF2D7DFF, GREEN = 0xFF07C160;
    private LinearLayout box, recentCard, purseBox;
    private TextView assetText, balanceText, monthText, cardText, statIn, statOut, statTop;
    private int filter = 0; // 0 全部 1 收入 2 支出 3 充值

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(UiKit.bg());
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dd(16), dd(8), dd(16), dd(28));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        // 顶栏：返回 + 居中「钱包」+ 右上角卡包
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dd(10), 0, dd(14));
        ImageView back = new ImageView(this); back.setImageResource(R.drawable.ic_back);
        back.setLayoutParams(new LinearLayout.LayoutParams(dd(24), dd(24)));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        top.addView(back);
        TextView title = UiKit.text(this, "钱包", 22, UiKit.text(), true);
        title.setGravity(Gravity.CENTER);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); top.addView(title);
        ImageView cards = new ImageView(this); cards.setImageResource(R.drawable.ic_attach_file);
        cards.setLayoutParams(new LinearLayout.LayoutParams(dd(24), dd(24)));
        cards.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(WalletActivity.this, "cards"); }
        });
        top.addView(cards);
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // 蓝色渐变总资产卡
        FrameLayout hero = new FrameLayout(this);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF35C6F4, 0xFF1FA6ED, 0xFF0E82DA});
        gd.setCornerRadius(dd(18)); hero.setBackground(gd);
        hero.setPadding(dd(20), dd(20), dd(20), dd(16));
        LinearLayout left = new LinearLayout(this); left.setOrientation(LinearLayout.VERTICAL);
        left.addView(UiKit.text(this, "总资产（元）", 13, 0xCCEAF7FF, false));
        assetText = UiKit.text(this, "0.00", 38, 0xFFFFFFFF, true);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-2, -2);
        alp.topMargin = dd(4); assetText.setLayoutParams(alp); left.addView(assetText);
        left.addView(UiKit.text(this, "可用余额（本地账本）· 不涉真实资金", 11, 0xAAFFFFFF, false));
        hero.addView(left, new FrameLayout.LayoutParams(-2, -2));
        // 右上：本月支出圆环（真实账本 + 真实环形进度）
        FrameLayout ring = new FrameLayout(this);
        ring.setBackground(circleOutline(dd(86), 0x55FFFFFF, dd(6)));
        TextView ringText = UiKit.text(this, "", 11, 0xFFFFFFFF, true);
        ringText.setGravity(Gravity.CENTER);
        monthText = ringText;
        ring.addView(ringText, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(dd(86), dd(86));
        rp.gravity = Gravity.END | Gravity.TOP; rp.topMargin = dd(4);
        hero.addView(ring, rp);
        root.addView(hero, new LinearLayout.LayoutParams(-1, dd(178)));

        // 卡底细线 + 余额 / 银行卡
        LinearLayout strip = new LinearLayout(this); strip.setOrientation(LinearLayout.VERTICAL);
        strip.setBackground(rnd(UiKit.surface(), 18));
        strip.setPadding(dd(18), dd(14), dd(18), dd(14));
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(-1, -2);
        stp.topMargin = -dd(10); strip.setLayoutParams(stp);
        LinearLayout srow = new LinearLayout(this); srow.setOrientation(LinearLayout.HORIZONTAL);
        balanceText = UiKit.text(this, "余额 0.00", 13, UiKit.sub(), false);
        srow.addView(balanceText, new LinearLayout.LayoutParams(0, -2, 1f));
        cardText = UiKit.text(this, "银行卡 0 张", 13, UiKit.sub(), false);
        cardText.setGravity(Gravity.END); srow.addView(cardText);
        strip.addView(srow);
        root.addView(strip);
        root.addView(UiKit.gap(this, 14));

        // 五宫格快捷操作（3.1.0：充值回到主页，不再藏在全部账单里）
        LinearLayout quick = cardBox();
        LinearLayout qrow = new LinearLayout(this); qrow.setOrientation(LinearLayout.HORIZONTAL);
        qrow.addView(quickItem("收付款", R.drawable.ic_attach_transfer, new View.OnClickListener() {
            @Override public void onClick(View v) { receiveQr(); }
        }));
        qrow.addView(vDivider());
        qrow.addView(quickItem("转账", R.drawable.ic_attach_transfer, new View.OnClickListener() {
            @Override public void onClick(View v) { moneyDialog("转账", "转账 · "); }
        }));
        qrow.addView(vDivider());
        qrow.addView(quickItem("红包", R.drawable.ic_attach_hongbao, new View.OnClickListener() {
            @Override public void onClick(View v) { moneyDialog("发红包", "红包 · "); }
        }));
        qrow.addView(vDivider());
        qrow.addView(quickItem("充值", R.drawable.ic_attach_transfer, new View.OnClickListener() {
            @Override public void onClick(View v) { recharge(); }
        }));
        qrow.addView(vDivider());
        qrow.addView(quickItem("银行卡", R.drawable.ic_attach_file, new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(WalletActivity.this, "cards"); }
        }));
        quick.addView(qrow);
        root.addView(quick);
        root.addView(UiKit.gap(this, 16));

        // 3.0.0 红包/转账单据：待领取 / 已领取 / 已退还真实状态，点待领取可直接领
        LinearLayout purseCard = cardBox();
        purseCard.addView(UiKit.text(this, "红包 / 转账单据", 17, UiKit.text(), true));
        purseBox = new LinearLayout(this); purseBox.setOrientation(LinearLayout.VERTICAL);
        purseCard.addView(purseBox);
        root.addView(purseCard);
        root.addView(UiKit.gap(this, 16));

        // 最近交易卡
        recentCard = cardBox();
        recentCard.addView(UiKit.text(this, "最近交易", 17, UiKit.text(), true));
        box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        recentCard.addView(box);
        root.addView(recentCard);
        root.addView(UiKit.gap(this, 18));

        TextView all = UiKit.text(this, "查看全部账单", 14, BRAND, true);
        GradientDrawable ad = rnd(UiKit.surface(), 999);
        ad.setStroke(Math.max(1, dd(1)), BRAND); all.setBackground(ad);
        all.setGravity(Gravity.CENTER); all.setPadding(dd(28), dd(11), dd(28), dd(11));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-2, -2);
        ap.gravity = Gravity.CENTER_HORIZONTAL; all.setLayoutParams(ap);
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showAllBills(); }
        });
        root.addView(all);
        setContentView(scroll);
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onResume() {
        super.onResume();
        try { YuelRepo.get(this).checkRefunds(); } catch (Throwable ignored) {}
        render();
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) {
        if ("wallet".equals(reason) || "message".equals(reason)) render();
    }

    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable rnd(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dd(r)); return d;
    }
    private GradientDrawable circleOutline(int size, int color, int width) {
        GradientDrawable d = new GradientDrawable(); d.setShape(GradientDrawable.OVAL);
        d.setColor(0x00000000); d.setStroke(Math.max(1, width), color);
        d.setSize(size, size); return d;
    }
    private LinearLayout cardBox() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = rnd(UiKit.surface(), 16);
        d.setStroke(Math.max(1, dd(1)), UiKit.line()); l.setBackground(d);
        l.setPadding(dd(16), dd(14), dd(16), dd(14));
        l.setLayoutParams(new LinearLayout.LayoutParams(-1, -2)); return l;
    }
    private View vDivider() {
        View v = new View(this); v.setBackgroundColor(UiKit.line());
        v.setLayoutParams(new LinearLayout.LayoutParams(Math.max(1, dd(1)), -1)); return v;
    }
    private LinearLayout quickItem(String label, int icon, View.OnClickListener click) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER); v.setPadding(dd(4), dd(8), dd(4), dd(6));
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView iv = new ImageView(this); iv.setImageResource(icon);
        v.addView(iv, new LinearLayout.LayoutParams(dd(30), dd(30)));
        TextView t = UiKit.text(this, label, 13, UiKit.text(), false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dd(8); t.setLayoutParams(tp); v.addView(t);
        v.setOnClickListener(click); return v;
    }
    private LinearLayout inputRow() {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable d = rnd(UiKit.surface2(), 12);
        d.setStroke(Math.max(1, dd(1)), UiKit.line()); r.setBackground(d);
        r.setPadding(dd(14), dd(4), dd(14), dd(4));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dd(8); r.setLayoutParams(p); return r;
    }
    private EditText field(String hint, boolean number) {
        EditText e = new EditText(this); e.setHint(hint);
        e.setHintTextColor(UiKit.sub()); e.setTextColor(UiKit.text()); e.setTextSize(15);
        e.setBackground(null); e.setSingleLine(true);
        e.setPadding(dd(8), dd(10), dd(4), dd(10));
        if (number) e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        return e;
    }
    private static double parse(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 0; } }

    /** 收款码：真实二维码系统签名，金额来自真实输入 */
    private void receiveQr() {
        final EditText amt = field("收款金额（留空为不限额）", true);
        LinearLayout wrap = new LinearLayout(this); wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dd(20), dd(12), dd(20), 0); wrap.addView(amt);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("收付款 · 生成收款码")
            .setView(wrap).setPositiveButton("生成", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    double a = parse(amt.getText().toString());
                    String payload = com.yuel.app.net.YuelQr.signedPay(
                            a, YuelRepo.get(WalletActivity.this).selfName());
                    Intent i = new Intent(WalletActivity.this, QrActivity.class);
                    i.putExtra("title", a > 0 ? "收款码 ¥" + a : "收款码");
                    i.putExtra("content", payload);
                    startActivity(i);
                }
            }).setNegativeButton("取消", null).show();
    }
    /** 3.7.0 转账 / 红包：先选真实对端会话，再本机扣款 + 加密待领取包；
     *  对端点领取才入账、24 小时未领自动退还；没有可选对端时明确拒绝扣款。 */
    private void moneyDialog(final String title, final String prefix) {
        final YuelRepo r = YuelRepo.get(this);
        final java.util.List<YuelModels.Conv> cs = new java.util.ArrayList<>();
        for (YuelModels.Conv cv : r.db().convs(0))
            if (cv.kind == 0 && cv.peerId != null && !cv.peerId.isEmpty()
                    && !cv.peerId.startsWith("u_")) cs.add(cv);
        if (cs.isEmpty()) { toast("暂无聊天对端，请先在聊天页向对方" + title); return; }
        String[] names = new String[cs.size()];
        for (int i = 0; i < cs.size(); i++) names[i] = cs.get(i).name;
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title + "给谁")
            .setSingleChoiceItems(names, 0, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    d.dismiss(); amountDialog(title, prefix, cs.get(w).id);
                }
            }).setNegativeButton("取消", null).show();
    }
    private void amountDialog(final String title, final String prefix, final String convId) {
        LinearLayout wrap = new LinearLayout(this); wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dd(18), dd(8), dd(18), 0);
        LinearLayout ar = inputRow(); ar.addView(UiKit.text(this, "¥", 17, BRAND, true));
        final EditText amt = field("金额", true); ar.addView(amt); wrap.addView(ar);
        LinearLayout nr = inputRow(); nr.addView(UiKit.text(this, "✎", 15, UiKit.sub(), false));
        final EditText note = field("备注", false); nr.addView(note); wrap.addView(nr);
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(title + "（本机扣款，对端收到后自动到账）")
            .setView(wrap).setPositiveButton("确认", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    double a = parse(amt.getText().toString());
                    if (a <= 0) { toast("请输入有效金额"); return; }
                    String n = note.getText().toString().trim();
                    boolean gift = prefix.startsWith("红包") || prefix.startsWith("礼物");
                    boolean ok = YuelRepo.get(WalletActivity.this).transfer(convId, a, n, gift);
                    toast(ok ? title + " ¥" + a + " 已发出，等待对方领取（24小时未领自动退还）"
                            : "发送失败，未扣款");
                    render();
                }
            }).setNegativeButton("取消", null).show();
    }
    /** 充值（本地账本）：金额 + 渠道，真实落库并写入收付款记录会话 */
    private void recharge() {
        final EditText e = field("充值金额", true);
        // field() 默认给水平行用的 (0,weight=1)，放进垂直容器会宽度为 0，这里改成 MATCH_PARENT
        e.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        LinearLayout wrap = new LinearLayout(this); wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dd(20), dd(10), dd(20), 0);
        wrap.addView(UiKit.text(this, "充值金额（元）", 13, UiKit.sub(), false));
        wrap.addView(e);
        // 3.1.1：AlertDialog 的 single-choice 列表会顶掉 setView，导致"能看到渠道、找不到金额输入框"，
        // 点确认必然提示"请输入有效金额"。改为金额框 + RadioGroup 同在一个自定义 View 里。
        final String[] channels = {"本地零钱", "银行卡", "支付宝", "微信"};
        final android.widget.RadioGroup rg = new android.widget.RadioGroup(this);
        rg.setOrientation(android.widget.RadioGroup.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dd(10); rg.setLayoutParams(rlp);
        for (int i = 0; i < channels.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setText(channels[i]); rb.setId(1000 + i); rb.setTextSize(16);
            rb.setTextColor(UiKit.text()); rb.setPadding(dd(4), dd(8), dd(4), dd(8));
            rg.addView(rb);
        }
        rg.check(1000);
        wrap.addView(rg);
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("充值（仅本机记账 · 不发消息 · 不产生真实资金）")
            .setView(wrap)
            .setPositiveButton("确认充值", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    double a = parse(e.getText().toString());
                    if (a <= 0) { toast("请输入有效金额"); return; }
                    int idx = Math.max(0, rg.getCheckedRadioButtonId() - 1000);
                    boolean ok = YuelRepo.get(WalletActivity.this).recharge(a, channels[idx]);
                    toast(ok ? "充值 ¥" + a + " 已记入本地账本（" + channels[idx] + "），不会发送给任何人" : "充值失败");
                    if (ok) render();
                }
            }).setNegativeButton("取消", null).show();
    }
    /** 复制真实账本流水到剪贴板 */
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
    /** 全部账单：真实筛选 + 累计充值统计 + 充值入口 + 扫码付款 + 长按删除 */
    private void showAllBills() {
        LinearLayout wrap = new LinearLayout(this); wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dd(14), dd(10), dd(14), dd(10));
        final String[] names = {"全部", "收入", "支出", "充值"};
        final TextView[] cs = new TextView[names.length];
        LinearLayout chips = new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        final LinearLayout content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            cs[i] = UiKit.text(this, names[i], 12, idx == filter ? 0xFFFFFFFF : UiKit.sub(), idx == filter);
            cs[i].setBackground(rnd(idx == filter ? BRAND : UiKit.surface2(), 999));
            cs[i].setGravity(Gravity.CENTER); cs[i].setPadding(dd(14), dd(7), dd(14), dd(7));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dd(6); cs[i].setLayoutParams(cp);
            cs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    filter = idx;
                    for (int j = 0; j < cs.length; j++) {
                        cs[j].setBackground(rnd(j == filter ? BRAND : UiKit.surface2(), 999));
                        cs[j].setTextColor(j == filter ? 0xFFFFFFFF : UiKit.sub());
                    }
                    drawLedger(content);
                }
            });
            chips.addView(cs[i]);
        }
        wrap.addView(chips);
        wrap.addView(UiKit.gap(this, 8));
        LinearLayout acts = new LinearLayout(this); acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.addView(actPill("充值", new View.OnClickListener() {
            @Override public void onClick(View v) { recharge(); }
        }));
        acts.addView(actPill("扫码付款", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(WalletActivity.this, ScanActivity.class));
            }
        }));
        acts.addView(actPill("复制账单", new View.OnClickListener() {
            @Override public void onClick(View v) { copyBill(); }
        }));
        wrap.addView(acts);
        wrap.addView(UiKit.gap(this, 8));
        wrap.addView(content);
        ScrollView sv = new ScrollView(this); sv.addView(wrap);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("全部账单 · 真实本地账本")
            .setView(sv).setPositiveButton("关闭", null).show();
        drawLedger(content);
    }
    private TextView actPill(String s, View.OnClickListener l) {
        TextView t = UiKit.text(this, s, 12, BRAND, true);
        t.setBackground(rnd(0xFFEAF2FF, 999)); t.setGravity(Gravity.CENTER);
        t.setPadding(dd(14), dd(8), dd(14), dd(8));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = dd(8); t.setLayoutParams(p); t.setOnClickListener(l); return t;
    }
    private void drawLedger(LinearLayout c) {
        c.removeAllViews();
        final YuelRepo r = YuelRepo.get(this);
        List<YuelModels.WalletEntry> ws = r.db().wallet();
        double in = 0, out = 0;
        for (YuelModels.WalletEntry w : ws) { if (w.amount >= 0) in += w.amount; else out -= w.amount; }
        statIn = UiKit.text(this, String.format(Locale.CHINA, "收入 ¥%.2f", in), 12, BRAND, true);
        statOut = UiKit.text(this, String.format(Locale.CHINA, "支出 ¥%.2f", out), 12, 0xFFFF7A45, true);
        statTop = UiKit.text(this, String.format(Locale.CHINA, "累计充值 ¥%.2f", r.rechargeTotal()),
                12, 0xFF9B6BFF, true);
        LinearLayout stats = new LinearLayout(this); stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.addView(statIn, new LinearLayout.LayoutParams(0, -2, 1f));
        stats.addView(statOut, new LinearLayout.LayoutParams(0, -2, 1f));
        stats.addView(statTop, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(stats);
        c.addView(UiKit.text(this, String.format(Locale.CHINA,
                "%d 笔流水 · %d 笔充值 · 余额 ¥%.2f（本地账本，不涉真实资金）",
                ws.size(), r.walletRechargeCount(), r.balance()), 11, UiKit.sub(), false));
        SimpleDateFormat f = new SimpleDateFormat("MM-dd", Locale.CHINA);
        List<YuelModels.WalletEntry> show = new ArrayList<>();
        for (YuelModels.WalletEntry w : ws) {
            boolean top = w.title != null && w.title.startsWith("充值 · ");
            if (filter == 1 && w.amount < 0) continue;
            if (filter == 2 && w.amount >= 0) continue;
            if (filter == 3 && !top) continue;
            show.add(w);
        }
        for (final YuelModels.WalletEntry w : show) {
            boolean top = w.title != null && w.title.startsWith("充值 · ");
            int color = w.amount >= 0 ? (top ? 0xFF9B6BFF : GREEN) : 0xFFFF7A45;
            c.addView(billRow(w, color, f.format(new Date(w.ts))));
            View line = new View(this); line.setBackgroundColor(UiKit.line());
            line.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dd(1))));
            c.addView(line);
        }
        if (show.isEmpty()) c.addView(UiKit.text(this, "暂无流水，记一笔或充值试试", 12, UiKit.sub(), false));
    }
    /** 单条真实流水行：圆形类别图标 + 标题 + 日期 + 金额，长按可删除 */
    private LinearLayout billRow(final YuelModels.WalletEntry w, int color, String date) {
        boolean top = w.title != null && w.title.startsWith("充值 · ");
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dd(10), 0, dd(10));
        TextView dot = UiKit.text(this, top ? "充" : w.amount >= 0 ? "收" : "支", 12, color, true);
        dot.setGravity(Gravity.CENTER); dot.setBackground(circleOutline(dd(30), 0x22000000 | (color & 0xFFFFFF), 1));
        dot.setLayoutParams(new LinearLayout.LayoutParams(dd(30), dd(30)));
        row.addView(dot);
        LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
        mp.leftMargin = dd(12); mid.setLayoutParams(mp);
        mid.addView(UiKit.text(this, w.title == null ? "流水" : w.title, 14, UiKit.text(), true));
        mid.addView(UiKit.text(this, date + (w.note == null || w.note.isEmpty() ? "" : " · " + w.note),
                11, UiKit.sub(), false));
        row.addView(mid);
        row.addView(UiKit.text(this, (w.amount >= 0 ? "+" : "")
                + String.format(Locale.CHINA, "%.2f", w.amount), 15, color, true));
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                new androidx.appcompat.app.AlertDialog.Builder(WalletActivity.this)
                    .setTitle("删除流水").setMessage(w.title)
                    .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int x) {
                            YuelRepo.get(WalletActivity.this).db().exec("DELETE FROM wallet WHERE id=?", w.id);
                            YuelBus.get().post("wallet"); render();
                        }
                    }).setNegativeButton("取消", null).show();
                return true;
            }
        });
        return row;
    }

    private void render() {
        com.yuel.app.core.yec.YecStabilityGuard.guardUi(box, new Runnable() {
            @Override public void run() { drawRecent(); }
        });
    }
    private void drawRecent() {
        if (box == null) return;
        box.removeAllViews();
        YuelRepo r = YuelRepo.get(this);
        double bal = r.balance(), month = r.monthExpense();
        assetText.setText(String.format(Locale.CHINA, "%.2f", bal));
        balanceText.setText("余额 " + String.format(Locale.CHINA, "%.2f", bal));
        cardText.setText("银行卡 " + r.cardCount() + " 张");
        monthText.setText("本月支出\n" + String.format(Locale.CHINA, "%.2f", month));
        List<YuelModels.WalletEntry> ws = r.db().wallet();
        SimpleDateFormat f = new SimpleDateFormat("MM-dd", Locale.CHINA);
        int n = Math.min(5, ws.size());
        for (int i = 0; i < n; i++) {
            YuelModels.WalletEntry w = ws.get(i);
            boolean top = w.title != null && w.title.startsWith("充值 · ");
            int color = w.amount >= 0 ? (top ? 0xFF9B6BFF : GREEN) : 0xFFFF7A45;
            box.addView(billRow(w, color, f.format(new Date(w.ts))));
            if (i < n - 1) {
                View line = new View(this); line.setBackgroundColor(UiKit.line());
                line.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dd(1))));
                box.addView(line);
            }
        }
        if (n == 0) box.addView(UiKit.text(this,
                "暂无交易 · 用转账、红包或充值产生真实流水", 12, UiKit.sub(), false));
        drawPurses(f);
    }
    /** 单据按真实 state 渲染；同一 tid 只入账一次，超时由 checkRefunds 自动退还 */
    private void drawPurses(SimpleDateFormat f) {
        if (purseBox == null) return;
        purseBox.removeAllViews();
        java.util.List<YuelModels.Purse> ps = YuelRepo.get(this).db().purses(null);
        if (ps.isEmpty()) {
            purseBox.addView(UiKit.text(this, "暂无单据 · 转账/红包需对方领取后才到账，24 小时未领自动退还",
                    12, UiKit.sub(), false));
            return;
        }
        int n = Math.min(6, ps.size());
        for (int i = 0; i < n; i++) {
            final YuelModels.Purse p = ps.get(i);
            boolean pin = "in".equals(p.direction);
            String st = com.yuel.app.data.YuelDb.P_PENDING.equals(p.state)
                    ? (pin ? "未收款" : "等待对方领取")
                    : com.yuel.app.data.YuelDb.P_CLAIMED.equals(p.state)
                    ? (pin ? "已收款" : "已被接收")
                    : com.yuel.app.data.YuelDb.P_REFUNDED.equals(p.state) ? "已退还" : "已过期";
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dd(8), 0, dd(8));
            LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
            mid.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            mid.addView(UiKit.text(this, ("out".equals(p.direction) ? "发出" : "收到")
                    + (p.gift == 1 ? "红包" : "转账") + " ¥"
                    + String.format(Locale.CHINA, "%.2f", p.amt), 14, UiKit.text(), true));
            mid.addView(UiKit.text(this, f.format(new Date(p.ts)) + " · " + st
                    + (p.note == null || p.note.isEmpty() ? "" : " · " + p.note), 11, UiKit.sub(), false));
            row.addView(mid);
            TextView flag = UiKit.text(this, st, 12,
                    com.yuel.app.data.YuelDb.P_CLAIMED.equals(p.state) ? GREEN : BRAND, true);
            if (com.yuel.app.data.YuelDb.P_PENDING.equals(p.state)) {
                flag.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if ("in".equals(p.direction)) {
                            boolean ok = YuelRepo.get(WalletActivity.this).claimTransfer(p.tid);
                            toast(ok ? "领取成功，已收款并回送对方" : "已过期或状态已变化");
                        } else {
                            boolean ok = YuelRepo.get(WalletActivity.this).cancelTransfer(p.tid);
                            toast(ok ? "已撤回并退还" : "状态已变化");
                        }
                    }
                });
            }
            row.addView(flag); purseBox.addView(row);
        }
    }
    private void toast(String s) { try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
