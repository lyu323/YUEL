# YUEL 2.1.0 · 真实功能链路与 UI 还原

## 从静态演示到真实
| 原演示项 | 2.0.0 真实实现 |
| --- | --- |
| `YuelData` 静态数组 | `YuelDb` SQLite 7 表，首次启动 seed 落库，之后 CRUD 全部走 SQL |
| 本地回环 `loopback` 上屏 | `YuelRepo.sendText` → YEC 加密 → `YuelTransport` UDP 广播/单播 → 对端解封落库 |
| 假搜索 / 假列表 | `convs()` / `contacts(q)` 真实查询，会话搜索、联系人实时过滤 |
| 点击 toast 菜单 | 6 项 + 号菜单全部落地：建群/频道、加好友、扫码、传文件、收付款 |
| 固定浅色 | `values-night/colors.xml` + UiKit 动态语义色，图二「夜间」真实切换 |
| 单一图标 | 双 activity-alias，黑金专属一键切换 |

## 链路
- 发现：`YuelTransport.sendHello()` 每 15s 广播 HELLO（带 selfId/昵称），对端登记 `peers` 表并回包
- 消息：UDP 19876，JSON 包 `{"t":"msg","from","name","conv","c":<YEC token>,"ts"}`
- 文件：SAF 选文件 → TCP 19877（writeUTF 名 + long 长度 + 字节流）→ 对端落 `files/yuel_files/` → 入库
- 二维码：ZXing `QRCodeWriter` 生成 `YUEL:ADD:` 名片 / `YUEL:PAY:` 收款码；
  `ScanActivity` 从相册选图 → `RGBLuminanceSource` + `MultiFormatReader` 解码 → 执行加好友/记账
- 钱包：SQLite `wallet` 表，付款/收款/余额/流水全部真实记账
- 动态：`addMoment` / `likeMoment` 真实落库，点赞即时刷新

## UI 对照
- **图一**：黑金盾牌双翼 Y 图标，5 套密度（含圆形版），设为 `BlackGoldIcon` alias
- **图二**：侧滑抽屉（个人卡：昵称红字/切换账号/二维码/签名/徽章/标签/互动赞/创建QQ秀；
  功能列表：相册、收藏、文件、钱包、会员中心、个性装扮、免流量；底部夜间/桂平）
- **图三**：顶部头像昵称在线状态 + 号；「+」弹出 6 项菜单；消息列表带红点角标；
  底部 4 tab 改为 消息 / 频道 / 联系人 / 动态
- 聊天页：左 peer 右 mine 气泡，文字/图片/语音/文件四型，消息全部来自 DB

## 边界
消息限局域网（无云端、无跨网穿透）；钱包为本地账本不涉及真实资金；
扫一扫从相册选二维码图片识别（无相机预览）；文件传输无断点续传。
