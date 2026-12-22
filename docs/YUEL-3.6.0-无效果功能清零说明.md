# YUEL 3.6.0 · 无效果功能清零

按"点了有没有真实结果"逐条排查全部入口，把占位与死链接成真实能力。

| 入口 | 之前为什么没效果 | 现在 |
|---|---|---|
| 聊天页左下麦克风 | XML 无 id、无 OnClickListener | MediaRecorder 录 AAC/M4A → TCP 字节流 + YEC 索引消息 type=2 |
| 语音气泡 | 直接把 `YUELF\|key\|name` 当文字显示；接收端不给 type=2 绑定收件箱 | 解析真实路径，「▶ 语音 N秒」MediaPlayer 播放，点第二下停止 |
| 加号面板「录音」「视频文件」 | `pickAudio()`/`pickVideo()` 是死代码，面板没有对应项 | 面板第二页替换两项并配 ic_panel_mic / ic_panel_file，音频走语音气泡 |
| 位置 | 只 `getLastKnownLocation`，无缓存就「暂无定位缓存」 | 缓存先发 + `requestLocationUpdates` 主动更新 + 12s 超时 + GPS/网络 provider 选择 |
| 加好友搜索结果 | 点击只 `toast(名字)` 并回填输入框 | 结果携带真实 id，点击 addPeerAsContact + findOrCreateConv → 打开会话 |
| 手机通讯录 | 只显示"匹配到 N 位"的统计 | 匹配列表可点，直接打开对应会话 |
| 会话信息 | 长串信息塞进一闪而过的 toast | Dialog 显示名称/类型/消息数/对端 IP/心跳时差 |
| 辅助功能→局域网状态 | toast 一闪而过 | 完整链路状态 Dialog + 直达链路诊断 |
| 抽屉/动态页未映射项 | `default: toast(n)` 只弹名字 | 全部映射到真实页面，兜底进链路诊断 |
| 功能图标兜底 | `YuelIcons.of` default 返回 0（空图标/崩溃隐患） | 返回真实 drawable |

另：转账/红包文案统一为领取式（此前仍写「对端收到后自动到账」，与 3.0.0 起的
「对方领取才到账」实现不符）；`sendMedia` / `onFileReceived` 的会话摘要对 type=2
显示「[语音]」；设置页对端数改用活跃视图。

YU盾 报告 22 项含「无效果功能清零」；静态审计 416 项；版本 3.6.0 / versionCode 19。

## 边界
录音需 RECORD_AUDIO 运行时授权；定位需系统定位开关与 ACCESS_FINE_LOCATION；
语音/视频跨设备仍走 TCP 文件通道，离线时对端上线后由补发链路带回索引；
钱包仍是本地账本，通话仍需同一 WiFi 直连 IP。
