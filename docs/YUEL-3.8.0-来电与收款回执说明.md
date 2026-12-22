# YUEL 3.8.0 · 来电可达 + 收款回执

## 1 领取后要「发一条消息回来，显示已收款」
旧流程只回 `purse/claim` 控制包：发出方 `onPurseControl` 改单据状态、写一条收付款记录，
聊天里的橙金卡片从「等待对方领取」静默变成「已被接收」，**没有任何来自对端的消息**。

现在 `claimTransfer` 在控制包之外再 `sendReceipt(p)`：
用 `sendEx(conv, body, 7)` 发一条真实网络消息（YEC msg 域加密、pid ack、指数退避补发），
body 为 `{tid, amt, gift, label:"已收款"}`；发出方 `UiKit.bubble` 的 type=7 分支渲染
橙金宽卡片「✓ ¥金额 / 已收款 / 转账」，位置在左侧（来自对方）。
若控制包先于回执消息到达（或回执丢包），`insertReceiptIfAbsent` 按 `tid` 查重后
插入一条 `local=1, mine=0` 的同款卡片兜底，绝不重复插两条。

## 2 打电话对面不显示
主因是通话 invite 与聊天消息一样只靠 UDP 广播 + 定向单播；路由器/AP 隔离或丢包时
来电整个丢失，聊天靠补发能自愈而通话没有补发链路。次要原因是 Android 13/14 的
通知权限、全屏来电权限、电池优化与锁屏唤醒。

- **TCP 信令专线**：`YuelTransport.CALL_PORT = 19878`，独立 `callCtrlLoop` 监听，
  一行一 JSON 并复用 `YuelRepo.onPacket`（HMAC 准入、IP 自愈全继承）。
  `sendCallSignal(json, targetIp)` = 原 UDP 全通道 + 对 targetIp 与所有活跃对端的 TCP 定向投递，
  每个连接 1.5s 超时、独立线程，不阻塞信令调用方；`callSigStatus()` 暴露成功/失败计数。
- **回执重投**：`signalTo` 给非 invite/ring 的信令带 `sid`，接收方 `sendCallAck` 回
  `callack`，未收到则 800ms 重投最多 5 次。invite 仍用 `ring` 证明到达。
- **弹出与权限**：`YuelNotify.showCall` 持有 35s `FULL_WAKE_LOCK|ACQUIRE_CAUSES_WAKEUP`
  点亮锁屏；`YuelCallPermissions` 逐项检查 POST_NOTIFICATIONS、
  `NotificationManager.canUseFullScreenIntent()`（API34）、来电渠道、电池优化，
  通话页「来电权限自检 ›」与链路诊断「来电可达性」都能直达系统设置。
- 来电到达同时 `YuelService.ensure()` + `wakeLink()`，让主叫侧 IP/纪元立刻同步。

## 3 语音 / 视频 / 共享屏幕
- `CallActivity.onRequestPermissionsResult` → `YuelCall.restartMedia()`：
  动态授予 RECORD_AUDIO/CAMERA 后重启音频与摄像头采集；
  旧版 `startMedia()` 在授权前跑过一次失败即永久无声无画。
- 通话期间 `AudioManager.MODE_IN_COMMUNICATION`，`stopMedia` 恢复 `MODE_NORMAL`。
- Android 14 屏幕共享要求 mediaProjection 前台服务 `startForeground` 完成后才能
  `getMediaProjection()`；`startForegroundService` 异步，改为轮询 `YuelProjectionService.up()`
  就绪再取，最多等 2 秒，避免 SecurityException 导致共享屏幕点了没反应。

## 4 其他修复
聊天标题状态默认「在线」时不再重复拼成两段在线；转账卡片待领取倒计时
缩短为「23小时」并单行省略，消除「时」折行。

## 验证与边界
静态审计 441 项；YEC 新增通话信令专线 / 来电权限自检 / 收款回执 3 项契约；
YU盾 24 项含「来电与收款回执守护」；版本 3.8.0 / versionCode 21。
全屏来电权限在 Android 14 设备上仍需用户在系统里手动允许一次；
实时媒体帧仍需同一 WiFi 直连 IP，蓝牙链路不能承载媒体帧；
钱包依旧是本地账本，不涉真实资金。
