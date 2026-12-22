# YUEL 2.8.0 · App 作用域存储 / 个性装扮 / 系统完善说明（逐条对应需求）

## 1 图一/图二/图三：改成 App 占用与 App 自己的文件
问题：设置页存储空间、文件页"本地存储 521.5GB/938.0GB"、相册页 Camera/QQImage 等
分组都来自手机全局存储与 MediaStore 全量媒体，不是 YUEL 这个 App 的空间与文件。

统一收口 `data/YuelStorage.java`：
- `userFiles()` 只索引 `getFilesDir()/yuel_files`（TCP 接收）与 `getFilesDir()/yuel_images`（App 内图片）；
- `appBytes()` 递归统计私有 `files/`（含 databases）+ `cache/` + `shared_prefs/`，即 App 真实占用；
- `SOFT_QUOTA` 5GB 仅用于进度条可视化、`quotaRatio()` 有界、`fmt()` 统一格式、分类互斥 `kindOf()`；
- `selfTest()` 供 YEC 自检调用，目录不可读时 fail-closed。

三页改动：
- 设置页 `storageRow`：显示 `YUEL 占用 xxMB/5.0GB`＋进度条＋"App 文件 N 个 / xx"明细，
  点击进文件页；去掉 StatFs 与 dirSize。
- 文件页：删掉 `askMediaPermission()` 与 MediaStore 三段索引，分类 chips 扩到
  全部/图片/视频/文档/音频/压缩包/其他；分组卡、文件行、"YUEL 占用"条全部来自 `YuelStorage`；
  空态文案 "暂无 App 文件…通过文件传输接收或在聊天里选图发送后会自动归类"；
  发送到会话、加入收藏、TCP 传输入口保持真实。
- 相册页：删掉 MediaStore 图片/视频查询与 BUCKET 分组，九宫格改用 `YuelStorage` 图片项
  （`guardBitmap` 真实缩略图）、视频项显示真实体积角标，分组卡按 `YuelStorage.groups()` 真实计数，
  "管理相册"弹窗显示 App 分组并可跳文件页；空态 "YUEL 暂无图片…"。

## 2 图四 个性装扮
顶栏：居中「个性装扮」＋右侧搜索；分类 chips：全部/气泡/头像框/主题/挂件（蓝色选中、局部刷新）；
2 列白卡：6 张本地生成的蓝绿渐变插画（海洋气泡/星野头像框/极简主题/猫爪挂件/夜色气泡/金边头像框）、
名称＋"免费 / 已拥有 / X.XX 元"、细分隔线、副标题。
真实能力：付费装扮确认后走 `YuelRepo.pay()` 记本地账本；免费或已拥有直接应用；
`dress_owned`（默认 d_star）与 `dress_active` 真实落 settings，卡片显示"使用中"；
搜索按名称/描述/分类过滤；"管理装扮"弹窗保留 App 图标切换、6 种头像样式、夜间/日间、
清空拥有状态，并显示当前装扮与 `YuelStorage.status()`。
`drawDressBody()` 走 `guardUi`，搜索/分类不重建整页。

## 3 完善所有功能与两个系统
- YEC/1 自检新增「App 作用域存储口径」：`YuelStorage.selfTest(c)` 验证私有目录可达、
  分类互斥、占用/配额有界、格式化正确。
- YU盾 12 项报告补充 2.8.0：三页收口、不读全局存储/MediaStore、装扮真实账本、
  guardUi 覆盖装扮局部刷新；selfTest 契约不变。
- 279 项静态审计全过；versionName 2.8.0 / versionCode 10；签名与仓库 keystore 一致，
  可直接覆盖 2.7.0 升级。

## 边界
共享密钥随 APK 公开，属完整性/防篡改/防重放，不是端到端私密加密；
钱包充值/装扮购买/会员续费仅本地记账；图片消息按本机路径传递，跨设备仅显示占位；
蓝牙需系统配对并授权；文件传输无断点续传。
