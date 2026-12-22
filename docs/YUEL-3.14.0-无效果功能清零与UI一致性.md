# YUEL 3.14.0 · 无效果功能清零与 UI 一致性

## 1 假状态：通话质量「良好」
`CallActivity` 里 `qualityPill` 是 `UiKit.text(this, "●  通话质量良好", ...)`，
全文没有任何 `setText` 更新，纯粹写死 —— 无论链路多差都显示良好。

修复：`YuelCall.mediaQuality()` 依据真实指标判级
```
total = mediaTcpOk + mediaTcpFail
failRate = mediaTcpFail / total
errs = decodeFail + frameDrop
较差: failRate > 0.25 或 errs > 60 或 6s 内无音频帧
一般: failRate > 0.05 或 errs > 12 或 4s 内无帧
良好: 其余
```
`refreshQuality()` 在 tick 中刷新文案与绿/橙/红背景；`shortStatus()` 只在
`active` 时附加质量标签，避免邀请阶段误报。`status()` 完整诊断另带「质量 N」。

## 2 假按钮：添加通话
原实现 `toast("当前为双人直连通话，添加通话需多方通话能力")`，点了没有任何结果。
现在 `addCall()`：取 `activePeers()` 过滤当前对端与蓝牙链路 → 弹列表（名称+IP）→
`hangup()` + `invite(...)` + 拉起新通话页；无候选时弹真实空态并说明多人会议边界。

## 3 入口漂移
`MainActivity` 的 `onFeatureEntry` / `onDrawerItem` 是两张表，两处 default 都写
`FeatureActivity.open(this, "diagnostics")`，任何未覆盖项点了都跳链路诊断。
现在统一 `routeEntry()` + `unknownEntry()`；`FeatureActivity` 的 default 由
`unknownFeature()` 给出功能标识与「打开链路诊断」入口，不再是一行「未知功能」。

## 4 UI 一致性
- `UiKit.dpR` 从 `r * 3f`（像素）改为 `r * density`，卡片/按钮/chip 圆角在所有密度一致；
- `iconRowIcon` 对 `iconRes==0` 用语义色圆角字母块，不再 `setImageResource(0)`；
- 新增 `UiKit.pill()`；通话页状态行 `setMaxLines(2)` + `TruncateAt.END`，
  两个诊断入口合并进 `metaRow` 一行胶囊，文字色固定品牌蓝；
- 诊断由内联展开（会撑爆胶囊行）改为 AlertDialog + 复制按钮。

## 5 稳定性
- `switchCamera()` 改 synchronized 并置 `cameraStarting=true`，`openCameraById` 的
  finally 清除；杜绝与 `guardCamera()` 同秒重入造成双 `Camera.open`；
- `YecStabilityGuard.guardFrame(byte[], off, 1280)`：先 `inJustDecodeBounds`
  再按上限 `inSampleSize` 解码 + RGB_565 + 异常兜底，供 `deliverFrame` 处理远端
  屏幕共享大画面，避免 1080p JPEG 逐帧解码 OOM。

## 验证与边界
静态审计 533 项；YEC 新增 2 项契约，YU盾 31 项含「真实质量与 UI 一致性守护」；
版本 3.14.0 / versionCode 28，签名证书不变可直接覆盖升级。
多人会议未实现（双人直连如实说明）；共享屏幕仍需发起方允许系统弹窗；
视频通话需双方相机权限；实时媒体仍需同一 WiFi 直连 IP；钱包仍是本地账本。
