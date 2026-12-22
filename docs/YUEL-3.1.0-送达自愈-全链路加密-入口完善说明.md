# YUEL 3.1.0 · 五个问题的修复与完善

## 1 钱包里的「充值」不见了
充值能力一直在（`YuelRepo.recharge`、`WalletActivity.recharge`），但 2.9.0 钱包重制后
入口被挪进「查看全部账单」弹窗的动作条，主页四宫格只有 收付款/转账/红包/银行卡。
3.1.0 主页改为五宫格，把「充值」放回主页；账单弹窗里的充值入口保留，两处都接真实本地账本。

## 2 一直「发送中」、对面发来也收不到（核心死锁）
**根因**：`YecCrypto` 的防重放窗口按 `msg|发送者` 存在内存里，序号来自每台设备自己的
单调计数器。一端重装/清数据后序号从 1 重来，另一端窗口 `highest` 已经很高，
新包 `seq <= highest-64` 被 `inspect()` 判为过旧 → 解封失败 → 不回 ack、不落库；
发送方 `retryUndelivered()` 又只会补发**同一份旧密文**，于是双方永远卡死，
表现就是"一直发送中 + 对面消息也收不到"。

**修复（三层）**：
1. `YecKeyVault.epoch()` 安装级随机纪元（重装/清数据必变），随 msg 包与 HELLO 发送；
   `YecCrypto.openLanEpoch()` 用 `domain|from|ep:纪元` 作窗口 key，新纪元用新窗口，
   序号回退不再误判；`resyncPeer()` 在收到 HELLO 时清掉同发送者的旧窗口。
2. 解封失败（非重复窗口）回 `t="resync"` 控制包；发送方 `resendPacket()` 从 messages 表
   取回原消息体、按当前纪元重新 `sealLan()`、替换 `packet` 并立即补发 + 宣告上线，
   媒体包重封装时只带索引串不带本机绝对路径。
3. UI 真实化：未送达超 10 秒显示「未送达 · 点按重试」，点击 `wakeLink()` +
   `resendPacket()` + `retryUndelivered()`；聊天页每 3 秒刷新一次送达状态。
   安全中心也提供「一键重连 · 立即补发待送达包」。

## 3 点账号安全中心跳回抽屉页
抽屉里原本没有「账号安全中心」项，只能 设置 → 账号安全 进入；安全中心页在自检或
报告生成抛异常时会启动即崩，系统退回上一个页面（看起来就是抽屉）。
3.1.0：抽屉新增「账号安全中心」直达项并配真实图标（避免 `setImageResource(0)` 抛资源异常）；
设置页文案统一；`SecurityActivity` 改为整页 `guardUi` + 逐卡 `safeCard` 异常隔离，
单个自检项异常只显示"该项渲染异常"，绝不会再闪退；新增「加密覆盖守护」卡与一键重连按钮。

## 4 用上加密功能与两个系统
YEC/1（HKDF-SHA256 + AES-256-GCM + 域分离 + 防重放 + Keystore）与 YU盾/YUS
原本只覆盖 msg 域。3.1.0 补齐全链路：
- **msg 域**：消息本体，新增纪元隔离窗口（同上）。
- **voip 域**：`YecCipher.sealFrame/openFrame` 逐帧 AES-256-GCM，密钥由 `lanKey()`
  HKDF 派生 `yuel-voip-aes256gcm-v1`；语音 PCM 帧、摄像头 JPEG 帧、共享屏幕 JPEG 帧
  全部加密后才上 UDP，帧类型首字节仅作路由标记。
- **控制包 MAC**：`YecProtocol` 对 hello/ack/resync/purse/call 的规范字段做
  HMAC-SHA256 签名（`yuel-mac-hmacsha256-v1` 派生密钥），`accept()` fail-closed；
  仅旧版无签名的 hello/ack 放行以保兼容，涉及金额与通话状态的包一律拒绝。
- **YEC 自检**新增：voip 帧加密与 MAC、安装纪元与派生密钥、纪元隔离窗口解封、
  加密覆盖状态、领取与退还闭环等契约；`YecCrypto.coverage()` 给出真实计数。
- **YU盾 报告** 17 项，新增「加密覆盖守护」，安全中心直接展示。

## 5 继续完善整个 App
除上述四项外：钱包单据区与收发状态一致、设置页版本文案同步、协议兼容旧版、
`YuelRepo.status()` 增加加密覆盖与通话状态、CI 自查与静态审计同步升级到 3.1.0（353 项）。

## 边界
钱包仍是本地账本，不涉真实资金；通话与共享屏幕是同一局域网直连，无公网穿透/TURN/中继；
屏幕采集每次需用户授权；`allowBackup=true` 时纪元随备份恢复到另一台设备可能与旧窗口冲突，
此时 `resync` 重封装会自动解困。
