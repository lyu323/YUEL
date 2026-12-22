# YUEL 3.9.0 · 通话媒体可达 / 语音文件 / 身份稳定

## 1 为什么听不到对面说话
来电页诊断行给出直接证据：`媒体 737930/0B · YEC 帧加密 1090/0`。
发送侧发了 737930 字节、封装 1090 帧，接收侧 `bytesIn = 0`、`frameOpened = 0`，
即 **UDP 19879 的包一个都没到**；不是解密失败（AAD 用 canonical 排序，双向一致），
而是链路本身不通。3.8.0 只给通话信令加了 TCP 19878，媒体帧仍是纯 UDP。

修复：
- `YuelCall.MEDIA_TCP_PORT = 19880`，`startMediaTcpServer()` 独立监听线程；
- `sendDatagram` 把同一 YEC 帧先 UDP 发一次、再经 TCP 长连接写一次
  `[4字节长度][1字节tag][framed]`，`setTcpNoDelay(true)` 降低小包延迟；
- `deliverFrame(tag, seq, payload)` 被 UDP 与 TCP 接收共用，`frameSeen` 按
  `YecCipher.lastFrameSeq()` 去重（最多保留 256 个序号），避免双份音频叠加成杂音；
- `tcpWrite` 用独立 `tcpLock`，不与帧分发互抢锁；`stopMedia` 统一清理；
- `status()` 增加 `TCP媒体 成功/失败` 计数，通话页与链路诊断可直接看到。
三种模式（语音 / 视频 / 共享屏幕）都用同一套帧通道，音频写 AudioTrack、
JPEG 帧交给 `onRemoteFrame`。

## 2 语音"已送达"但对面收不到
`sendMedia` 分两步：索引串走 `sendEx`（YEC 广播 + ack/补发），真实文件走
`YuelTransport.sendMediaFile` 的 TCP 19877。索引到了就显示「已送达」，
但文件投递结果此前被完全忽略，且 `sendMediaFile` 遍历 `db().peers()` 全量
（按主键顺序，常是僵尸 IP），每个 connect 卡 3 秒。

修复：
- `sendMediaFile` 先取 `activePeers()` 再补历史 IP，用 `LinkedHashSet` 去重、1.5s 超时；
- `sendMedia` 检查返回的成功数，为 0 时把 `path|wire` 放进 `pendingMedia`；
- `flushPendingMedia()` 在 `wakeLink()`、`retryUndelivered` 周期、收到任意 HELLO 时触发，
  对端上线即补发真实 m4a/图片；`status()` 暴露「待发媒体 N 个」；
- `onFileReceived` 的 `bindMediaBody` 会在文件晚到时回填真实路径，链路闭合。

## 3 语音播放不了
`MediaRecorder` 用 MPEG_4/AAC，容器 moov atom 依赖 `stop()` 成功完成。
1 秒级短录音的 `stop()` 常抛 RuntimeException；旧 `stopVoice` 把
`stop()` 与 `release()` 放同一 try，异常时解码器没释放、文件头也没写完，
却因 `length()>0` 仍被发送，本机和对端 `MediaPlayer.prepare()` 都失败。

修复：`stop()`/`release()` 拆开，`voiceStopOk` 标志；只发 stop 成功且 ≥1KB 的
文件，太短则删掉坏文件并提示重录；`playAudio` 设 `STREAM_MUSIC`、
加 `OnErrorListener`，失败时 `mp.release()` 并按文件是否存在给出准确提示。

## 4 升级后好友名字与界面全变
`ensureAccount()` 在 `accounts` 无活跃账号时用 `y_` + 随机 newId 新建，
覆盖升级/备份恢复一旦触发就换 selfId：对端把本机当新好友、旧会话 peer_id
失配显示「等待对方上线」。外观侧还有主题槽驱动的全局强调色。

修复：
- `YuelDb.VER = 12`，`a < 12` 迁移把活跃账号对齐 `settings.yuel_id`，
  只补身份、不重置外观与聊天数据；
- `ensureAccount` 复用 `yuel_id` 重建账号，绝不随机换身份；
- `healConversationPeer()`：HELLO 到达时若没有会话指向该 id，但按昵称唯一匹配到
  旧会话，就把 `peer_id` 迁到新 id 并同步 `purses.peer`，聊天记录与好友名保留；
- 设置→通用新增「恢复默认外观」，一键清四槽装扮/夜间/图标；
- 收付款记录页点通话改为引导回好友聊天页，会话菜单可清本地记录。

## 验证与边界
静态审计 453 项；YEC 新增 TCP 媒体专线 / 媒体文件补发与身份 2 项契约；
YU盾 25 项含「通话媒体与身份稳定守护」；版本 3.9.0 / versionCode 22。
两台设备需都升到 3.9.0 才会用上 TCP 19880 媒体专线；
实时通话仍需同一 WiFi 直连 IP，蓝牙链路不承载媒体帧；钱包仍是本地账本。
