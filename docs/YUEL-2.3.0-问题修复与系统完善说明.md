# YUEL 2.3.0 · 问题修复与系统完善说明（逐条对应需求）

## 1 单向不可达：我能看见别人消息，别人看不见我（图一/图二）
现象：A 端能看到 6 条（自己 3 + 对端 3），B 端只看到自己发的 3 条，且都显示「已送达」。
推导：B 的 ack 能到 A、A 的 ack 能到 B，说明双向 UDP 单播本身通；
差异只在 A 的 **msg 包**路径——旧 `send()` 在 `conv.peerId` 命中 peer 后只 `sendTo(target)`
单播一次，若该 IP 过期/peerId 与 peers 表不同源，包就静默丢失。

修复（四层保险，任一生效即可送达）：
1. **全通道发送**：去掉单播-only，统一 `YuelTransport.send(packet)` → 255.255.255.255 广播 +
   所有已知 peer IP 单播 + 蓝牙 RFCOMM 全链路；IP 集合去重，bt: 前缀不走 UDP
2. **对端 IP 自愈**：`onPacket` 对任意包（hello/msg/ack）都用源 IP 刷新 peers 表，
   WiFi 换 IP 后无需等 HELLO；DB 里 `ip` 变化才写，避免抖动
3. **幂等重发**：`messages.packet` 存原始 JSON、`attempts` 计数；
   3s 定时器把 10 分钟内 `delivered=0` 的包最多重发 8 次。
   序号写在 YEC 密文里，对端 `OPEN_DUP` 只补 ack 不重复插入消息
4. **重复窗口补 ack**：ack 丢失导致发送方无限重试时，对端重复包直接回 ack 收敛

附带修复：包内新增 `ckind`/`cname`，对端可按原类型重建同 id 会话（群聊/频道不再退化成单聊）。

## 2 已读仍显示「2」红标（图三）
`clearBadge()` 只改 DB 不发事件，MainActivity 的会话页没重建；且聊天在前台时
`touchConv(..., 1)` 仍给当前会话累加未读。

修复：`clearBadge` 内 `YuelBus.post("conversation")`；
`ChatActivity.onResume` 设置 `YuelRepo.setActiveConv(convId)` 并清标，onPause 清空；
`onPacket` 对 `cid.equals(activeConv())` 的会话 `badgeDelta=0` 并再次清标。

## 3 动态 tab 图标带正方形（图三画圈处）
之前把图7 整张圆角方块图直接塞进 tab。现：
- 以四角样本估计背景色，按色差/彩度/暗度生成平滑 alpha，把浅底与方块边缘变透明
- 椭圆软遮罩清除圆角方块边缘残影，只保留中央「Y + 3 人节点 + 环线」主体
- 裁到主体外接框 + 留白，等比缩放到 72×72 @xxhdpi（=24dp），另生成灰度未选中态
- 删除 drawable-nodpi 下的旧方块图，`tintNav()` 按选中态切换，不被 tint 覆盖

## 4 四大系统完善
| 系统 | 2.3.0 实现 |
| --- | --- |
| 扫码 | 相机 NV21 旋转纠正 + 缓冲 clone；ZXing TRY_HARDER/多尺度/中心裁剪/旋转兜底；相册识别；手动输入；扫码历史 scans 表；点击复制内容 |
| 二维码 | 名片/收款/频道邀请/文本码四类生成；纠错级别可配；保存到相册 `Pictures/YUEL`；复制内容；路由 ADD/PAY/JOIN/MSG/CARD + 通用文本收录收藏 |
| 钱包 | 余额 + 收入/支出/笔数统计；付款/收款；按金额生成收款码；扫码付款入口；流水长按删除；与收付款记录会话联动 |
| 蓝牙局域网 | `YuelBt`：RFCOMM `listenUsingRfcommWithServiceRecord` + 已配对设备自动连接；一行一 JSON 包，收包统一进 `YuelRepo.onPacket("bt:MAC")`；HELLO/ack/重发跨链路复用；运行时申请 BLUETOOTH_CONNECT |

新增「链路诊断」页：本端身份、对端清单与 IP、UDP/TCP/蓝牙状态、本端发出/已送达/累计重发、
ack 计数、YEC 计数与两系统自检结论，可手动重发未送达包与刷新发现。

## 5 全量排查与两个系统加强
- DB 升 v4：新增 `packet`/`attempts` 列与 `scans` 表，`onUpgrade` 增量加列不丢旧数据
- 安全页表数与版本文案同步（11 表 / 2.3.0）
- YEC/1：防重放 `inspect` 三态（新序号/重复/过旧）、`openLan` 区分 `OPEN_DUP`、
  自检新增「三态判定」「共享密钥重发幂等 KAT」「蓝牙/UDP 同包格式」等项
- YU盾：报告「局域网链路与扫码」「域分离与防重放」覆盖双链路、幂等重发、扫码协议、钱包边界，
  仍为 12 项报告；`YuShield.selfTest` 与 YEC 自检联动
- 静态审计扩到 181 项，全部通过

## 边界
共享密钥随 APK 公开，属完整性/防篡改/防重放保护，不是端到端私密加密；
钱包为本地账本不涉真实资金；蓝牙需系统配对并授权；文件传输无断点续传。
