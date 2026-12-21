# YUEL · 1.0.0

全新制作的轻量 IM App，仓库与 App 同名 **YUEL**。
废弃旧项目全部源码，只保留并**从零重写**两个核心系统，UI 按提供的设计图从头重制。

## 两个核心系统
| 系统 | 包 | 内容 |
| --- | --- | --- |
| **YEC/1 自研加密系统** | `com.yuel.app.core.yec` | HKDF-SHA256、AES-256-GCM 域分离封装（11 路）、64 位滑动防重放、Keystore 主密钥锚、4KB 分块完整性、稳定性护栏、生命周期契约、8 组件串行注册 |
| **YU盾 / YUS** | `com.yuel.app.core.yus` | 三级风险策略与语义色、12 项报告、能力边界（su 通道/危险命令黑名单 11 条）、与 YEC 自检联动 |

聊天发送真实走 `YecCrypto.loopback()` 加密闭环（封装 → 防重放 → 解封上屏），
安全中心页展示 YEC 自检与 YU盾 全量报告。

## UI（按设计图还原）
- 浅色主题：`#2D7DFF` 蓝主色 / `#07C160` 绿 / 白卡片 14dp 圆角
- 4 tab：消息 / 联系人 / 动态 / 我；会话列表、聊天页（左白右蓝气泡 + 图片/语音）、
  动态分组卡、联系人搜索与 A-Z 索引、我页功能列表
- 设置 → 安全中心（两个核心系统可视化）
- App 图标：图一「盾牌 + 双翼 + Y」，生成 5 套密度 mipmap

## 工程
单 App 模块、纯 Java + Android View/XML、minSdk 23 / compileSdk 34、零第三方加密库。
依赖仅 AndroidX appcompat/core/recyclerview + Material 1.11.0。
不引入 Rust 内核、后端服务、屏幕共享等旧项目内容。

- 编译：`./gradlew assembleRelease`（CI 用 Gradle 8.2 + AGP 8.1.4）
- 静态审计：`python3 tools/yuel_audit.py`
- 产物：`YUEL.apk`（CI 编译签名后回传仓库）

详见 `docs/` 下三份说明。
