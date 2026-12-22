# YUEL 3.10.0 · 共享屏幕 / 视频通话双向画面

## 根因：帧序号串台导致画面帧被去重丢弃
3.9.0 加了 TCP 19880 媒体专线后音频通了，但画面依旧黑。诊断行
`帧 66/1537 · YEC 帧加密 1582/1537 · TCP媒体 1580/2` 说明帧在发、也在收。

链路：
```
UDP 接收线程 ── openFrame(...) ─┐
                                ├─→ YecCipher.LAST_FRAME_SEQ (static volatile)
TCP 接收线程 ── openFrame(...) ─┘
deliverFrame(tag, YecCipher.lastFrameSeq(), payload)
        └─ if (frameSeen.add(seq) == false) return;   // 命中即整帧丢弃
```
两个线程并发 `openFrame` 会互相覆盖静态序号，画面帧因此拿到音频帧的 seq，
被当成"UDP/TCP 重复帧"丢掉；反之音频帧拿到画面帧 seq 通过，造成重复播放杂音。
这解释了 `framesIn ≈ framesOpened`（去重基本失效）与纯黑画面同时出现。

修复：
- `seqOf(byte[] framed)` 直接 `ByteBuffer.wrap(framed,0,8).getLong()` 读帧内序号，
  完全绕开静态状态；UDP 与 TCP 接收共用；
- 去重窗口 256 → 512，超过后分批淘汰 128 个，覆盖音频+画面混合帧率；
- `YecCipher.lastFrameSeq()` 保留给 `frameKat()` 自检，运行时不再依赖。

## 画面帧路由
`sendFrame` 在 JPEG 前加 4 字节 `YVIM` 魔数，`deliverFrame` 用
`tag==1 || isImage(payload)` 判定画面，剥掉魔数后 `BitmapFactory.decodeByteArray`，
`main.post` 交给 `CallActivity.onRemoteFrame`。音频仍写 AudioTrack。
兼容旧版不带魔数的 tag=1 帧。

统计：`画面帧 X / 音频帧 Y / 解码失败 Z / 超限丢弃 W` 进 `YuelCall.status()`，
通话页「链路详情」与链路诊断可直接看到画面是否真的到达与解码。

## 共享屏幕大画面
旧 `sendFrame` 第一行 `if (jpg == null || jpg.length > 60000) return;`，
`startScreen` 产出 480 宽 JPEG 质量 40，屏幕内容稍复杂就超 60KB → 整帧静默丢弃，
对端永远收不到屏幕。现在 >150KB 才降采样到 360 宽、质量 35 重压，
>150KB 仍超限计入 `frameDrop`；TCP 读侧上限 200000，两端匹配。

## 微信式 UI
- `local` TextureView（本端摄像头预览）从 root 的独立一行改为放进 `host` FrameLayout，
  `Gravity.END|BOTTOM` 浮在远端画面右下角，带 10dp 边距；
- 视频通话显示小窗；共享屏幕时隐藏（本端不采集摄像头）；
- `waiting` 提示叠在画面中央：未收到首帧时按 kind 给出真实原因，
  `onRemoteFrame` 收到首帧即隐藏，`tick` 周期性复核；
- `onCallState` 调 `applyMediaMode(YuelCall.get().kind())`，
  对端中途 `switch` 到共享屏幕/视频时本端布局跟着变。

## 采集源切换
`switchKind(k)` 现在：切离 K_VIDEO 时把 camera 置空并在相机线程 stop/release，
切回 K_VIDEO 且 active 时 `startCamera(localTexture)` 重新开启，再 `signal("switch")`。
旧实现切到共享屏幕后摄像头仍逐帧发旧画面，会污染对端屏幕画面。

## 验证与边界
静态审计 462 项；YEC 新增「双向画面帧路由契约」；YU盾 26 项含「双向画面守护」；
版本 3.10.0 / versionCode 23，签名证书不变可直接覆盖。
共享屏幕仍需发起方在系统弹窗允许屏幕采集；视频通话需双方相机权限；
实时媒体仍需同一 WiFi 直连 IP，蓝牙链路不承载媒体帧；钱包仍是本地账本。
