package com.yuel.app.ui;

import android.os.Bundle;

import com.yuel.app.data.YuelRepo;

/** 频道会话：与普通聊天共用真实 DB / 加密 / 局域网发送链路。 */
public final class ChannelActivity extends ChatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        YuelRepo r = YuelRepo.get(this);
        if (r.db().messages(convId).isEmpty())
            r.insertLocalMessage(convId, "欢迎进入频道，消息经 YEC/1 加密后广播到局域网", 0);
    }
}
