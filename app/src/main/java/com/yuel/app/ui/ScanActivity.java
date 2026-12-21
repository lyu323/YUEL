package com.yuel.app.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.net.YuelQr;

/** 扫一扫：真实相机扫码（默认）+ 相册二维码识别兜底，统一走 YuelRouter。 */
public final class ScanActivity extends AppCompatActivity {
    private static final int PICK = 71;
    private TextView result;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 24), UiKit.dp(this, 18), UiKit.dp(this, 18));
        TextView t = UiKit.text(this, "扫一扫", 20, UiKit.text(), true);
        t.setPadding(0, 0, 0, UiKit.dp(this, 14)); root.addView(t);
        result = UiKit.text(this, "使用相机实时识别 YUEL 二维码 / 名片 / 收款码", 14, UiKit.sub(), false);
        result.setPadding(0, 0, 0, UiKit.dp(this, 18)); root.addView(result);
        TextView cam = UiKit.button(this, "打开相机扫码", UiKit.brand());
        cam.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(ScanActivity.this, CameraScanActivity.class)); }
        });
        root.addView(cam);
        TextView pick = UiKit.button(this, "从相册选择二维码", UiKit.green());
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i, "选择二维码"), PICK);
            }
        });
        root.addView(pick);
        TextView my = UiKit.button(this, "显示我的二维码", UiKit.brand());
        my.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(ScanActivity.this, QrActivity.class)); }
        });
        root.addView(my);
        setContentView(root);
        // 直接进入相机扫码（修复之前"不能扫码"：只有相册选图）
        startActivity(new Intent(this, CameraScanActivity.class));
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 1;
            Bitmap bm = BitmapFactory.decodeStream(getContentResolver().openInputStream(u), null, o);
            String s = YuelQr.decodeSmart(bm);
            if (s == null) { result.setText("未识别到二维码，可换清晰原图再试"); return; }
            result.setText("识别结果：" + s);
            String msg = com.yuel.app.data.YuelRepo.get(this).applyQr(s);
            result.setText(result.getText() + "\n" + msg);
            toast(msg);
        } catch (Exception e) { result.setText("读取图片失败：" + e.getMessage()); }
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); } catch (Throwable ignored) {} }
}
