# YUEL 3.16.0 · 画面无损与音质

## 1 视频通话仍模糊 / 扭曲
图一状态行「1280×960 旋转90° · 画质 高清 · 通话质量良好」说明链路与档位都正常，糊来自采集/压缩链：
- 3.15.0 `YuvImage.compressToJpeg(q)` → `rotateJpeg()` 解码 → `Bitmap.compress(q)` **两次有损**；
- 相机未设对焦模式，近距离拍柜门/地板时失焦；
- 接收 `guardFrame` 用 `inPreferredConfig = RGB_565`，肤色渐变出现色带。

修复：
```
rotateNv21(data, w, h, info.orientation)        // Y 平面与 VU 交错平面按 90/180/270 无损搬移
scaleNv21(src, w, h, tw, th)                   // 按 YuelVideoProfile.targetWidth() 等比最近邻
YuvImage.compressToJpeg(Rect(0,0,tw,th), quality) // 唯一一次有损压缩
```
`setFocusMode(FOCUS_MODE_CONTINUOUS_VIDEO)` + `getSupportedPreviewFpsRange()` 选 ≥15fps 上限；
`guardFrame` 改 `ARGB_8888`，仅在超过 1280px 上限时才 `inSampleSize` 降采样。

## 2 共享屏幕仍卡顿
`screenBitmap()` 旧实现对 1080×2400 屏幕每帧：
```
int[] pixels = new int[width*height];      // 10MB 分配
for y for x: 逐像素读 4 字节再拼 int        // 260 万次循环
Bitmap.createBitmap(pixels,...)             // 再复制 10MB
```
16~20fps 下 ≈300MB/s 分配 + GC，卡顿与掉帧几乎必然。新版：
- `screenPixels` / `screenBmp` / `screenScaled` 三个复用缓冲；
- `ps==4` 时 `ByteBuffer.duplicate().order(LITTLE_ENDIAN)`，逐行 `asIntBuffer().get(row)` **批量**读，
  循环次数从 260 万降到 height（约 2400）；
- `screenBmp.setPixels(...)` 原地刷新，不再新建 Bitmap；
- `scaledScreen(tw,th)` + `Canvas.drawBitmap(FILTER_BITMAP_FLAG)` 复用缩放位图；
- 修正 RGBA→ARGB 字节序：小端 int 必须是 `A<<24|B<<16|G<<8|R`，旧版把 R/B 写反导致整屏偏色。
档位改为稳态帧率（流畅 12.5 / 均衡 16.7 / 高清 20 fps），`maxFrameBytes` 170000→190000，
超限重压质量下限 65，减少「压糊」。

## 3 结束通话还停在页面
图二「已结束 · 摄像头 就绪」+ 接听/拒绝 + 空白小窗边框。
`onCallState` 把 `finish()` 放在 `YecStabilityGuard.guardUi()` Runnable 的**最后一行**，
前面 `applyDesign()`/`ensureLocalCamera()` 任一异常被护栏吞掉 → finish 不执行。
修复：`isTerminal()` 判定 ended/busy/noanswer/idle，`onCallState` 在 guardUi **之前**
直接 `finishAfterCall()`；`tickSafe` 再加一道兜底；`buildControls` 结束态只放「关闭」；
`finishAfterCall()` 清铃声通知、隐藏 `local`/`smallBorder`/`waiting`、停投影服务、
`removeCallbacks(tick)`，且 tick 在 `uiReady=false` 时不再自续（避免泄漏已 finish 的 Activity）。

## 4 声音嘈杂 / 太小声
| 问题 | 修复 |
| --- | --- |
| 裸 `MIC` 采集环境噪声、回声 | `VOICE_COMMUNICATION`（系统 AEC/NS/AGC），失败回退 `MIC` |
| `STREAM_VOICE_CALL` 默认听筒且音量低 | 通话流音量提到 85% + `setSpeakerphoneOn(true)` + `track.setVolume(1.0f)` |
| 对端声音小 | `gainPcm()` PCM16 增益 1.8 倍 + ±32000 软限幅 |
| 网络突发帧一起 write 造成爆音/金属感 | `audioQueue` 20ms 匀速播放队列，上限 8 帧丢最旧 |

## 验证与边界
静态审计 559 项；YEC 新增 2 项契约，YU盾 33 项含「画面无损与音质守护」；
版本 3.16.0 / versionCode 30，签名证书不变可直接覆盖升级。
VOICE_COMMUNICATION 的 AEC/NS 效果依赖设备 ROM 实现；增益与默认免提可用「免提」按钮覆盖；
共享屏幕仍需发起方允许系统弹窗；视频通话需双方相机权限；
实时媒体仍需同一 WiFi 直连 IP；钱包仍是本地账本。
