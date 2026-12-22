package com.yuel.app.ui;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelTransport;

/** 真实文件传输：SAF 选文件 → TCP 发到局域网对端；接收文件落 files 目录并入库。 */
public final class TransferActivity extends AppCompatActivity implements YuelBus.Listener {
    private static final int PICK = 72;
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 20), UiKit.dp(this, 16), UiKit.dp(this, 16));
        root.addView(UiKit.text(this, "文件传输（局域网 TCP 19877）", 18, UiKit.text(), true));
        TextView pick = UiKit.button(this, "选择文件并发送", UiKit.brand());
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i, "选择文件"), PICK);
            }
        });
        root.addView(pick);
        TextView hello = UiKit.button(this, "刷新局域网发现", UiKit.green());
        hello.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // 3.7.0：清理僵尸对端 + 立即 HELLO + 重绘列表，按钮不再只弹 toast
                int n = YuelRepo.get(TransferActivity.this).refreshDiscovery();
                render();
                toast(n > 0 ? "已刷新发现，清除 " + n + " 条过期设备" : "已刷新局域网发现");
            }
        });
        root.addView(hello);
        list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        setContentView(root);
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { render(); }

    private void render() {
        list.removeAllViews();
        YuelRepo r = YuelRepo.get(this);
        LinearLayout c = UiKit.card(this);
        java.util.List<YuelModels.Peer> ps = r.activePeers();
        c.addView(UiKit.text(this, "在线对端 " + ps.size() + " 台", 14, UiKit.brand(), true));
        for (YuelModels.Peer p : ps)
            c.addView(UiKit.text(this, p.name + " · " + p.ip
                    + (p.status == null || p.status.isEmpty() ? "" : " · " + p.status),
                    12, UiKit.sub(), false));
        c.addView(UiKit.text(this, YuelTransport.get().status(), 12, UiKit.sub(), false));
        list.addView(c);
        LinearLayout f = UiKit.card(this);
        f.addView(UiKit.text(this, "接收记录", 14, UiKit.text(), true));
        int n = 0;
        Cursor cu = r.db().raw("SELECT body FROM messages WHERE type=3 ORDER BY ts DESC LIMIT 30", null);
        try {
            while (cu.moveToNext()) {
                String body = cu.getString(0) == null ? "" : cu.getString(0);
                String[] seg = body.split("\\|", 4);
                String nm = seg.length > 2 ? seg[2]
                        : (body.length() > 42 ? body.substring(0, 42) + "…" : body);
                if (nm.isEmpty()) nm = "接收文件";
                f.addView(UiKit.text(this, "📎 " + nm
                        + (seg.length > 3 && !seg[3].isEmpty() ? " · 已落盘" : ""),
                        12, UiKit.sub(), false));
                n++;
            }
        } finally { cu.close(); }
        if (n == 0) f.addView(UiKit.text(this, "暂无接收文件", 12, UiKit.sub(), false));
        list.addView(f);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            String name = "file";
            Cursor c = getContentResolver().query(u, null, null, null, null);
            if (c != null) {
                try { if (c.moveToFirst()) { int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0) name = c.getString(i); } }
                finally { c.close(); }
            }
            long size = 0;
            Cursor c2 = getContentResolver().query(u, null, null, null, null);
            if (c2 != null) {
                try { if (c2.moveToFirst()) { int i = c2.getColumnIndex(OpenableColumns.SIZE); if (i >= 0) size = c2.getLong(i); } }
                finally { c2.close(); }
            }
            if (size <= 0) size = getContentResolver().openInputStream(u).available();
            boolean ok = YuelTransport.get().sendFile(getContentResolver().openInputStream(u), name, size);
            toast(ok ? "已通过 TCP 发送 " + name : "未发现局域网对端，先到消息页刷新发现");
        } catch (Exception e) { toast("发送失败：" + e.getMessage()); }
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
