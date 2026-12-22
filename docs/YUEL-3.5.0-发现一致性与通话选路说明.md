# YUEL 3.5.0 · 四个问题的处理

## 1 图一图二局域网显示不一样
`peers` 表只增不减：设备重装、切换账号、DHCP 换 IP 后旧 id 不再上报心跳，但旧行仍在，
`peers()` 又按 last_seen 全量返回。因此 A 机看到 192.168.1.99 一条，B 机看到
192.168.1.4 / 192.168.1.3 两条同名「林囚宇」。

- `activePeers()`：只取 30 秒心跳窗口内、同名去重（保留最新）的活跃对端；
- DB v10 迁移 + `prunePeers()`：清掉 60 秒无心跳且未被会话引用的僵尸行；
- `YuelTransport.send()` 优先活跃 IP，历史 IP 仅按名字去重后兜底；
- 加好友页用 `activePeers()`，加「刷新 ↻」、显示"在线 · IP · N 秒前心跳"，
  顶栏「…」也改为真正的刷新发现（清僵尸 + 立即 HELLO）。

## 2 通话不了（图三「已重呼 10 次」、图四聊天正常）
聊天消息不带 `to` 字段，而通话 invite 带 `to=conv.peer_id` 并被 `onSignal` 严格比对
`selfId()`；`conv.peer_id` 是添加好友时写入的旧账号 id，对端重装/切账号后就不相等，
invite 被静默丢弃。`findIp()` 同样只查旧 peers 行，定向单播打向过期 IP。

- `invite(ctx, peer, kind, peerName)`：先 `refreshDiscovery()`，再用 `livePeer()` 按
  当前心跳 id → 会话名 → 任意在线 IP 选真实对端，`peerId` 用新 id；
- `onSignal` 去掉 `to` 过滤（`onPacket` 已丢本机回环，广播 invite 由状态机决定接听）；
- 接收方回 `ring`，主叫 `ringReceived` 后停重发、显示「对方已响铃」；
- `status()` 增加信令收发与回执计数，`setState` 把中文状态提示传给通话页；
- `peerIp` 在 accept 时仍会被包源 IP 覆盖，媒体通道不会绑到旧地址。

## 3 转账/红包 UI（参考图六）
旧卡片是 wrap_content 的窄竖条，金额/状态被挤没。改为 MATCH_PARENT 宽橙金气泡：
圆环勾 + `¥金额` + 状态 + 分隔线 + 底部「转账/红包」标签 + 45° 尖角。

| 单据 | 收到方（in） | 发出方（out） |
|---|---|---|
| pending | 未收款 · 点击领取 | 等待对方领取 |
| claimed | 已收款 | 已被接收 |
| refunded / expired | 已退还 / 已过期 · 未入账（灰） | 同左 |

`claimTransfer` 领取时写本地账本并 `sendControl(tid,"claim",...)` 回送；发出方
`onPurseControl` 收到后把 out 单据置为 claimed，聊天卡片经 YuelBus 自动变成「已被接收」，
同时记一条「已领取 · 对方转账 ¥X（已回送）」。钱包单据区文案同步。

## 4 其他完善
链路状态带活跃对端数；YU盾 21 项含「发现与通话路由守护」；通话自检补超时/重试常量；
静态审计 404 项；版本 3.5.0 / versionCode 18。

## 边界
两端都需打开过 App 让前台服务与 5 秒 HELLO 常驻；实时通话仍需同一 WiFi 直连 IP，
蓝牙链路不能承载媒体帧；全屏来电权限在部分 Android 14 设备需手动允许；
钱包仍是本地账本，不涉真实资金。
