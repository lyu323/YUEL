package com.yuel.app.ui;

import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelQr;

/** 真实扫一扫：从相册选二维码图片，ZXing 解码后按 YUEL: 协议执行真实动作。 */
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
        result = UiKit.text(this, "选择含 YUEL 二维码的图片进行识别", 14, UiKit.sub(), false);
        result.setPadding(0, 0, 0, UiKit.dp(this, 18)); root.addView(result);
        TextView pick = UiKit.button(this, "从相册选择二维码", UiKit.brand());
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i, "选择二维码"), PICK);
            }
        });
        root.addView(pick);
        TextView my = UiKit.button(this, "显示我的二维码", UiKit.green());
        my.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(ScanActivity.this, QrActivity.class)); }
        });
        root.addView(my);
        setContentView(root);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 2;
            Bitmap bm = BitmapFactory.decodeStream(getContentResolver().openInputStream(u), null, o);
            String s = YuelQr.decode(bm);
            if (s == null) { result.setText("未识别到二维码"); return; }
            result.setText("识别结果：" + s);
            apply(s);
        } catch (Exception e) { result.setText("读取图片失败"); }
    }

    private void apply(String s) {
        YuelRepo r = YuelRepo.get(this);
        if (s.startsWith("YUEL:ADD:")) {
            String[] p = s.split(":", 4);
            String id = p.length > 2 ? p[2] : "", name = p.length > 3 ? p[3] : id;
            if (r.addContact(id, name)) {
                String cid = r.findOrCreateConv(id, name, 0);
                toast("已添加 " + name);
                Intent i = new Intent(this, ChatActivity.class); i.putExtra("conv", cid); startActivity(i);
            }
        } else if (s.startsWith("YUEL:PAY:")) {
            String[] p = s.split(":", 4);
            double amount = 0; try { amount = Double.parseDouble(p.length > 2 ? p[2] : "0"); } catch (Exception ignored) {}
            if (amount > 0) { r.receive("扫码收款", amount, p.length > 3 ? p[3] : ""); toast("已记账收款 " + amount); }
        } else toast("已识别：" + s);
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
