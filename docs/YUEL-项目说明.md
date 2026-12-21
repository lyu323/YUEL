# YUEL 1.0.0 · 新项目说明

## 与旧项目的关系
- 旧项目整体废弃：不带入任何旧源码、旧资源、Rust 内核、后端、屏幕共享、旧 UI。
- 新仓库 `lyu323/YUEL` 自行创建，空仓库起建，第一次提交即为全新项目。
- 仅"两个核心系统"以**从零重写**形式保留：
  YEC/1 自研加密系统（10 类）与 YU盾（4 类），包名 `com.yuel.app.core.*`。

## 目录
```
app/src/main/java/com/yuel/app/
  core/YuelApp.java          串行装两个系统
  core/yec/                 YEC/1：10 个类
  core/yus/                 YU盾：4 个类
  ui/                       MainActivity/Chat/Security/Settings/UiKit/YuelData
app/src/main/res/           35 drawable + 8 layout + values/menu/color + 5 密度图标
app/src/main/AndroidManifest.xml
.github/workflows/build.yml  CI 编译签名 + 审计 + 自查 + 回传 YUEL.apk
tools/yuel_audit.py          静态审计
docs/                        三份说明
```

## 构建与验证
`tools/yuel_audit.py` 校验骨架/两系统/UI 资源/CI 契约；CI 上 Gradle 8.2 编译、
keytool 生成发布签名、apksigner 校验、dex 常量与图标密度自查，通过后回传 `YUEL.apk`。

## 边界
- 演示数据为本地静态内容，消息未做跨设备网络传输（本项目只交付两个核心系统与全新 UI）
- 极少数 ROM Keystore 不可用时内容密钥降级为应用私有随机密钥，报告会如实标注
- 设计图为版式参考，图标/头像用渐变几何与 emoji 重制，未使用原图人物素材
