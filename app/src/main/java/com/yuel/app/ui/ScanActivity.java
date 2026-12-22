package com.yuel.app.ui;

import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.database.Cursor;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.net.YuelQr;
import com.yuel.app.net.YuelRouter;
import com.yuel.app.data.YuelRepo;

/** 扫一扫系统：相机实时扫码 + 相册识别 + 手动 YUEL 码 + 扫码历史，全部走 YuelRouter。 */
public final class ScanActivity extends AppCompatActivity {
    private static final int PICK = 71;
    private TextView result;
    private LinearLayout history;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 24), UiKit.dp(this, 18), UiKit.dp(this, 18));
        TextView t = UiKit.text(this, "扫一扫", 20, UiKit.text(), true);
        t.setPadding(0, 0, 0, UiKit.dp(this, 14)); root.addView(t);
        result = UiKit.text(this, "相机实时识别 YUEL 名片 / 收款码 / 频道码", 14, UiKit.sub(), false);
        result.setPadding(0, 0, 0, UiKit.dp(this, 18)); root.addView(result);
        TextView cam = UiKit.button(this, "打开相机扫码", UiKit.brand());
        cam.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(ScanActivity.this, CameraScanActivity.class)); }
        });
        root.addView(cam);
        TextView pick = UiKit.button(this, "从相册选择二维码", UiKit.green());
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickImage(); }
        });
        root.addView(pick);
        TextView manual = UiKit.button(this, "手动输入 YUEL 码", UiKit.brand());
        manual.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { manual(); }
        });
        root.addView(manual);
        TextView my = UiKit.button(this, "显示我的二维码", UiKit.green());
        my.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(ScanActivity.this, QrActivity.class)); }
        });
        root.addView(my);
        history = new LinearLayout(this); history.setOrientation(LinearLayout.VERTICAL);
        root.addView(history);
        setContentView(root);
        renderHistory();
        if (getIntent().getBooleanExtra("manual", false)) manual();
        else if (getIntent().getBooleanExtra("pick", false)) pickImage();
        else if (b == null && !getIntent().getBooleanExtra("no_camera", false))
            startActivity(new Intent(this, CameraScanActivity.class));
    }
    @Override protected void onResume() { super.onResume(); renderHistory(); }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "选择二维码"), PICK);
    }
    private void manual() {
        final EditText e = new EditText(this); e.setHint("YUEL:ADD:... / YUEL:PAY:... 等");
        e.setTextColor(UiKit.text());
        e.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 10), UiKit.dp(this, 20), 0);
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
        } catch (Exception e) { result.setText("读取图片失败：" + e.getMessage()); }
    }

    private void renderHistory() {
        if (history == null) return;
        history.removeAllViews();
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "扫码记录（真实落库，最多 50 条）", 14, UiKit.brand(), true));
        Cursor cu = YuelRepo.get(this).db().scans();
        int n = 0;
        try {
            while (cu.moveToNext()) {
                final String content = cu.getString(0), kind = cu.getString(1), res = cu.getString(2);
                long ts = cu.getLong(3);
                String when = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
                        .format(new java.util.Date(ts));
                TextView t = UiKit.text(this, when + "  " + kind + "  " + res, 12, UiKit.text(), false);
                t.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 6));
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                                .setText(content); toast("已复制二维码内容"); } catch (Throwable ignored) {}
                    }
                });
                c.addView(t); n++;
            }
        } finally { cu.close(); }
        if (n == 0) c.addView(UiKit.text(this, "暂无扫码记录", 12, UiKit.sub(), false));
        history.addView(c);
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); } catch (Throwable ignored) {} }
}
