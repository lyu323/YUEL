# YUEL 3.0.0 · 四项重做说明

## 1 红包/转账：发出 → 对方领取 → 到账，24h 未领自动退还
根因：2.9.1 收到加密包就 `receive()`，扣款与到账之间缺「领取」动作，也没有过期退还。
实现（`YuelDb.purses` 表 + `YuelRepo` 状态机）：
- `transfer()`：本机 `pay()` 扣款 → 建 `out/pending` 单据（expire = now + 24h，绑定消息 mid）
  → 加密包带 `tid/amt/note/gift/from/expire` 发出；发送失败立即 `refundOut()` 退款流水。
- 对端 `onPacket` type 5/6：`recordTransfer(tid)` 防重放幂等 → 只建 `in/pending` 单据并绑定消息 id，
  **不调用 receive()**。
- 领取：卡片/钱包点「领取」→ `claimTransfer(tid)` 用 `setPurseState(pending→claimed)` 幂等判定
  → `receive()` 入账 + 写收付款记录 → 发 `t="purse", action="claim"` 控制包。
- 控制包挂在 `insertLocalMessageEx()` 产生的本地消息上，`db.savePacket(mid, packet)` 后进入
  既有 `retryUndelivered()` 指数退避补发；对端收到后按 `id` 回 ack，丢弃也能补达。
- 退还：`checkRefunds()` 由服务 3s 循环、`wakeLink()`、钱包 `onResume` 共同驱动；
  过期 out 单据 → refunded + 真实退款流水 + `action="expire"` 通知对端；in 单据 → expired 不入账。
  发出方 `cancelTransfer()` 可主动撤回原路退款。
- UI：`UiKit.transferCard` 显示状态与剩余小时，`WalletActivity.drawPurses` 列出单据可直接领取/撤回。

## 2 装扮：气泡 / 头像框 / 主题 / 挂件各自独立
根因：全部共用 `dress_active` 单键，应用头像框覆盖了气泡。
`YuelDress` 改为 `SLOTS = {dress_bubble, dress_frame, dress_theme, dress_pendant}`，
`bubble()` 只读气泡槽、`frame()` 只读头像框槽、`hasPendant()` 只读挂件槽、`accent()` 只读主题槽；
`dress_active` 退化为「最后应用项」展示。
`FeatureActivity.dressApply()` 按商品分类只改对应槽位（再点已用项取消该类）；
商品卡「使用中」按本类槽位判定，因此气泡与头像框可同时显示使用中。
`YuelDress.selfTest()` 真实往返验证「设头像框后气泡仍是 d_ocean」。

## 3 文件/相册/聊天气泡：真实缩略图 + 可放大预览
根因：文件页只按目录聚合出「图片 1 个 · 388.9KB · App 内图片」抽象条目，没有画面、不能放大；
`YuelStorage.userFiles()` 也漏了 2.9.1 新增的 `yuel_media`。
- `YuelStorage` 加入 `yuel_media` → 分组「聊天媒体」，`Item` 构造开放给预览层。
- `YuelPreview`：`thumb()` 图片降采样 / 视频 `ThumbnailUtils` 首帧；`show()` 全屏黑色预览，
  图片用 `ZoomImageView`（Matrix + ScaleGestureDetector 双指缩放、双击 2.5×、拖拽），
  视频显示首帧 + 播放按钮，文档用系统 App 打开；底部统一「发送到会话（真实 TCP）/ 用系统打开 / 加入收藏」。
- `FilesActivity` 分组卡用本组前 3 张真缩略图，文件行左侧 44dp 真缩略图，点击直接预览。
- `FeatureActivity.album` 视频格显示首帧 + 播放遮罩，图片格与 `imageActions` 走统一预览。
- `UiKit` 图片气泡点击进大图预览，文件卡片按类型决定预览或系统打开。
- 所有「发送到会话」统一改 `YuelRepo.sendMedia()`（真实 TCP 字节 + YEC 索引），不再发路径文本。

## 4 语音/视频通话 + 共享屏幕（局域网直连，无外部 SDK）
- 信令：`t="call"` UDP 控制包（invite/accept/reject/end/busy/switch），`YuelRepo.onPacket` 路由到 `YuelCall.onSignal`；
  来电由 `YuelNotify.showCall` 的高优先级 `setFullScreenIntent` 拉起 `CallActivity`。
- `YuelCall` 引擎（媒体 UDP 端口 19879）：
  - 音频：`AudioRecord` 16kHz/16bit 单声道 20ms 帧 ↔ `AudioTrack` MODE_STREAM，双向实时。
  - 视频：Camera NV21 → `YuvImage` JPEG(q40, 320×240) → 约 10fps 逐帧；前后摄像头可切。
  - 共享屏幕：`MediaProjectionManager.createScreenCaptureIntent` 用户授权 →
    `VirtualDisplay` + `ImageReader(RGBA_8888)` → 缩到 480 宽 JPEG → 同一视频通道发给对端。
  - 帧首字节 0=音频 / 1=JPEG 画面；状态、时长、收发帧数与字节数真实可查。
- `CallActivity`：来电接听/拒绝，通话中静音、免提、切镜头、共享屏幕、挂断，远端画面实时刷新，
  本地 TextureView 提供 SurfaceTexture 给摄像头，`tick` 每秒显示真实通话状态。
- 聊天加号面板第二页接入「视频通话 / 共享屏幕」，第一页「语音通话」改为真实呼叫；
  发起前校验对端局域网 IP 可达，不可达明确说明边界而不假装打通。
- 清单新增 `RECORD_AUDIO`、`FOREGROUND_SERVICE_MEDIA_PROJECTION`，服务类型 `dataSync|mediaProjection`。

## 验证与边界
静态审计 335 项全过；YEC 自检新增红包单据状态机、媒体预览、通话引擎、领取退还闭环四项契约；
YU盾 报告 16 项，新增「红包与转账守护」「实时通话与装扮守护」。
边界：通话是同一局域网直连，无公网穿透/TURN/中继/WebRTC；媒体帧未加密（与加密 msg 通道分离）；
屏幕采集需每次用户授权；钱包仍是本地账本，不涉真实资金。
