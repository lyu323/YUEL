# YUEL 2.9.0 · 送达修复 / 加号面板 / 钱包 / 二维码 / 装扮 / 两系统

## 1 图一/图二：对端离线、后台、滑掉后台后收不到，上线也收不到
根因（真实定位）：
1. `undelivered()` 里 `COALESCE(attempts,0)<8`：3s 一轮重试，约 24s 后消息被**永久放弃**。
2. 传输监听是 Application 里的 daemon 线程，App 退到后台/从最近任务滑掉后进程被回收，
   UDP 监听与重试线程一起消失；对端上线发的 HELLO 也没人接。

修复：
- 新增 `net/YuelService` 前台服务（低优先级常驻通知、START_STICKY、
  `android:stopWithTask="false"`、`onTaskRemoved` 用 AlarmManager 兜底重启、开机/包更新恢复接收器）；
  `YuelApp` 与 `MainActivity`/`ChatActivity` 前台都调用 `YuelService.ensure()`。
- DB v5 加 `last_attempt`；`undelivered(since, now)` 去掉次数上限，改为
  `3s → 10s → 60s` 退避（attempts 分档），24h 内一直补；`resetBackoff()` 在对端上线时清零立即补发。
- `YuelRepo.retryUndelivered(String targetIp)`：全通道之外再向刚上线的 IP 单播一遍；
  `onPacket` 收到**任意 HELLO** 都触发定向补发，不再只判 reply==1。
- `YuelRepo.wakeLink()` / `YuelTransport.wake()`：页面回前台、服务重启立即发 HELLO + 补发。
- `YuelTransport.subnetBroadcast()` 由 DHCP 信息推导子网广播地址，与 255.255.255.255、
  已知对端单播一起发，规避 AP 隔离。
- 幂等不变：序号写在 YEC 密文里，对端防重放窗口命中 DUP 只补 ack，不会插入重复消息。

## 2 图三：聊天加号面板
`activity_chat.xml` 增加 `plus_panel`（默认 GONE），点 + 展开：
- 第一页：4 张大圆角功能卡（相录/拍摄/语音通话/位置）＋快捷行与两个圆形 + 钮；
- 第二页：2 行 × 4 列网格（相册/相机/文件/红包/转账/位置/语音/视频），竖分隔线；
- 底部蓝色/灰色页码指示，可点可按页滑动，返回键先收面板。
真实动作：相册选图 → 私有目录 → YEC 图片消息；相机 `ACTION_IMAGE_CAPTURE` +
`androidx.core.content.FileProvider`（`res/xml/file_paths.xml`）真实落图；
文件走 TransferActivity(TCP)；位置用 LocationManager 上次定位（运行时权限）发真实坐标；
语音/视频用系统选择器取真实文件后按文件协议发送；红包/转账弹金额+备注真实写本地账本
并写入"收付款记录"会话；语音通话给出能力边界并提供链路诊断入口。

## 3 图四：钱包重制（真实数据）
顶栏居中「钱包」＋卡包入口；蓝色渐变总资产卡（总资产＝真实账本余额、右上本月支出环、
底部余额与"银行卡 N 张"取 `cards` 表）；四宫格收付款/转账/红包/银行卡；
「最近交易」取 `wallet()` 最新 5 笔（标题、MM-dd、真实金额、类别色）；
「查看全部账单」弹窗含 4 类筛选、收入/支出/累计充值统计、充值、扫码付款、复制账单、长按删除。
真实统计门面：`monthExpense()`（本月负向流水聚合）、`cardCount()`、`walletCount()`、
`rechargeTotal()`、`walletRechargeCount()`，全部 SQLite 计算，无写死金额。

## 4 二维码系统 / 钱包系统完善
- `YuelQr.signedPay(amount,name)` 用 LAN 共享密钥经 HKDF 派生 8 字节绑定签名；
  `verifyPay` 篡改 fail-closed、兼容旧 4 段格式；`kindOf` 协议识别；`encodeStyled` 彩色码；
  `selfTest` 生成→解析往返 + 签名 + 篡改拒绝。
- `YuelRouter` 对 PAY 校验签名，ADD/PAY/JOIN/CARD 加 10 分钟同码幂等（`scans` 表
  `recentScan`），防止收款码重复入账；JOIN 支持已有频道 ID；新增 `PROTOCOLS` 常量。
- `QrActivity` 五类码（名片/收款/频道/文本/卡券）、保存相册/复制/分享/扫一扫/扫码记录。
- 钱包收付款码改用 `signedPay`，与路由校验闭环；红包/转账/充值/复制/删除继续接真实能力。

## 5 个性装扮没有效果
根因：`dress_active` 只在装扮页写入 settings，UI 层没有任何读取。
新增 `ui/YuelDress`：按 active id 真实改变我方气泡渐变色/圆角（海洋、夜色、极简、金边、猫爪）、
强调色，星野/金边加头像框环形描边，猫爪加挂件。`UiKit.bubble/textBubble/dressAvatar` 与
`MainActivity.drawProfile` 接入，抽屉状态行显示当前装扮；`YuelBus.post("dress")` 触发重绘。

## 6 两个系统
- YEC/1 自检新增「未送达补发退避契约」（真实执行 `undelivered(since,now)` + `pendingCount`）、
  「二维码签名与编解码契约」(`YuelQr.selfTest`)、「装扮生效映射契约」(`YuelDress.selfTest`)。
- YU盾 报告 13 项，新增「系统与链路守护」：前台服务状态、`YuelTransport.status()`（含待送达包数）、
  `YuelDress.status(c)`、`YuelStorage.status(c)`；selfTest 改为 `r.size() >= 13`。

## 验证
300 项静态审计全过；versionName 2.9.0 / versionCode 11；签名与仓库 keystore 一致，可覆盖 2.8.0。

## 边界
共享密钥随 APK 公开，二维码签名只防篡改不做身份认证；钱包仅本地账本；
图片跨设备仅显示占位；蓝牙需配对授权；用户可在系统设置强制停止前台服务，此时需重新打开 App。
