package com.yuel.app.ui;

import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.database.Cursor;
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
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelQr;
import com.yuel.app.net.YuelRouter;

/** 扫一扫（对应图6）：取景框 + 三模式 + 最近扫描；相机实时扫码、相册识别、
 *  手动 YUEL 码全部走 YuelRouter，结果真实落 scans 表。 */
public final class ScanActivity extends AppCompatActivity {
    private static final int PICK = 71;
    private TextView result;
    private LinearLayout history;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(UiKit.bg());
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root, new ScrollView.LayoutParams(-1, -2));
        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(UiKit.surface()); top.setPadding(dd(16), dd(12), dd(16), dd(12));
        ImageView back = new ImageView(this); back.setImageResource(R.drawable.ic_back);
        back.setLayoutParams(new LinearLayout.LayoutParams(dd(24), dd(24)));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        top.addView(back);
        TextView title = UiKit.text(this, "扫一扫", 18, UiKit.text(), true);
        title.setGravity(Gravity.CENTER); title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(title);
        ImageView torch = new ImageView(this); torch.setImageResource(R.drawable.ic_torch);
        torch.setLayoutParams(new LinearLayout.LayoutParams(dd(22), dd(22)));
        torch.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openCamera(); } });
        top.addView(torch);
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));
        // 黑色取景区
        FrameLayout finder = new FrameLayout(this); finder.setBackgroundColor(0xFF080B10);
        finder.setLayoutParams(new LinearLayout.LayoutParams(-1, dd(300)));
        finder.addView(new ScanFrame(this), new FrameLayout.LayoutParams(-1, -1));
        TextView hint = UiKit.text(this, "对准二维码/条形码，即可自动扫描", 13, 0xFFB8C2D4, false);
        hint.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, -2);
        hp.gravity = Gravity.BOTTOM; hp.bottomMargin = dd(26); hint.setLayoutParams(hp);
        finder.addView(hint);
        finder.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openCamera(); } });
        root.addView(finder);
        result = UiKit.text(this, "支持 YUEL 名片 / 收款码 / 频道码 / 文本码", 12, UiKit.sub(), false);
        result.setGravity(Gravity.CENTER); result.setPadding(0, dd(8), 0, dd(6)); root.addView(result);
        // 三模式
        LinearLayout modes = new LinearLayout(this); modes.setOrientation(LinearLayout.HORIZONTAL);
        modes.setBackgroundColor(UiKit.surface());
        modes.setPadding(dd(10), dd(16), dd(10), dd(16));
        modes.addView(mode("二维码", "▣", new View.OnClickListener() {
            @Override public void onClick(View v) { openCamera(); }
        }));
        modes.addView(mode("条形码", "▥", new View.OnClickListener() {
            @Override public void onClick(View v) {
                result.setText("条形码模式：将商品条码对准取景框横线，识别结果会存入扫码记录");
                Intent i = new Intent(ScanActivity.this, CameraScanActivity.class);
                i.putExtra("formats", "1d"); startActivity(i);
            }
        }));
        modes.addView(mode("我的码", "▦", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(ScanActivity.this, QrActivity.class)); }
        }));
        root.addView(modes, new LinearLayout.LayoutParams(-1, -2));
        // 最近扫描
        history = new LinearLayout(this); history.setOrientation(LinearLayout.VERTICAL);
        history.setPadding(dd(16), dd(14), dd(16), dd(8)); root.addView(history);
        // 相册选取
        TextView pick = UiKit.text(this, "从相册选取", 15, UiKit.brand(), true);
        GradientDrawable pd = round(0x00000000, 14);
        pd.setStroke(Math.max(1, dd(1)), UiKit.brand()); pick.setBackground(pd);
        pick.setGravity(Gravity.CENTER); pick.setPadding(dd(14), dd(13), dd(14), dd(13));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.setMargins(dd(40), dd(6), dd(40), dd(26)); pick.setLayoutParams(pp);
        pick.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pickImage(); } });
        root.addView(pick);
        setContentView(sv);
        renderHistory();
        if (getIntent().getBooleanExtra("manual", false)) manual();
        else if (getIntent().getBooleanExtra("pick", false)) pickImage();
        else if (b == null && getIntent().getBooleanExtra("auto_camera", false)) openCamera();
    }
    @Override protected void onResume() { super.onResume(); renderHistory(); }
    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable round(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dd(r)); return d;
    }
    private void openCamera() {
        result.setText("二维码模式：支持 YUEL 名片 / 收款码 / 频道码 / 文本码");
        startActivity(new Intent(this, CameraScanActivity.class));
    }
    private LinearLayout mode(String label, String sym, View.OnClickListener click) {
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView iv = new ImageView(this); iv.setImageResource(R.drawable.ic_qrcode);
        iv.setColorFilter(UiKit.brand());
        iv.setLayoutParams(new LinearLayout.LayoutParams(dd(28), dd(28)));
        v.addView(iv);
        TextView t = UiKit.text(this, label, 13, UiKit.text(), false);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dd(8); t.setLayoutParams(lp); v.addView(t);
        v.setOnClickListener(click);
        return v;
    }
    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "选择二维码"), PICK);
    }
    private void manual() {
        final EditText e = new EditText(this); e.setHint("YUEL:ADD:... / YUEL:PAY:... 等");
        e.setTextColor(UiKit.text());
        e.setPadding(dd(20), dd(10), dd(20), 0);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("输入 YUEL 码").setView(e)
            .setPositiveButton("执行", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    String s = e.getText().toString().trim();
                    if (s.isEmpty()) return;
                    String msg = YuelRouter.apply(ScanActivity.this, s, "manual");
                    result.setText("识别结果：" + s + "\n" + msg);
                    toast(msg); renderHistory();
                }
            }).setNegativeButton("取消", null).show();
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            Bitmap bm = BitmapFactory.decodeStream(getContentResolver().openInputStream(u), null,
                    new BitmapFactory.Options());
            String s = YuelQr.decodeSmart(bm);
            if (s == null) { result.setText("未识别到二维码，可换清晰原图再试"); return; }
            String msg = YuelRouter.apply(this, s, "album");
            result.setText("识别结果：" + s + "\n" + msg);
            toast(msg); renderHistory();
        } catch (Throwable t) { result.setText("读取图片失败"); }
    }
    private void renderHistory() {
        YecStabilityGuard.guardUi(history, new Runnable() { @Override public void run() { drawHistory(); } });
    }
    private void drawHistory() {
        if (history == null) return;
        history.removeAllViews();
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = round(UiKit.surface(), 16);
        d.setStroke(Math.max(1, dd(1)), UiKit.line()); c.setBackground(d);
        c.setPadding(dd(16), dd(14), dd(16), dd(14));
        c.addView(UiKit.text(this, "最近扫描", 15, UiKit.text(), true));
        Cursor cu = YuelRepo.get(this).db().scans();
        int n = 0;
        try {
            while (cu.moveToNext() && n < 8) {
                final String content = cu.getString(0), kind = cu.getString(1), res = cu.getString(2);
                long ts = cu.getLong(3);
                String when = new java.text.SimpleDateFormat("M月d日", java.util.Locale.CHINA)
                        .format(new java.util.Date(ts));
                LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dd(10), 0, dd(10));
                Bitmap qm = YuelQr.encode(content, 64);
                if (qm != null) {
                    ImageView iv = new ImageView(this); iv.setImageBitmap(qm);
                    iv.setBackground(round(UiKit.surface2(), 8));
                    iv.setLayoutParams(new LinearLayout.LayoutParams(dd(38), dd(38)));
                    row.addView(iv);
                }
                LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
                mp.leftMargin = dd(12); mid.setLayoutParams(mp);
                String label = kind != null && kind.contains("add") ? "名片 · " + res
                        : kind != null && kind.contains("pay") ? "收款码 · " + res
                        : content != null && content.startsWith("http") ? "网页链接" : "扫码记录";
                mid.addView(UiKit.text(this, label.length() > 24 ? label.substring(0, 24) + "…" : label,
                        14, UiKit.text(), true));
                mid.addView(UiKit.text(this, when, 11, UiKit.sub(), false));
                row.addView(mid);
                row.addView(UiKit.text(this, "已打开", 12, UiKit.sub(), false));
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                                .setText(content); toast("已复制二维码内容"); } catch (Throwable ignored) {}
                    }
                });
                c.addView(row); n++;
                if (n < 8) {
                    View ln = new View(this); ln.setBackgroundColor(UiKit.line());
                    c.addView(ln, new LinearLayout.LayoutParams(-1, Math.max(1, dd(1))));
                }
            }
        } finally { cu.close(); }
        if (n == 0) c.addView(UiKit.text(this, "暂无扫码记录，点上方取景框开始扫描", 12, UiKit.sub(), false));
        history.addView(c);
    }
    private void toast(String s) { try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show(); } catch (Throwable ignored) {} }

    /** 取景框：灰细框 + 四角蓝标 + 红色扫描线（静态取景区，点击进实时相机） */
    private static final class ScanFrame extends View {
        private final Paint corner = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint box = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint red = new Paint(Paint.ANTI_ALIAS_FLAG);
        ScanFrame(android.content.Context c) { super(c); setWillNotDraw(false); }
        @Override protected void onDraw(Canvas cv) {
            super.onDraw(cv);
            int w = getWidth(), h = getHeight();
            int side = (int) (Math.min(w * 0.52f, h * 0.62f));
            int l = (w - side) / 2, t = (int) (h * 0.34f - side / 2f);
            if (t < dd(20)) t = dd(20);
            box.setStyle(Paint.Style.STROKE); box.setStrokeWidth(Math.max(1, dd(1)));
            box.setColor(0xFF5A6472);
            cv.drawRect(new RectF(l, t, l + side, t + side), box);
            red.setColor(0xFFFF3B30); red.setStrokeWidth(dd(2));
            cv.drawLine(l + dd(2), t + side / 2f, l + side - dd(2), t + side / 2f, red);
            corner.setStyle(Paint.Style.STROKE); corner.setStrokeWidth(dd(4));
            corner.setStrokeCap(Paint.Cap.ROUND); corner.setColor(0xFF18C8FF);
            int arm = dd(22);
            cv.drawLine(l, t + arm, l, t, corner); cv.drawLine(l, t, l + arm, t, corner);
            cv.drawLine(l + side - arm, t, l + side, t, corner); cv.drawLine(l + side, t, l + side, t + arm, corner);
            cv.drawLine(l, t + side - arm, l, t + side, corner); cv.drawLine(l, t + side, l + arm, t + side, corner);
            cv.drawLine(l + side - arm, t + side, l + side, t + side, corner);
            cv.drawLine(l + side, t + side - arm, l + side, t + side, corner);
        }
        private int dd(int v) { return UiKit.dp(getContext(), v); }
    }
}
