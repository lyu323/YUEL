# YUEL 3.15.0 · 实时画质与流畅度

## 现象
图一（共享屏幕）：画面模糊、画质低、卡顿，且竖屏桌面被挤在中间带左右大黑边。
图二（视频通话）：画面模糊、被拉成一条横向细带、上下大片黑、内容扭曲。

## 根因（两处扭曲是不同 bug）
1. 共享屏幕采集 `attachScreen` 的 `OnImageAvailableListener`：
```java
Bitmap tmp = Bitmap.createBitmap(rs / ps, height, ARGB_8888); // rowStride 当图像宽度
tmp.copyPixelsFromBuffer(bb);
Bitmap bmp = Bitmap.createBitmap(tmp, 0, 0, width, height);  // 再 crop
```
`rowStride` 含行尾 padding，把 padding 当像素后整幅画面按错误宽度排布，再 crop 到 width
就产生挤压/错位/重采样模糊。修复：`screenBitmap(plane,width,height)` 逐行按
`off = y*rowStride`、`i = off + x*pixelStride` 读 RGBA 四通道写进 `int[]`，
`Bitmap.createBitmap(pixels,width,height,ARGB_8888)` 精确还原。

2. 相机采集写死 `pm.setPreviewSize(320,240)`，NV21 是横屏帧；
`YuvImage(data,NV21,320,240).compressToJpeg(Rect(0,0,320,240),40,o)` 直接发送，
没有按 `CameraInfo.orientation`（通常 90°）旋转。远端 ImageView 在竖屏容器里
FIT_CENTER，横屏 4:3 帧就成了一条横带。修复：`pickPreviewSize()` 从
`getSupportedPreviewSizes()` 选 ≤1280 且 ≥640 的最大尺寸；`rotateJpeg()` 按
`info.orientation` 旋转并重新压缩，发出竖屏帧。

## 画质
旧：480 宽 + JPEG 40；>150000 再降到 360/q35；90ms 限帧（≈11fps）。
新：`YuelVideoProfile` 三档
| 档位 | 宽 | JPEG | 帧间隔 |
|---|---|---|---|
| 流畅 | 480 | 50 | 66ms |
| 均衡（默认） | 720 | 68 | 55ms |
| 高清 | 960 | 82 | 45ms |

`guardMedia()` 每秒把 TCP 失败率、最近 1s 解码失败/超限丢弃喂给 `adapt()`，
3s 冷却升降档；状态行显示「画质 均衡」「画质 高清 960px/q82/22fps」，
完整诊断里带 `YuelVideoProfile.desc()`。超限不再一刀切，按档位宽度等比缩放 + 质量 -10 重压。

## 流畅度
- `tcpWrite` 原在 `sendDatagram`（相机/屏幕回调线程）里 `synchronized(tcpLock)`
  同步 `flush()`，网络一阻塞采集线程就停 → 掉帧卡顿。
  改为 `startMediaWriter()` 独立线程：采集线程只打包入队，写线程按序 flush；
  画面帧入队前移除队列里待发的旧画面帧（只取最新），队列上限 32，
  `mediaWriterGen` 代际号避免重连时旧写线程残留。
- 画面帧跳过 UDP（大 JPEG 走 UDP 会被 IP 分片，丢一片整帧报废），只走 TCP 19880；
  音频帧仍 UDP + TCP 双发，按 YEC 帧序号去重。
- UDP 接收缓冲 64KB→200KB；`frameSeen` 去重窗口 512→2048（18fps 下不被频繁淘汰）；
  `CallActivity.onRemoteFrame` 回收上一帧 Bitmap，避免 GC 抖动。
- 远端画面背景与通话页深蓝一致，黑边不再突兀（保持 FIT_CENTER 不裁切屏幕内容）。

## 验证与边界
静态审计 546 项；YEC 新增 2 项契约，YU盾 32 项含「实时画质与流畅度守护」；
版本 3.15.0 / versionCode 29，签名证书不变可直接覆盖升级。
高清档会提高带宽占用，弱网下自动降到流畅档；共享屏幕仍需发起方允许系统弹窗；
视频通话需双方相机权限；实时媒体仍需同一 WiFi 直连 IP；钱包仍是本地账本。
