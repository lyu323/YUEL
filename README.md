# YUEL · 2.1.0

全新制作的轻量 IM App，仓库与 App 同名 **YUEL**。
2.1.0 修复签名冲突、落地 8 枚裁剪功能图标、补全全部真实功能与相机扫码。

## 2.1.0 关键变化
- **修复安装冲突**：applicationId 改为 `com.yuel.yuel`（避开已装旧包），
  发布 keystore 固定入库 `signing/yuel.jks`，CI 只校验不重新生成，后续版本签名恒定
- **8 枚裁剪功能图标**：设置/钱包/收藏/相册/卡包/表情/扫一扫/搜索，
  从图二图三逐个裁出 192×192 PNG，用于抽屉行、+ 菜单、输入框、聊天工具栏与功能页
- **图四 + 菜单、图五抽屉版式与功能保持不变**；抽屉补上「设置」入口并用真实图标优化
- **相机实时扫码**：Camera 预览帧 → NV21 旋转 → ZXing 解码 → YuelRouter 执行 ADD/PAY/JOIN/MSG；
  相册识别兜底 + 多尺度 `decodeSmart` 提升识别率
- **加好友修复**：局域网已发现对端一键添加、手动 YUEL 号、扫名片；单聊定向单播到对端 IP
- **全部功能真实化**：相册(MediaStore)、收藏、卡包、表情、会员中心、个性装扮、免流量统计、
  全局搜索、在线状态、城市、多账号切换、QQ 秀、动态流、聊天长按收藏/转发/删除，
  均落 SQLite 或真实系统能力；DB 升级到 v2 共 10 张表，旧数据保留

## 工程
单 App 模块、纯 Java + Android View/XML、minSdk 23 / compileSdk 34；
依赖仅 AndroidX + Material + ZXing core，无 Rust 内核、无后端、无云端。

- `python3 tools/yuel_audit.py`：130 项静态审计
- CI：Gradle 8.2 编译签名 → 审计 → dex 常量/图标自查 → 回传 `YUEL.apk`
- 详见 `docs/` 下三份说明
