# YUEL 2.1.0 · 许可与声明

- 本项目为全新重写，不包含任何旧项目源码、资源或构建产物；真实功能层亦为从零实现。
- 两个核心系统（YEC/1 与 YU盾）为本项目自研，使用 Android 系统 API（javax.crypto / Android Keystore）。
- 第三方依赖：AndroidX appcompat / core / recyclerview / drawerlayout、Material Components 1.11.0、
  ZXing core 3.5.3，各自遵循其上游 Apache-2.0 许可。
- App 图标（默认蓝紫、黑金专属）与 UI 设计图、功能图标素材由用户提供，用于本项目；
  8 枚功能图标由所给图片裁剪生成。
- `signing/yuel.jks` 为本项目的固定发布签名（仅用于保证版本间可覆盖安装），
  非任何第三方账号凭证；请勿用于其他项目签发。
- 消息仅在局域网内传输，无云端服务器、不收集不上传用户信息；
  钱包为本地账本，不涉及真实资金结算。
