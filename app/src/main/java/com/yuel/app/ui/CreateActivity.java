package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.data.YuelRepo;

/** 真实创建群聊 / 频道：落 SQLite conversations 表。 */
public final class CreateActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        final int kind = getIntent().getIntExtra("kind", 1);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 24), UiKit.dp(this, 18), UiKit.dp(this, 18));
        root.addView(UiKit.text(this, kind == 2 ? "创建频道" : "创建群聊", 20, UiKit.text(), true));
        final EditText e = new EditText(this);
        e.setHint(kind == 2 ? "频道名称" : "群聊名称"); e.setTextColor(UiKit.text()); root.addView(e);
        TextView ok = UiKit.button(this, "创建", UiKit.brand());
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String n = e.getText().toString().trim();
                if (n.isEmpty()) { e.setError("必填"); return; }
                String cid = YuelRepo.get(CreateActivity.this).createConv(n, kind);
                Intent i = new Intent(CreateActivity.this, kind == 2 ? ChannelActivity.class : ChatActivity.class);
                i.putExtra("conv", cid); startActivity(i); finish();
            }
        });
        root.addView(ok);
        setContentView(root);
    }
}
