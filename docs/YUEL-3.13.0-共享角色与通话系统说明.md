# YUEL 3.13.0 · 共享角色与通话系统

## 1 已授权、系统显示「屏幕共享中」，对面还是没画面
图三诊断：`屏幕采集 帧0/错0/重建0 · 启动失败 · IllegalStateException:
Must register a callback before starting capture`。

Android 14（API 34）起 `MediaProjection.createVirtualDisplay()` 内部要求
`registerCallback()` 已调用，否则直接抛该异常。旧 `startScreen` 拿到授权后直接
`createVirtualDisplay`，异常被 `attachScreen` 的 catch 记成「启动失败」，
而通知栏/系统胶囊照样显示「YUEL 正在共享屏幕」，于是出现「权限给了、没有画面」。

修复：
```java
projectionCb = new MediaProjection.Callback() {
    @Override public void onStop() {
        if (screenOn) { screenOn = false; screenDiag = "系统收回屏幕采集授权"; }
    }
};
projection.registerCallback(projectionCb, null);
```
回调只置标志，不回调 `stopScreen()` 避免重入；`stopScreen()` 里 `unregisterCallback`。
`guardScreen()` 同时重写：观看方不采集、共享方即使 `screenOn=false`（启动失败）也能
每 4 秒重建 VirtualDisplay+ImageReader，授权失效/未授权分别给出可操作文案。

## 2 两端互等对方画面 + 摄像头帧乱入
截图 A：`共享屏幕` 标题、`画面帧 177`、`摄像头 就绪 · 预览 纯回调采集(1/0)`、
`屏幕采集 … 已停止`；截图 B：`正在呼叫 林囚宇` + `等待对方共享屏幕…`。
两端 `kind` 都是 `K_SCREEN`，**双方都以为自己该采集，又都被提示等对方**；
而摄像头回调只看 `mediaRunning`，共享通话里照样逐帧发 JPEG，
所以「大框」显示的是对端摄像头拍到的地板/桌面，不是屏幕。

修复（单向角色）：
- `shareHost` 记录共享方 id；`invite()` 中邀请方 = 共享方，
  `onSignal("invite")` 中接收方记 `shareHost = from` 成为观看方；
- 所有 `call` 信令带 `"sharer"`；`onSignal("switch")` 按 sharer 更新角色，
  观看方 `stopScreen()` + `stopCameraAsync()`，共享方停摄像头；
  **只有 active 才 setState("connected")**，来电阶段的 switch 不改 `incoming`，
  否则 `accept()` 的状态判定失效、来电接不起来；
- `switchKind()` 统一：切到 screen 设本端为共享方并广播 switch，
  切到非 screen 清空角色并停投影；
- 相机预览回调改 `if (mediaRunning && K_VIDEO.equals(kind))`；
  `startMedia()` 非视频一律 `stopCameraAsync()`；`guardCamera()` 非视频主动停采集；
  新增 `stopCameraAsync()` 统一释放，杜绝双 `Camera.open` 竞态。

## 3 通话 UI
- `shortStatus()` 短摘要：状态/时长/角色/画面帧/摄像头/屏幕采集；
  `status()` 完整诊断折叠进「链路详情」，不再一次铺 5 行；
- 接通后副标题从「正在呼叫」刷成「与 X 通话中」；
- 共享方不再显示「等待对方共享屏幕…」，改「正在共享本机屏幕」；
  采集失败/未授权/被收回时给出「点共享屏幕重新允许」；
- 语音页按图4 做 2×2 灰圆网格（静麦机/转视频/免提/挂断）；
  视频页按钮按 `屏宽 / controlCols` 自适应收缩圆直径与边距，
  5 个按钮（含红色挂断）完整落在白色圆角控制板内，不再被裁成一条红边。

## 验证与边界
静态审计 518 项；YEC 新增 2 项契约，YU盾 30 项含「共享角色与通话 UI 守护」；
版本 3.13.0 / versionCode 27，签名证书不变可直接覆盖升级。
共享屏幕仍需发起方允许系统弹窗；视频通话需双方相机权限；
实时媒体仍需同一 WiFi 直连 IP，蓝牙链路不承载媒体帧；
「添加通话」为双人直连下的如实说明；钱包仍是本地账本。
