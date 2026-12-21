# YUEL 2.3.0 · 两个核心系统详解

## 一、YEC/1 自研加密系统（`core/yec`，10 个类）

| 类 | 核心 |
| --- | --- |
| `Yec` | 中枢：`YEC/1.0.0`、11 路域分离、28 项自检聚合 |
| `YecCipher` | HKDF-SHA256 派生、AES-256-GCM、12B nonce/128bit tag、AAD = 域+canonical(from,to)+seq+nonce |
| `YecReplayWindow` | 64 位滑动窗口，重复/过旧 fail-closed |
| `YecKeyVault` | AndroidKeyStore AES-256 主密钥封装随机内容密钥 + 安装级固定身份 |
| `YecCrypto` | 封装/解封/拒绝计数、防重放接入 |
| `YecIntegrity` | 4KB 分块逐块 SHA-256 + 总摘要 |
| `YecMetrics` | 纯计数 + JSON 快照 |
| `YecStabilityGuard` | 主线程守卫、600 字限长、2s 诊断限频 |
| `YecLifecycleContract` | 双击退出 → 回桌面 + `finishAndRemoveTask()` 清栈 |
| `YecRuntime` | 8 组件串行 init |

**2.2.0 真实跨设备链路**：`YuelRepo.send()` 用 `YecCrypto.sealLan(c,"msg",selfId,"broadcast",body)`
（协议级共享密钥 `YecKeyVault.lanKey()` + 跨重启单调序号 + 域分离 AAD）封装后经 UDP 发出；
对端 `YuelRepo.onPacket()` 调 `YecCrypto.openLan(c,"msg","broadcast",from,token)`，
按 `(域|发送者)` 独立窗口防重放，篡改/重放/跨域一律拒绝；
通过后落 SQLite、回 ack、发通知并广播 `YuelBus` 刷新前台页面。
设备本地 Keystore 内容密钥仍用于本地封装与自检，二者职责分离。

## 二、YU盾 / YUS（`core/yus`，4 个类）

`YuShield` 生成 12 项报告并联动 `Yec.selfTest()`；`YuShieldPolicy` 三级语义色；
`YuShieldReport` 明细限长；`YuShieldBoundary` su 通道只读探测、危险命令黑名单 11 条、不申请 root。

## 三、联动
`YuelApp.onCreate` 串行装 YEC → 真实数据层 → 传输层；安全中心展示 `YuShield.report()`
（内含 YEC 自检 + 传输状态 + 事件总线计数），语义色由 `YuShieldPolicy.levelColor` 输出。
