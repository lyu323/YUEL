# YUEL 3.12.1 · 通话页零崩溃紧急修复

## 现象与证据
3.12.0 后语音通话 / 视频通话 / 共享屏幕全部不可用；对面打电话过来本机**振动一下就退出
聊天界面**，主叫方也一样。

振动来自 `YuelNotify.showCall → startRing`，而 `CallActivity.onCreate` 第一件事就是
`YuelNotify.stopRing(this)`。所以「振一下」证明全屏来电意图成功拉起了通话页，
紧接着通话页崩溃、回到上一页 —— 崩溃点就在 onCreate 的 UI 构建阶段，两台设备都会打开
同一个 Activity，故双方都退。

## 根因
3.12.0 新增的 `applyVideoLayout()`：

```java
View big = swapped ? local : remote;   // 默认大框 = 对端
View small = swapped ? remote : local; // 默认小窗 = 本机 TextureView
...
small.setBackground(outline);          // ← 致命
small.setClipToOutline(true);
```

`TextureView.setBackgroundDrawable()` 自 Android 7.0（API 24）起对非空 background 直接抛
`UnsupportedOperationException: TextureView doesn't support displaying a background drawable`
（AOSP TextureView.java 明确覆写并禁止）。`applyMediaMode(kind)` 在 `onCreate` 早期就调用
`applyVideoLayout()`，异常没有任何 try/catch → Activity 启动即崩。

## 修复
1. 新增独立普通 `View smallBorder`，圆角 + 白色描边设在它上面，
   `setClickable(false)` 让点击透传给小窗；与 small 同 LayoutParams 并 bringToFront。
2. 完全移除 `small.setBackground`、`setClipToOutline`、`big.setClipToOutline`；
   tag 标记与 `swapped` 交换逻辑保留，仍不销毁 TextureView（摄像头不中断）。
3. `uiReady` 就绪标志；`setListener(this)` 从 onCreate 开头延后到 `setContentView` 之后；
   `tickSafe` / `onCallState` / `onRemoteFrame` 统一走 `YecStabilityGuard.guardUi(root, ...)`，
   `applyDesign` / `ensureLocalCamera` 内再兜一层；异常经 `YuelCall.reportUiError`
   计数并写进 `status()` 与 YU盾 报告，单页异常绝不冒泡成进程闪退。
4. `cameraStarting` 单次在途 + `camThread.isAlive()` 复用：
   3.12.0 的 `bindLocalPreview` 与 `guardCamera` 可能在同一秒各调一次 `startCamera`，
   造成双 `Camera.open` 竞态与 HandlerThread 无限增长；现在只保留一个在途尝试。
5. 修正 `YecStabilityGuard.selfTest()`：`SIGNATURE.startsWith("yec-stability-v3")`
   （原 `contains("3.0.0")` 与 `yec-stability-v3/1.0.0` 不匹配，自检项长期假失败）。

## 验证与边界
静态审计 502 项全过；YEC 新增 2 项契约，YU盾 29 项含「通话页零崩溃守护」；
CI 编译→审计→dex 自查→回传 APK 全绿；版本 3.12.1 / versionCode 26，
签名证书不变可直接覆盖升级。
共享屏幕仍需发起方允许系统弹窗；视频通话需双方相机权限；实时媒体仍需同一 WiFi 直连 IP；
蓝牙链路不承载媒体帧；钱包仍是本地账本。
