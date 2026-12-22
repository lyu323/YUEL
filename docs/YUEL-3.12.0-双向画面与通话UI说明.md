# YUEL 3.12.0 · 双向画面与通话 UI

## 1 共享端已允许、观看端仍无画面
截图诊断：`帧 0/2462 · 画面帧 0/音频帧 2462 · 解码失败 0 · 超限丢弃 0`
—— 链路、加密、去重全部正常，音频帧全到，**共享端一帧画面都没发**。

排查到的三层问题：
1. `startScreen` 的 setup try/catch 与 `onImageAvailable` 的 catch 都是 `ignored`，
   失败无任何痕迹；`onActivityResult` 却无条件 `status.setText("正在共享本机屏幕")`。
2. `VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR` 在部分 ROM 会停在授权时刻不投帧。
3. 共享方通常在对方**接听前**完成系统授权，此时 `active=false / mediaRunning=false`，
   `sendDatagram` 首行 `if (!mediaRunning ...) return` 把所有帧丢掉；接通后没有任何重装配。

修复：
- `attachScreen()` 独立装配 VirtualDisplay + ImageReader，失败写 `screenDiag = 启动失败 · 类名:信息`；
  回调异常计数 `screenErrors` 并写 `帧处理异常 · …`；成功 `screenFrames++`；
- `guardScreen()`：4 秒无帧且 2.5s 限频 → 释放旧 vd/imageReader 并 `attachScreen()` 重建，
  `screenRebuilds++`；`mediaRunning=false` 时写「采集就绪 · 等待通话接通」；
- `startMedia()` 中 `K_SCREEN` 分支：接通后若 `!screenOn` 且 projection 有效，自动重装配；
- `status()` 与 `screenStatus()` 暴露「屏幕采集 帧/错/重建 · 诊断」；
  `onActivityResult` 改显示 `screenStatus()`，不再假装成功。

## 2 我能看见对方、对方看不见我
截图诊断 `帧 0/4084`（本机 framesOut=0）而音频持续在发，说明**摄像头从未出帧**。

根因链：
```
startMedia() → startCamera(localTexture=null)
  → openCameraById(null)
  → camera.setPreviewTexture(new SurfaceTexture(11))   // 相机线程无 EGL 上下文
  → 抛异常被外层 catch 吞掉，camera=null
TextureView.onSurfaceTextureAvailable 是一次性回调，Activity 创建时已触发
  （当时 active=false，条件不满足直接跳过）→ 之后再无机会 bindLocalPreview
```
主叫方因为 TextureView 在 active 之后才 available 所以摄像头正常，被叫方刚好相反 —— 时序竞争。

修复：
- 无真实纹理时 `camera.setPreviewDisplay(null)`（Camera1 支持纯回调采集，不需要 GL）；
- `openCameraById` catch 记 `cameraErrors` 与 `cameraDiag = 启动失败 · …`，成功记 `cameraStarts`；
- `guardCamera()`：active + K_VIDEO + mediaRunning 且 camera==null 时 2s 限频重试；
- `CallActivity.ensureLocalCamera()`：tick / onResume / onCallState / 权限回调时，
  若 `local.isAvailable() && !cameraAlive()` 主动 `bindLocalPreview(local.getSurfaceTexture())`；
- `status()` 暴露「摄像头 就绪/未起(成功/失败次数)」。

## 3 图4 / 图5 UI 与主小画面交换
- `applyDesign(kind)` 统一切换两套主题：语音浅色 `#F8F8F6`、视频深色渐变；
  标题/副标题/计时/诊断文字色、控制板背景、面板显隐同步；
- 语音页：`voicePanel`（波纹 + 132dp 蓝圆头像 + 姓名 + 正在通话 + 质量胶囊）、
  灰圆四键、底部白色圆角「添加通话」；「转视频」真切换 kind；
- 视频页：白色圆角控制板（`0xFFFFFFFF` / 28dp）、白圆蓝图标 + 红挂断、
  「转语通话」真切回语音；
- `applyVideoLayout()`：按 `swapped` 给 `remote`/`local` 分配 big(-1,-1) 与
  small(96×128, END|TOP, 白描边 + 圆角裁剪)；`small.bringToFront()`；
  点击监听只认 `tag=="small"` 的 View，交换后不销毁 TextureView（不重建 SurfaceTexture）；
- `onCallState` 同步 `title.setText(kindLabel(k))` 与副标题，消除标题串台。

## 验证与边界
静态审计 493 项；YEC 新增 2 项契约，YU盾 28 项含「双向画面与通话设计守护」；
版本 3.12.0 / versionCode 25，签名证书不变可直接覆盖。
共享屏幕仍需发起方在系统弹窗允许屏幕采集；视频通话需双方相机权限；
实时媒体仍需同一 WiFi 直连 IP，蓝牙链路不承载媒体帧；钱包仍是本地账本。
「添加通话」当前为双人直连，多方通话能力未实现，按钮如实给出说明。
