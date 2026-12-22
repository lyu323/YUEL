# YUEL 2.9.1 · 面板位置 / 真实媒体 / 位置 / 转账到账 / 两系统

## 1 加号面板显示位置（图一 → 图二）
`activity_chat.xml` 中 `plus_panel` 原位于 ScrollView 与输入栏之间，视觉上"显示在上面"，
把消息列表挤压。现移到**输入栏之后**（`rindex('@+id/plus_panel') > rindex('@+id/btn_send')`），
消息列表 `layout_weight=1` 自动上推，与微信一致。
两页统一 2 行×4 列：白色圆角卡（58dp）+ 深色线性图标（ic_panel_* 16 个）+ 底部居中页码圆点；
点击圆点/左右滑动切页；返回键先收面板；展开时消息滚到底部。

## 2 图片/视频/文件"对面看不了"
根因：`send()` 只把 body 文本加密发送，图片 body 是 `🖼 名称 | 本机绝对路径`，
对端 `guardBitmap(path)` 解不出文件，只能显示"图片消息"占位；视频/文件同理只是文本。
修复链路（全真实字节，无占位伪造）：
1. 发送方把 Uri/相机照片落到 `files/yuel_media`，`YuelRepo.sendMedia()` 生成本机消息
   `YUELF|key|name|localPath`（本机直接解码真缩略图），同时用
   `YuelTransport.sendMediaFile()` 经 TCP 把**真实文件字节**逐个对端发过去
   （wireName = `YUELF|key|conv|kind|name`，每个对端独立开 FileInputStream，避免流耗尽）。
2. 索引消息 `YUELF|key|name` 仍走 `YecCrypto.sealLan` 加密链路，继承 ack/补发/防重放，
   所以离线、后台、滑掉后台照样能补达。
3. 接收方 `tcpLoop → onFileReceived` 解析 wireName，`db.putInbox(key,path)` +
   `db.bindMediaBody(key,path)` 把已到的索引消息 body 补上真实路径；
   若文件先到，索引消息到达时 `onPacket` 用 `db.inboxPath(key)` 直接绑定。
   两条时序都能显示真图，且绑定后 `YuelBus.post("message")` 触发重绘。
4. `UiKit.mediaCard()` 显示真实文件名与大小，点击用 FileProvider + ACTION_VIEW 打开视频/音频/文档；
   `file_paths.xml` 增 `yuel_media`。

## 3 位置
`sendLocationMsg()` 用 LocationManager 真实经纬度/精度构造结构化 JSON（type=4），
`summaryFor` 让会话摘要显示 `[位置] lat, lng`；`UiKit.locationCard()` 渲染
「📍 位置 · 坐标 · 精度」，点击 `geo:lat,lng?z=16` 交给系统地图。

## 4 转账扣钱对方没到账
根因：面板/钱包的 `moneyDialog` 只调 `r.pay()` 本机扣款，没有向对端发任何到账数据。
修复：`YuelRepo.transfer(convId, amount, note, gift)` 本机 `pay()`（note 带 tid）+
加密链路发结构化到账包（type=5 转账 / type=6 红包，含 tid/amt/note/from）；
对端 `onPacket` 用 `db.recordTransfer(tid)` 幂等判定后 `receive()` 入账、
写"收付款记录"会话消息，再插转账/红包卡片（真实金额与备注）。
钱包页转账先选真实对端会话（`convs(0)` 中带 peer_id 的），没有对端直接拒绝扣款；
加密/链路失败自动 `receive()` 记一笔退款流水，不静默吞钱。
送达状态仍由 ack 驱动，聊天里显示"发送中/已送达"，与到账一致。

## 5 两个系统与其他功能
- YEC 自检新增「媒体绑定与转账幂等契约」(`YuelDb.mediaSelfTest()` 真实往返)
  与「业务闭环状态契约」(`YuelRepo.status()`)：待送达/媒体收件箱/到账/账本/余额全可读。
- YU盾 报告 14 项，新增「业务闭环守护」：`YuelRepo.status()`、媒体已发文件数、
  面板/媒体/位置/转账闭环说明。
- 面板其余入口全部真实：相册、拍照(FileProvider)、语音/视频/文件选择、收款码/扫一扫、
  收藏/名片/卡包/设置；语音/视频通话明确给能力边界与链路诊断入口，不假装实现 VoIP。
- 静态审计 316 项全过；versionName 2.9.1 / versionCode 12。

## 边界
媒体 TCP 通道未加密（与 msg 通道分离），同网段可嗅探；局域网共享密钥随 APK 公开；
钱包为本地账本，不涉真实资金；对端离线时本机已扣款但显示"发送中"，对端上线补达后自动入账；
用户强停前台服务后需重新打开 App 恢复链路。
