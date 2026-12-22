# YUEL 3.11.0 · 身份稳定与会话隔离

## 1 每次更新后冒出新账号
两套身份源是根因：

| | 旧 | 新 |
|---|---|---|
| 网络 `from` | `activeAccount().id`，由 `seed()` 的随机 UUID (`yuel_salt` in SQLite) 派生 | `settings.yuel_id` = `y_` + `YecKeyVault.identity()` |
| 加密身份 | `YecKeyVault` SharedPreferences `K_SALT` | 同一份 |

覆盖升级/备份恢复一旦让 SQLite 重建，`onCreate → seed()` 生成新 UUID，
`selfId()` 随之变化；`YecProtocol` 的 `from`、`YecCrypto.sealLan` 的发送者、
HELLO 的 `id` 全跟着变。对端按 `from` 隔离防重放窗口，也按 `from` 找会话，
于是把本机当成一个全新好友 —— 用户看到的「每次更新发新信息过来又是另一个新账号」。

修复：
- `YuelDb.stableId()` = `"y_" + YecKeyVault.identity(ctx)`，identity 由 SharedPreferences
  里安装级固定 salt 经 HKDF 派生，覆盖升级不变；
- `YuelRepo.selfId()` 只读 `settings.yuel_id`，缺失/非法时用 `stableId()` 补齐并回写，
  **不再依赖 accounts 表内容**；
- `seed()` 用 `stableId()` 生成账号 id 与 `yuel_salt`（与身份同源）；
  `ensureAccount()` 保证存在 `id == selfId()` 的账号行，让昵称/头像更新不落空；
- `switchAccount()` 显式写 `yuel_id`，只有用户主动切换才换身份；
- **DB v13 一次性归一**：把 active 账号行、yuel_id 对齐到 stableId，删除冲突/幽灵账号行，
  同步 `conversations.peer_id` 与 `purses.peer` 的旧引用。

## 2 好友消息显示成「收付款记录」
`u_wallet`（以及所有 `u_` 前缀）是**本机账本/系统会话**，是硬编码字符串，
两台设备上的 id 完全相同。旧 `sendEx` 把 `conv` 原样发到网络：

```
发送方: sendEx("u_wallet", ...) → {"conv":"u_wallet", "from":"y_xxx", ...}
接收方: conv("u_wallet") 命中自己的收付款记录会话
        ensureConv("u_wallet", ...) 因 cv != null 直接 return
        → 消息落进「收付款记录」
```

截图里那一串「友 1」、语音 1 秒、图片，就是对方在它的账本页发消息后串过来的；
`sendReceipt` 在 `p.conv` 为空时也回退到 `u_wallet`，同样会串台。

修复（统一 `isLocalConv(cid) = cid 为空 || cid.startsWith("u_")`）：
- 发送侧：`sendEx` / `sendMedia` / `transfer` 对 `u_` 会话直接拒绝网络化；
  `ensureConv` 拒绝 `u_` cid；
- 接收侧：`conv` 为空/`u_` 前缀，或已有会话的 `peer_id` 是 `u_`（污染），
  一律 `findOrCreateConv(from, cname, 0)` 按真实对端 id 找/建聊天会话；
  并读取发送方的 `cname` 作为会话名；
- `sendReceipt` 不再回退 `u_wallet`，`insertReceiptIfAbsent` 也拒写 `u_` 会话；
- **DB v13 清理**：删除 `u_wallet` 会话里 `local=0` 的串台网络消息，只留本地账本记录；
  清零该会话角标；
- **聊天页**：账本会话输入栏改 hint、状态栏固定提示且 `updateState()` 早退不被覆盖，
  加号面板动作拦截并引导回好友聊天页；`more()` 菜单里的「清空本机账本记录」保留。

## 3 会话自愈加严
`healConversationPeer` 此前只按昵称唯一匹配就把 `peer_id` 迁到新 id。
现在先查旧 peer_id 是否仍在 30 秒心跳窗口内，在线则不迁移，
避免两台都在线的真好友互相抢会话。

## 验证与边界
静态审计 477 项；YEC 新增「安装级唯一身份契约」「本机账本会话隔离契约」；
YU盾 27 项含「身份与会话隔离守护」；版本 3.11.0 / versionCode 24。
一次性归一后身份固定；v13 会清掉过去被串进账本会话的网络消息
（原始会话在发送方那边，不影响好友聊天与本地账本）。
实时通话仍需同一 WiFi 直连 IP；钱包仍是本地账本。
