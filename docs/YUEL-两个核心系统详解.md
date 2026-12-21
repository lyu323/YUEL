# YUEL 1.0.0 · 两个核心系统详解

## 一、YEC/1 自研加密系统（`core/yec`，10 个类）

| 类 | 核心 | 说明 |
| --- | --- | --- |
| `Yec` | 中枢 | `YEC/1.0.0`；11 路域分离 `msg/ratchet/vault/pay/voip/meta/identity/near/im/arch/share`；28 项自检聚合 |
| `YecCipher` | AES-256-GCM | HKDF-SHA256 派生、12B nonce/128bit tag、AAD = 域+canonical(from,to)+seq+nonce，Base64 令牌 v1 |
| `YecReplayWindow` | 64 位滑动窗口 | 窗口内乱序可接受，重复/过旧 fail-closed |
| `YecKeyVault` | Keystore 锚 | `AndroidKeyStore` AES-256 主密钥封装随机内容密钥；安装级固定身份；ROM 异常降级私有随机密钥 |
| `YecCrypto` | 门面 | 封装/解封/拒绝计数、防重放接入、`loopback()` 演示闭环 |
| `YecIntegrity` | 完整性 | 4KB 分块逐块 SHA-256 + 总摘要，fail-closed 校验 |
| `YecMetrics` | 指标 | 纯计数 + JSON 快照 |
| `YecStabilityGuard` | 护栏 V1 | 主线程守卫、600 字限长、2s 诊断限频 |
| `YecLifecycleContract` | 退出契约 | 双击退出 → 回桌面 + `finishAndRemoveTask()` 清栈 |
| `YecRuntime` | 串行注册 | 8 组件按序 init，就绪/齐备自检 |

自检 28 项：版本、域数、HKDF KAT、AES-GCM KAT、canonical、11 域往返、篡改拒绝、
跨域拒绝、防重放 4 项、分块完整性、Keystore 锚、内容密钥 32B、护栏、生命周期、组件齐备。
自检使用独立临时密钥，不污染运行时窗口，可重复调用幂等。

**实际使用**：聊天发送 → `YecCrypto.loopback(明文)` → `seal(AES-256-GCM)` →
`open()` 经防重放窗口 → 明文上屏；安全中心实时展示封装/解封/拒绝计数。

## 二、YU盾 / YUS（`core/yus`，4 个类）

| 类 | 核心 |
| --- | --- |
| `YuShield` | `YUS/1.0.0`，`report()` 生成 12 项报告，`selfTest()` 联动 YEC 自检 |
| `YuShieldPolicy` | 安全/注意/高危三级 → 语义色（绿/黄/红）与权重 |
| `YuShieldReport` | 报告项容器，明细统一 600 字限长 |
| `YuShieldBoundary` | su 通道只读探测、危险命令黑名单 11 条、不申请 root 授权 |

12 项报告：YEC 系统、YU盾 系统、组件注册、密码学自检、域分离与防重放、主密钥与身份、
稳定性护栏、生命周期契约、系统能力边界、退出路径守护、UI 设计系统、自检结论。

## 三、两系统联动
`YuelApp.onCreate` 串行装 YEC → 页面/设置 → `SecurityActivity` 展示 `YuShield.report()`
（内含 `Yec.selfTest()`）→ 语义色由 `YuShieldPolicy.levelColor` 输出 → UI 卡片按等级着色。
