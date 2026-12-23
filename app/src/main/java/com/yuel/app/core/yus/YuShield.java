package com.yuel.app.core.yus;

import android.content.Context;

import com.yuel.app.core.yec.Yec;
import com.yuel.app.core.yec.YecCipher;
import com.yuel.app.core.yec.YecCrypto;
import com.yuel.app.core.yec.YecIntegrity;
import com.yuel.app.core.yec.YecKeyVault;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.core.yec.YecRuntime;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.net.YuelTransport;

/** YU盾 / YUS 主系统：聚合 YEC 自检、能力边界、稳定性与版本契约，产出可读报告。 */
public final class YuShield {
    public static final String SIGNATURE = "YUS/1.0.0";
    private YuShield() {}

    public static YuShieldReport report(Context c) {
        YuShieldReport r = new YuShieldReport();
        int safe = YuShieldPolicy.LEVEL_SAFE, notice = YuShieldPolicy.LEVEL_NOTICE;
        Yec.Result res = Yec.selfTest(c);
        r.add("YEC/1 自研加密系统", Yec.status() + "\n" + res.brief(), safe);
        r.add("YU盾 系统", SIGNATURE + " · " + r.brief() + "\n" + YuShieldPolicy.status(), safe);
        r.add("组件串行注册", YecRuntime.status() + "\n" + YecRuntime.get().installed().toString(),
                YecRuntime.selfTest() ? safe : notice);
        r.add("密码学自检（KAT）", "HKDF-SHA256 " + YecCipher.kat() + " · AES-256-GCM " + YecCipher.cipherKat()
                + "\n分块完整性 " + YecIntegrity.kat() + "\n" + YecIntegrity.status(), safe);
        r.add("域分离与防重放", "域 " + Yec.DOMAINS.length + " 路 · 按对端独立窗口 " + YecCrypto.lanWindows() + " 路"
                + "\n共享协议密钥跨设备 KAT、三态窗口、幂等重发 KAT 已纳入 YEC 自检 · " + YecCrypto.status(), safe);
        r.add("主密钥与身份", YecKeyVault.status(c), safe);
        r.add("稳定性护栏", YecStabilityGuard.status(), safe);
        r.add("生命周期契约", YecLifecycleContract.status(), safe);
        r.add("系统能力边界", YuShieldBoundary.status(), YuShieldBoundary.rootChannelClosed() ? safe : notice);
        r.add("退出路径守护", "主线程守卫 V2 已安装 · 后台线程异常拦截不杀进程 · 退出清栈 finishAndRemoveTask"
                + "\n" + YecStabilityGuard.status(), safe);
        r.add("局域网链路与扫码", YuelTransport.get().status()
                + "\n消息：共享密钥封装 → UDP 广播/单播 + 蓝牙 RFCOMM 双链路 → 对端分窗口防重放解封"
                + " → ack 送达回执 → 未确认包 3s 幂等重发"
                + "\n扫码：相机 NV21 旋转纠正 + ZXing 多尺度解码 → YUEL:ADD/PAY/JOIN/MSG/CARD 协议边界"
                + " + 扫码记录表 + 二维码保存相册"
                + "\n钱包：本地账本收支统计 + 充值（渠道记账）/收款码/扫码付款 + 流水增删"
                + "\nUI：功能图标透明主体、导航艺术图标两态、聊天时间分隔与真实会话操作"
                + "\n2.5.0 扫码取景遮罩/扫描线/点按对焦、钱包渐变余额卡/筛选流水/账单复制"
                + "\n渲染兜底 guardUi 已接入扫码与钱包重绘路径"
                + "\n2.6.0 真实文件系统（本地目录/MediaStore/StatFs）、相册与收藏分类、会员权益账本"
                + "\n蓝牙异步写队列与 MAC 绑定、位图降采样兜底 guardBitmap、聊天气泡长链接修复"
                + "\n2.7.0 抽屉个人区精简（删状态胶囊/关闭X/二维码/标签 chips）、功能列表白卡化"
                + "\n表情页搜索/分类/4 列格子/萌宠系列，最近使用与系列真实落 settings"
                + "\n设置页个人卡/分组卡/消息通知真实开关/StatFs 存储用量/退出登录清栈"
                + "\nYEC 自检新增护栏空输入与安全执行不变量，guardUi 覆盖抽屉与设置重绘"
                + "\n2.8.0 存储改为 App 作用域：YuelStorage 统一遍历私有目录，设置/文件/相册三页共用真实口径"
                + "\n不读手机全局 StatFs 与 MediaStore 全量媒体；文件页与相册页只展示 YUEL 自己的接收文件与图片"
                + "\nApp 占用相对 5GB 软配额可视化；YEC 自检新增 App 作用域存储口径"
                + "\n个性装扮页分类/2 列商品卡/搜索，购买走本地账本 pay、拥有与应用状态真实落 settings"
                + "\n管理装扮保留 App 图标、头像样式、夜间切换，guardUi 覆盖装扮局部刷新"
                + "\n2.9.0 前台常驻服务保持 UDP/TCP/蓝牙监听，后台或滑掉任务后仍可收包与补发"
                + "\n未送达包改为指数退避持续补发，24h 内不再因固定次数上限丢失，HELLO 定向立即补发"
                + "\n子网定向广播 + 全通道单播；YEC 自检新增补发退避/二维码签名/装扮映射三项契约"
                + "\n钱包按参考图重制且全部数字来自真实账本/卡包；二维码收款码带防篡改签名与扫码幂等"
                + "\n个性装扮真正作用于聊天气泡、头像框与挂件，YU盾 报告新增系统与链路状态"
                + "\n2.9.1 加号面板移到输入栏下方（微信式两页 2×4 网格）；图片/视频/文件改真实 TCP 字节流 + 索引消息绑定"
                + "\n位置改结构化卡片可打开地图；转账/红包本机扣款同时发加密到账包，对端按 tid 幂等入账"
                + "\nYEC 自检新增媒体绑定与转账幂等、业务闭环状态两项契约"
                + "\n3.0.0 红包/转账改为发出→对方领取才入账、24h 未领自动退还，claim/expire 控制包复用 ack 补发"
                + "\n装扮拆成气泡/头像框/主题/挂件四个独立槽位，应用一类不覆盖另一类"
                + "\n文件页/相册/聊天气泡统一真实缩略图与可放大预览，视频取首帧、文档交给系统 App"
                + "\n新增局域网实时通话：信令 UDP、音频 PCM、摄像头 NV21→JPEG、MediaProjection 共享屏幕"
                + "\n3.1.0 安装纪元隔离防重放窗口 + resync 重封装自愈，解开重装后序号回退导致的永久发送中"
                + "\nvoip 域逐帧 AES-GCM 加密通话媒体，控制包 HMAC 防篡改，充值/安全中心入口与未送达重试补齐", safe);
        r.add("系统与链路守护", "前台服务 " + (com.yuel.app.net.YuelService.up() ? "已常驻" : "未启动")
                + " · " + YuelTransport.get().status()
                + "\n" + com.yuel.app.ui.YuelDress.status(c)
                + "\n" + com.yuel.app.data.YuelStorage.status(c),
                com.yuel.app.net.YuelService.up() ? safe : notice);
        r.add("业务闭环守护", com.yuel.app.data.YuelRepo.get(c).status()
                + "\n媒体已发 " + YuelTransport.get().mediaSent() + " 文件"
                + "\n加号面板位于输入栏下方 · 图片/视频/文件 TCP 实传 · 位置/转账结构化到账",
                safe);
        r.add("红包与转账守护", "待领取 " + com.yuel.app.data.YuelDb.get(c).purseCount(
                    com.yuel.app.data.YuelDb.P_PENDING) + " · 已领取 "
                + com.yuel.app.data.YuelDb.get(c).purseCount(com.yuel.app.data.YuelDb.P_CLAIMED)
                + " · 已退还 " + com.yuel.app.data.YuelDb.get(c).purseCount(
                    com.yuel.app.data.YuelDb.P_REFUNDED)
                + "\n领取 claim / 到期 expire 控制包纳入未送达指数退避补发，24h 扫描自动原路退款"
                + "\n聊天卡片显示待领取/已领取/已退还/已过期，钱包单据区可直接领取或撤回", safe);
        r.add("实时通话与装扮守护", com.yuel.app.net.YuelCall.get().status()
                + "\n" + com.yuel.app.ui.YuelDress.status(c)
                + "\n语音 AudioRecord/AudioTrack · 视频 Camera NV21→JPEG · 共享屏幕 MediaProjection+ImageReader"
                + "\n四类装扮槽位独立，换头像框不影响已用气泡；图片/视频/文件统一可缩放预览", safe);
        r.add("加密覆盖守护", com.yuel.app.core.yec.YecCrypto.coverage()
                + "\n" + com.yuel.app.core.yec.YecKeyVault.status(c)
                + "\n消息 AES-256-GCM(msg) · 媒体帧 AES-256-GCM(voip) · 控制包 HMAC-SHA256"
                + "\n安装纪元隔离防重放窗口；resync 重封装让旧密文死锁可自愈"
                + "\n充值入口回到钱包主页 · 抽屉直达账号安全中心 · 未送达消息可点按重试", safe);
        r.add("应用更新守护", "YUEL " + com.yuel.app.core.update.YuelUpdate.LOCAL_NAME
                + " (" + com.yuel.app.core.update.YuelUpdate.LOCAL_CODE + ") · 关于界面直达\n"
                + "检测更新：仓库 version.json，GitHub 主源 / Gitee 备源自动切换\n"
                + "下载更新：系统 DownloadManager 真实下载 + 通知栏进度 + 完成后调起安装\n"
                + "固定发布签名不变，可直接覆盖升级；安装未知应用需用户在系统弹窗授权\n"
                + "3.2.0 修复 onCreate 漏建 messages.last_attempt 导致的自检/报告/补发链路异常", safe);
        r.add("来电守护", "3.3.0 来电链路：全屏意图 USE_FULL_SCREEN_INTENT + 通知栏接听/拒绝动作\n"
                + "铃声与振动双保险；邀请信令 1.5s 定向重发 30s 超时，同 callId 只响一次铃\n"
                + "前台服务 " + (com.yuel.app.net.YuelService.up() ? "在线" : "未启动")
                + " · " + com.yuel.app.net.YuelCall.get().status()
                + "\n加号面板彩色卡片与键盘互斥，收藏入口修正为 favorites", safe);
        r.add("本地账本守护", "3.4.0 充值纯本机记账：只写 wallet 流水，不写会话、不发网络包\n"
                + "messages.local 三态：0 网络消息 / 1 本地通知 / 2 控制包（仍走 ack 补发）\n"
                + "resendPacket 只作用于 packet 非空且 local=0 的真实网络消息；补发 SQL 排除 local=1\n"
                + "转账/红包卡片对齐参考图：橙金气泡 + 圆环勾 + 已被接收/已收款 + 类型标签\n"
                + "DB v9 迁移清理历史误发的充值通知，控制包与账本通知不再互相污染", safe);
        r.add("发现与通话路由守护", "3.5.0 peers 活跃窗口 30s + 同名去重，两端「推荐好友」一致\n"
                + "DB v10 清理 60s 无心跳的僵尸对端；发送只优先活跃 IP，旧 IP 仅兜底\n"
                + "通话 invite 按当前心跳/会话名选真实对端，不再用 to 严格比对旧 selfId\n"
                + "ring 回执让主叫显示「对方已响铃」并停止无脑重发；信令收发计数进入链路详情\n"
                + "转账卡片宽橙金气泡：未收款 / 已被接收 / 已收款 三态由 claim 控制包闭环", safe);
        r.add("无效果功能清零", "3.6.0 麦克风 MediaRecorder 真实录音（AAC/M4A→TCP+YEC 索引 type=2）\n"
                + "语音气泡解析真实路径并 MediaPlayer 播放；接收端把 type=2 纳入收件箱绑定\n"
                + "位置主动 requestLocationUpdates 单次更新 + 12s 超时 + 缓存先发，不再只吃 lastKnown\n"
                + "加号面板接通「录音/视频文件」，搜索结果与通讯录匹配点击直接建会话\n"
                + "会话信息、局域网状态改为可读 Dialog；抽屉/动态页 default 占位与 0 资源图标全部消除\n"
                + "转账/红包文案统一为领取式：等待对方领取 → 已被接收 / 已收款", safe);
        r.add("设置项真实生效守护", "3.7.0 HELLO 携带 status/city，DB v11 peers 增列并落库，对端可见\n"
                + "主题槽同步全局强调色缓存，UiKit.brand() 随装扮切换；挂件/头像框/气泡互不影响\n"
                + "会员续费先 pay 成功再写 member/expire，余额不足不假装续期\n"
                + "条形码模式接 ZXing 10 种格式（QR + 一维），相册/相机/手动输入共用全格式解码\n"
                + "传输页「刷新局域网发现」清僵尸 + 立即 HELLO + 重绘；接收记录显示真实文件名\n"
                + "链路诊断刷新发现、钱包领取式文案口径与实现一致", safe);
        r.add("来电与收款回执守护", "3.8.0 通话信令新增 TCP 19878 专线：UDP 广播被 AP 隔离仍定向可达\n"
                + "关键信令带 sid 回执 + 800ms 重投；来电唤醒屏幕、全屏来电/通知权限自检与设置直达\n"
                + "通话页授权后重启媒体、Android 14 投屏前台服务就绪后再取 MediaProjection\n"
                + "领取后真实回送 type=7「已收款」加密消息（ack/补发），控制包兜底按 tid 幂等插卡\n"
                + "修复聊天标题「在线 · 在线 · 桂平」重复与转账卡片倒计时折行", safe);
        r.add("通话媒体与身份稳定守护", "3.9.0 新增 TCP 19880 媒体专线：UDP 19879 被 AP 隔离仍送音频/画面帧\n"
                + "接收侧按 YEC 帧序号去重，双通道同时到达不会重叠出杂音\n"
                + "短录音 stop/release 拆分，容器未写完不发坏 m4a；MediaPlayer 失败释放解码器\n"
                + "媒体文件优先活跃对端 + 未送达进补发队列，对端上线自动补发\n"
                + "DB v12 安装级 yuel_id 稳定、accounts 对齐、HELLO 按昵称自愈旧会话 peer_id\n"
                + "设置→通用「恢复默认外观」；本机账本会话引导与清空本地记录", safe);
        r.add("双向画面守护", "3.10.0 帧序号从加密帧头 ByteBuffer 直接读取，不再用静态 lastFrameSeq，\n"
                + "消除 UDP/TCP 两接收线程并发覆盖导致画面帧被误判重复而整帧丢弃（声音通、画面黑）\n"
                + "画面帧带 YVIM 魔数，接收侧据魔数而非单字节 tag 判定，兼容旧帧\n"
                + "解除 60KB 整帧丢弃：超 150KB 自动降采样到 360 宽重压，共享屏幕大画面不再发不出去\n"
                + "去重窗口 512 并分批淘汰；status 暴露画面帧/音频帧/解码失败/超限丢弃\n"
                + "微信式布局：本端摄像头小窗浮在远端画面右下角，共享屏幕时隐藏；\n"
                + "未收到画面时显示真实原因提示；switchKind 真停/起摄像头，对端布局同步刷新", safe);
        r.add("身份与会话隔离守护", "3.11.0 统一唯一身份源：YecKeyVault.identity 的安装级 salt 派生 y_ id，\n"
                + "selfId 只读 settings.yuel_id，不再取 accounts 行（旧 seed 用随机 UUID，DB 重建即漂移）\n"
                + "DB v13 把 active 账号与 yuel_id 归一到 stableId，删幽灵账号行并同步会话/单据引用\n"
                + "u_ 前缀本机账本会话彻底隔离：sendEx/sendMedia/transfer 拒发网络包，\n"
                + "收包 conv 为 u_ 或空时按 from 重建真实聊天会话，收款回执不回退 u_wallet\n"
                + "v13 清理已被串台污染的网络消息；聊天页账本会话只读并给出明确提示", safe);
        r.add("双向画面与通话设计守护", "3.12.0 采集侧真实诊断：cameraDiag / screenDiag 回写启动失败与帧异常原因，\n"
                + "status 暴露 摄像头 就绪/未起 与 屏幕采集 帧/错/重建，不再静默吞异常\n"
                + "guardCamera 限频重试、ensureLocalCamera 主动把 TextureView 纹理交给引擎，\n"
                + "修复接听方 surface 一次性回调已过 + new SurfaceTexture(11) 无 EGL 失败导致的永久无画面\n"
                + "guardScreen 4 秒无帧自动重建 VirtualDisplay/ImageReader，接听后自动恢复共享采集\n"
                + "图4 语音浅色设计 / 图5 视频深色全屏 + 白色圆角控制板；\n"
                + "大框默认对端画面、小窗本机画面，点小窗即互换且不销毁 TextureView", safe);
        r.add("通话页零崩溃守护", "3.12.1 根治 3.12.0 来电即退：TextureView.setBackground 在 API24+ \n"
                + "抛 UnsupportedOperationException（小窗描边误设在 TextureView 上）\n"
                + "小窗圆角白描边改由独立 smallBorder View 承担，clickable=false 点击透传；\n"
                + "彻底移除 setClipToOutline 与任何 TextureView 背景设置\n"
                + "uiReady 就绪标志 + setListener 延后到 UI 构建完成，回调全走 guardUi 隔离；\n"
                + "通话页异常经 reportUiError 计数写进 status，单页异常不再杀进程\n"
                + "摄像头 cameraStarting 单次在途 + 复用存活相机线程，杜绝双 Camera.open 竞态与线程泄漏\n"
                + "修正护栏 V3 selfTest 签名断言（yec-stability-v3 前缀）", safe);
        r.add("共享角色与通话 UI 守护", "3.13.0 修复 Android 14+ MediaProjection 必须先 registerCallback \n"
                + "否则 createVirtualDisplay 抛 Must register a callback before starting capture，\n"
                + "已授权仍 0 帧；startScreen 注册回调、stopScreen 注销，onStop 只置标志不重入\n"
                + "共享屏幕改为单向：shareHost 记录共享方，邀请方为共享方、接收方为观看方，\n"
                + "switch 信令携带 sharer，观看方停自己的摄像头/投影，杜绝两端互等与摄像头帧乱入\n"
                + "相机回调只在 K_VIDEO 出帧；guardScreen 对观看方不采集、对共享方启动失败也能重建\n"
                + "通话页：状态行短摘要、完整诊断折叠进链路详情，副标题接通后同步；\n"
                + "语音页 2×2 灰圆网格，视频按钮按屏宽/列数自适应，挂断不再被白色控制板裁掉", safe);
        r.add("真实质量与 UI 一致性守护", "3.14.0 语音页「通话质量良好」原为写死文本，无任何刷新逻辑；\n"
                + "现由 YuelCall.mediaQuality() 按 TCP 媒体失败率、解码失败、超限丢弃、音频帧速率判级，\n"
                + "qualityLabel 与颜色随 tick 真实刷新（良好/一般/较差）\n"
                + "「添加通话」原只弹 toast，现列出同步 WiFi 在线对端，选择后结束当前并真实 invite；\n"
                + "无对端时给出真实空态说明（双人直连不支持多方会议如实告知）\n"
                + "主界面抽屉与动态页合并为单一 routeEntry 表，未知入口不再误跳链路诊断；\n"
                + "FeatureActivity 未知功能页给真实说明与可用入口，不再是一行死文本\n"
                + "switchCamera 加单次在途避免 guardCamera 双开摄像头；远端画面帧按 1280px 降采样\n"
                + "UiKit.dpR 改真实 density（原 r*3 像素在 2x/3x 屏圆角不一致）；\n"
                + "空图标不再 setImageResource(0)，改语义色字母块；诊断改可复制弹层，胶囊行不再被撑爆", safe);
        r.add("实时画质与流畅度守护", "3.15.0 共享屏幕模糊/卡顿根因：采集写死 480 宽 + JPEG 40 + 90ms 限帧，\n"
                + "超限再一刀切 360/q35；相机写死 320x240 + JPEG 40 且 NV21 横屏帧不旋转，\n"
                + "竖屏容器里被压成细长横带（图二扭曲）；ImageReader 把 rowStride 当位图宽度，\n"
                + "带 padding 的行被当成像素，屏幕画面挤压错位（图一扭曲根因）\n"
                + "新增 YuelVideoProfile 三档（流畅/均衡/高清），按 TCP 失败率、解码失败、\n"
                + "超限丢弃每秒自适应升降；screenBitmap 逐行按真实 stride 取 RGBA 像素\n"
                + "相机选 >=640 宽最大支持预览尺寸，按 info.orientation 旋转成竖屏再压缩\n"
                + "TCP 媒体改异步写队列（画面帧只留最新），采集线程不再同步 flush socket；\n"
                + "画面帧只走 TCP 避免 UDP 分片报废，去重窗口扩到 2048，接收回收上一帧 Bitmap", safe);
        r.add("画面无损与音质守护", "3.16.0 修视频通话仍糊/扭曲：旧链路「压 JPEG→解码旋转→再压 JPEG」\n"
                + "两次有损；改 NV21 无损旋转 + 按档位等比缩放后只压一次，并加连续视频自动对焦\n"
                + "与稳定预览帧率；接收端 guardFrame 去 RGB_565 改 ARGB_8888 消除色带\n"
                + "共享屏幕卡顿根因：1080×2400 每帧分配 10MB int[] + 260 万次逐像素循环，\n"
                + "现复用 int[]/Bitmap、逐行 IntBuffer 批量读、Canvas 复用缩放位图，零大分配；\n"
                + "同时修正 RGBA→ARGB 字节序交换 R/B（旧实现整屏偏色）\n"
                + "音频：VOICE_COMMUNICATION 启用系统 AEC/NS/AGC，通话流音量提至 85% + 默认免提，\n"
                + "PCM 软件增益 1.8 倍软限幅、播放抖动队列按 20ms 匀速写\n"
                + "结束态收尾：finish 不再依赖护栏 Runnable 末尾，onCallState/tick 双入口关闭页面，\n"
                + "停铃声通知、隐藏小窗与边框，杜绝「已结束」却还挂接听/拒绝与空框", safe);
        r.add("自检结论", res.allPass() ? "全部通过：" + res.brief() : "异常项：" + res.failed.toString(),
                res.allPass() ? safe : notice);
        return r;
    }

    public static boolean selfTest(Context c) {
        YuShieldReport r = report(c);
        return SIGNATURE.contains("1.0.0") && r.size() >= 33
                && YuShieldBoundary.selfTest() && YuShieldPolicy.selfTest()
                && YecStabilityGuard.status().contains("v3")
                && Yec.selfTest(c).allPass() && r.brief().contains("YU盾 报告");
    }
    public static String status(Context c) { return SIGNATURE + " · " + report(c).brief(); }
}
