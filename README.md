# YUEL · 2.0.0

全新制作的轻量 IM App，仓库与 App 同名 **YUEL**。
2.0.0 起**全部功能真实化**：不再有本地静态演示数据，改用 SQLite + 真实局域网收发；
并新增「切换 App 图标」（图一黑金专属）。UI 按图二侧滑抽屉、图三消息页与 + 号菜单重制。

## 真实功能（不套用任何旧项目源码，全部从零实现）
- **SQLite 7 表**：conversations / contacts / messages / moments / wallet / peers / settings；
  首次启动把版式初始数据真实落库，此后全部增删改查走 DB
- **局域网真实通信**：UDP 19876 广播发现 + 单播、TCP 19877 文件收发、MulticastLock
- **YEC/1 加密贯穿真实链路**：发送 AES-256-GCM 域 msg 封装 → UDP → 对端防重放解封 → 落库 → 事件总线刷新 UI
- **+ 号菜单 6 项全可用**：创建群聊、创建频道、加好友/群、扫一扫（ZXing 解码相册二维码）、
  传文件（SAF→TCP）、收付款（本地账本 + 收款码）
- **图二抽屉**：个人资料卡、功能列表、夜间/桂平；夜间模式真实切深色语义色
- **双 App 图标**：默认蓝紫 / 黑金专属（activity-alias 互切，设置页一键切换）
- **两核心系统保留**：YEC/1（10 类）、YU盾（4 类），安全中心实时展示自检与报告

## 工程
单 App 模块、纯 Java + Android View/XML、minSdk 23 / compileSdk 34；
依赖仅 AndroidX + Material + ZXing core，无 Rust 内核、无后端、无云端。

- `python3 tools/yuel_audit.py`：108 项静态审计
- CI：Gradle 8.2 编译签名 → 审计 → dex 常量/图标密度自查 → 回传 `YUEL.apk`
- 详见 `docs/` 下三份说明
