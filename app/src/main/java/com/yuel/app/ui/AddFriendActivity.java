package com.yuel.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelQr;

import java.util.ArrayList;
import java.util.List;

/** 加好友/群（对应图5）：真实局域网发现推荐 + 按 YUEL 号搜索 + 二维码名片 +
 *  通讯录匹配，全部落库并建定向会话，无任何演示好友。 */
public final class AddFriendActivity extends AppCompatActivity implements YuelBus.Listener {
    private LinearLayout box;
    private EditText searchInput;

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
        TextView title = UiKit.text(this, "加好友", 18, UiKit.text(), true);
        title.setGravity(Gravity.CENTER); title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(title);
        ImageView more = new ImageView(this); more.setImageResource(R.drawable.ic_more);
        more.setLayoutParams(new LinearLayout.LayoutParams(dd(22), dd(22)));
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int n = YuelRepo.get(AddFriendActivity.this).refreshDiscovery();
                toast(n > 0 ? "已刷新发现，清除 " + n + " 条过期设备" : "已刷新局域网发现");
                render();
            }
        });
        top.addView(more);
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));
        View line = new View(this); line.setBackgroundColor(UiKit.line());
        root.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, dd(1))));
        // 搜索卡
        LinearLayout searchBar = new LinearLayout(this); searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBackground(round(UiKit.surface(), 14));
        searchBar.setPadding(dd(14), dd(6), dd(6), dd(6));
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(-1, -2);
        sbp.setMargins(dd(16), dd(16), dd(16), dd(12)); searchBar.setLayoutParams(sbp);
        searchInput = new EditText(this); searchInput.setHint("输入 YUEL 号、昵称或关键词");
        searchInput.setHintTextColor(UiKit.sub()); searchInput.setTextColor(UiKit.text());
        searchInput.setTextSize(14); searchInput.setBackground(null); searchInput.setSingleLine(true);
        searchInput.setPadding(dd(6), dd(8), dd(6), dd(8));
        searchInput.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        searchBar.addView(searchInput);
        TextView go = UiKit.text(this, "搜索", 14, UiKit.brand(), true);
        go.setPadding(dd(12), dd(8), dd(10), dd(8));
        go.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { doSearch(); } });
        searchBar.addView(go);
        root.addView(searchBar);
        box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dd(16), 0, dd(16), dd(26)); root.addView(box);
        setContentView(sv);
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { render(); }
    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable round(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dd(r)); return d;
    }
    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = round(UiKit.surface(), 16);
        d.setStroke(Math.max(1, dd(1)), UiKit.line()); l.setBackground(d);
        l.setPadding(dd(16), dd(14), dd(16), dd(14));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dd(14); l.setLayoutParams(p); return l;
    }
    private TextView addPill() {
        TextView t = UiKit.text(this, "添加", 13, UiKit.brand(), true);
        GradientDrawable d = round(0x00000000, 999);
        d.setStroke(Math.max(1, dd(1)), UiKit.brand()); t.setBackground(d);
        t.setGravity(Gravity.CENTER); t.setPadding(dd(18), dd(7), dd(18), dd(7));
        return t;
    }
    private TextView avatar(String letter, int color) {
        TextView t = UiKit.text(this, letter, 18, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER); t.setBackground(round(color, 999));
        t.setLayoutParams(new LinearLayout.LayoutParams(dd(48), dd(48))); return t;
    }

    private void render() {
        YecStabilityGuard.guardUi(box, new Runnable() { @Override public void run() { draw(); } });
    }
    private void draw() {
        box.removeAllViews();
        final YuelRepo r = YuelRepo.get(this);
        // 3.5.0 推荐好友：只取心跳窗口内的活跃对端并同名去重，
        // 两台设备看到同一份在线列表，不再各自显示重装前的旧 IP 条目
        LinearLayout rec = card();
        LinearLayout recHead = new LinearLayout(this); recHead.setOrientation(LinearLayout.HORIZONTAL);
        recHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView recTitle = UiKit.text(this, "推荐好友", 15, UiKit.text(), true);
        recTitle.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        recHead.addView(recTitle);
        TextView refresh = UiKit.text(this, "刷新 ↻", 12, UiKit.brand(), true);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int n = r.refreshDiscovery(); render();
                toast(n > 0 ? "已清除 " + n + " 条过期设备" : "已重新广播发现包");
            }
        });
        recHead.addView(refresh);
        rec.addView(recHead);
        rec.addView(UiKit.gap(this, 6));
        final List<YuelModels.Peer> ps = r.activePeers();
        int[] cs = {0xFF5B9BFF, 0xFF9B6BFF, 0xFF20C88A, 0xFFFFA72B, 0xFF4C9BFF};
        for (int i = 0; i < ps.size(); i++) {
            final YuelModels.Peer p = ps.get(i);
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dd(9), 0, dd(9));
            String letter = p.name == null || p.name.isEmpty() ? "?" : p.name.substring(0, 1);
            row.addView(avatar(letter, cs[i % cs.length]));
            LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
            mp.leftMargin = dd(12); mid.setLayoutParams(mp);
            mid.addView(UiKit.text(this, p.name == null ? p.id : p.name, 15, UiKit.text(), true));
            mid.addView(UiKit.text(this, (p.ip != null && p.ip.startsWith("bt:")
                    ? "蓝牙可达 · " : "在线 · ") + (p.ip == null ? p.id : p.ip)
                    + (p.status == null || p.status.isEmpty() ? "" : " · " + p.status)
                    + (p.city == null || p.city.isEmpty() ? "" : " · " + p.city)
                    + " · " + (System.currentTimeMillis() - p.lastSeen) / 1000L + "秒前心跳", 11, UiKit.sub(), false));
            row.addView(mid);
            TextView add = addPill();
            add.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { addPeer(p); }
            });
            row.addView(add);
            rec.addView(row);
        }
        if (ps.isEmpty()) {
            rec.addView(UiKit.text(this, "暂无推荐：两台设备同 WiFi 或蓝牙配对后均打开 YUEL 即可互相发现",
                    12, UiKit.sub(), false));
        }
        box.addView(rec);
        // 二维码名片：真实生成
        LinearLayout qc = card();
        qc.addView(UiKit.text(this, "二维码名片", 15, UiKit.text(), true));
        qc.addView(UiKit.gap(this, 10));
        LinearLayout qrRow = new LinearLayout(this); qrRow.setOrientation(LinearLayout.HORIZONTAL);
        qrRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(this); left.setOrientation(LinearLayout.VERTICAL);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        left.addView(UiKit.text(this, "我的二维码", 16, UiKit.text(), true));
        left.addView(UiKit.text(this, "扫一扫添加我", 12, UiKit.sub(), false));
        qrRow.addView(left);
        Bitmap bm = YuelQr.encode("YUEL:ADD:" + r.selfId() + ":" + r.selfName(), 220);
        if (bm != null) {
            ImageView iv = new ImageView(this); iv.setImageBitmap(bm);
            iv.setBackground(round(UiKit.surface2(), 8));
            iv.setLayoutParams(new LinearLayout.LayoutParams(dd(90), dd(90)));
            qrRow.addView(iv);
        }
        qc.addView(qrRow);
        qc.addView(UiKit.gap(this, 8));
        TextView show = UiKit.text(this, "查看大图 / 保存二维码", 13, UiKit.brand(), true);
        show.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(AddFriendActivity.this, QrActivity.class)); }
        });
        qc.addView(show);
        box.addView(qc);
        // 更多入口
        LinearLayout more = card();
        more.addView(iconRow("按条件查找", "⌕", new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(AddFriendActivity.this, "search"); }
        }));
        more.addView(iconRow("手机通讯录", "☰", new View.OnClickListener() {
            @Override public void onClick(View v) { contacts(); }
        }));
        more.addView(iconRow("扫对方名片", "▣", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(AddFriendActivity.this, ScanActivity.class)); }
        }));
        box.addView(more);
    }
    private LinearLayout iconRow(String label, String sym, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dd(10), 0, dd(10));
        TextView ic = UiKit.text(this, sym, 20, UiKit.brand(), true);
        ic.setGravity(Gravity.CENTER);
        ic.setLayoutParams(new LinearLayout.LayoutParams(dd(28), dd(28))); r.addView(ic);
        TextView t = UiKit.text(this, label, 14, UiKit.text(), true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.leftMargin = dd(12); t.setLayoutParams(p); r.addView(t);
        r.addView(UiKit.text(this, "›", 18, UiKit.sub(), false));
        r.setOnClickListener(click); return r;
    }
    private void addPeer(final YuelModels.Peer p) {
        YuelRepo repo = YuelRepo.get(this);
        repo.addPeerAsContact(p.id);
        String cid = repo.findOrCreateConv(p.id, p.name, 0);
        toast("已添加 " + p.name + "，定向会话已建立");
        Intent i = new Intent(this, ChatActivity.class); i.putExtra("conv", cid);
        startActivity(i);
    }
    private void doSearch() {
        final String q = searchInput.getText().toString().trim();
        if (q.isEmpty()) { toast("请输入 YUEL 号或关键词"); return; }
        final YuelRepo r = YuelRepo.get(this);
        List<String> names = new ArrayList<>();
        List<String> subs = new ArrayList<>();
        final List<String> ids = new ArrayList<>();   // 与结果同序的真实 id
        final List<YuelModels.Peer> peers = new ArrayList<>(); // 局域网项（可空占位）
        Cursor cu = r.db().raw("SELECT id,name FROM contacts WHERE name LIKE ? OR id LIKE ?",
                new String[]{"%" + q + "%", "%" + q + "%"});
        try { while (cu.moveToNext()) {
            ids.add(cu.getString(0)); peers.add(null);
            names.add(cu.getString(1)); subs.add("本机联系人 · " + cu.getString(0)); } }
        finally { cu.close(); }
        for (YuelModels.Peer p : r.activePeers())
            if (p.name != null && p.name.contains(q)) {
                ids.add(p.id); peers.add(p);
                names.add(p.name); subs.add("局域网在线 · " + p.ip);
            }
        if (names.isEmpty()) {
            new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("未找到匹配")
                .setMessage("没有匹配的联系人，可按输入的 YUEL 号直接添加并创建会话")
                .setPositiveButton("按 YUEL 号添加", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (!r.addContact(q, q)) { toast("ID 无效或不能添加自己"); return; }
                        String cid = r.findOrCreateConv(q, q, 0);
                        Intent i = new Intent(AddFriendActivity.this, ChatActivity.class);
                        i.putExtra("conv", cid); startActivity(i);
                    }
                }).setNegativeButton("取消", null).show();
            return;
        }
        final String[] arr = names.toArray(new String[0]);
        final String[] sub = subs.toArray(new String[0]);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("搜索结果（真实联系人）")
            .setItems(sub, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    // 3.6.0：点结果直接建立定向会话，不再是「弹个名字 + 回填输入框」的无效动作
                    final String id = ids.get(w);
                    YuelModels.Peer pp = peers.get(w);
                    if (pp != null) r.addPeerAsContact(id);
                    String cid = r.findOrCreateConv(id, arr[w], 0);
                    toast("已打开与 " + arr[w] + " 的会话");
                    Intent i = new Intent(AddFriendActivity.this, ChatActivity.class);
                    i.putExtra("conv", cid); startActivity(i);
                }
            }).show();
    }
    /** 通讯录匹配：真实读取系统联系人，只在本机 YUEL 联系人里找同名，不伪造好友 */
    private void contacts() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.READ_CONTACTS}, 95);
            return;
        }
        List<String> ns = new ArrayList<>();
        Cursor c = null;
        try {
            c = getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts.DISPLAY_NAME}, null, null, null);
            if (c != null) while (c.moveToNext() && ns.size() < 40) {
                String n = c.getString(0); if (n != null && !n.isEmpty() && !ns.contains(n)) ns.add(n);
            }
        } catch (Throwable ignored) {
        } finally { if (c != null) try { c.close(); } catch (Throwable ignored) {} }
        YuelRepo r = YuelRepo.get(this);
        List<String> matched = new ArrayList<>();
        for (String n : ns) {
            Cursor m = r.db().raw("SELECT id FROM contacts WHERE name=?", new String[]{n});
            try { if (m.moveToFirst()) matched.add(n); } finally { m.close(); }
        }
        String msg = "系统通讯录 " + ns.size() + " 位 · 匹配到本机 YUEL 联系人 " + matched.size() + " 位";
        if (matched.isEmpty()) {
            new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("手机通讯录")
                .setMessage(msg + "\n可先用「推荐好友」添加局域网对端，再用他们的昵称存进通讯录。")
                .setPositiveButton("知道了", null).show();
            return;
        }
        final String[] arr = matched.toArray(new String[0]);
        final YuelRepo fr = r;
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("手机通讯录 · " + msg)
            .setItems(arr, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    // 3.6.0 匹配结果可直接打开真实会话，不再只是看一眼统计
                    android.database.Cursor cc = fr.db().raw("SELECT id FROM contacts WHERE name=?",
                            new String[]{arr[w]});
                    String id = "";
                    try { if (cc.moveToFirst()) id = cc.getString(0); } finally { cc.close(); }
                    if (id.isEmpty()) return;
                    String cid = fr.findOrCreateConv(id, arr[w], 0);
                    Intent it = new Intent(AddFriendActivity.this, ChatActivity.class);
                    it.putExtra("conv", cid); startActivity(it);
                }
            }).setNegativeButton("关闭", null).show();
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == 95 && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) contacts();
        else if (r == 95) toast("未获得通讯录权限");
    }
    private void toast(String s) { try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show(); } catch (Throwable ignored) {} }
}
