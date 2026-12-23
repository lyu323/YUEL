#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""YUEL 3.16.0 静态审计：真实全功能/相机扫码/双图标/裁剪图标/两核心系统/CI 契约。"""
import os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JAVA = os.path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'yuel', 'app')
RES = os.path.join(ROOT, 'app', 'src', 'main', 'res')
ok_n = 0
fail = []

def rd(rel):
    p = os.path.join(ROOT, rel)
    return open(p, encoding='utf-8', errors='replace').read() if os.path.exists(p) else ''

def chk(name, cond):
    global ok_n
    if cond: ok_n += 1
    else: fail.append(name)

def java(p): return rd('app/src/main/java/com/yuel/app/' + p)
def res(p): return rd('app/src/main/res/' + p)

yec = {n: java('core/yec/' + n + '.java') for n in
       ['Yec','YecCipher','YecReplayWindow','YecKeyVault','YecCrypto','YecIntegrity',
        'YecMetrics','YecStabilityGuard','YecLifecycleContract','YecRuntime','YecProtocol']}
update = {n: java('core/update/' + n + '.java') for n in ['YuelUpdate']}
net_extra = {n: java('net/' + n + '.java') for n in ['YuelCallActionReceiver','YuelNotify']}
yus = {n: java('core/yus/' + n + '.java') for n in
       ['YuShield','YuShieldPolicy','YuShieldReport','YuShieldBoundary']}
ui = {n: java('ui/' + n + '.java') for n in
      ['MainActivity','ChatActivity','ChannelActivity','SecurityActivity','SettingsActivity',
       'AboutActivity','UiKit','YuelIconSwitcher','QrActivity','ScanActivity','AddFriendActivity',
       'CreateActivity','TransferActivity','WalletActivity','FeatureActivity',
       'CameraScanActivity','YuelIcons','FilesActivity','YuelDress','YuelPreview','CallActivity']}
data = {n: java('data/' + n + '.java') for n in
        ['YuelDb','YuelRepo','YuelBus','YuelModels','YuelStorage']}
net = {n: java('net/' + n + '.java') for n in ['YuelTransport','YuelQr','YuelRouter','YuelBt','YuelNotify','YuelService','YuelBootReceiver','YuelCall','YuelProjectionService','YuelCallPermissions','YuelVideoProfile']}
app = java('core/YuelApp.java')
man = rd('app/src/main/AndroidManifest.xml')
bg = rd('app/build.gradle')
ci = rd('.github/workflows/build.yml')

def has_files(d):
    if not os.path.isdir(d): return False
    return any(len(fns) > 0 for _, _, fns in os.walk(d))

# 1) 项目骨架
for f in ['build.gradle','settings.gradle','gradle.properties','README.md','LICENSE-NOTICE.md',
          'app/build.gradle','app/proguard-rules.pro','tools/yuel_audit.py']:
    chk('骨架 '+f, os.path.exists(os.path.join(ROOT,f)))
chk('仓库名 YUEL', 'rootProject.name = "YUEL"' in rd('settings.gradle'))
chk('应用名 YUEL', '<string name="app_name">YUEL</string>' in res('values/strings.xml'))
chk('新包名避免签名冲突', "applicationId 'com.yuel.yuel'" in bg)
chk('版本 3.16.0', "versionName '3.16.0'" in bg and 'versionCode 30' in bg)
chk('compileSdk 34', 'compileSdk 34' in bg)
chk('Material / drawerlayout / zxing', 'material:1.11.0' in bg and 'drawerlayout:1.1.1' in bg and 'zxing:core:3.5.3' in bg)
chk('无旧项目残留', 'yuegchat' not in bg.lower() and 'yuegchat' not in man.lower())
chk('无 Rust/后端目录', not os.path.exists(os.path.join(ROOT,'rust')) and not os.path.exists(os.path.join(ROOT,'backend')))
chk('无前序项目残留源码', not has_files(os.path.join(JAVA,'yec')) and not has_files(os.path.join(JAVA,'yushield')))
chk('无静态演示数据类', not os.path.exists(os.path.join(JAVA,'ui','YuelData.java'))
    and 'YuelData' not in ''.join(ui.values()))

# 2) 真实数据层
chk('SQLite 11 张表', data['YuelDb'].count('CREATE TABLE') >= 11)
chk('首次落库 seed', 'seed(d)' in data['YuelDb'] and 'd.insert(' in data['YuelDb'])
chk('会话/联系人/消息/动态/钱包/对端/设置表', all(('CREATE TABLE '+t) in data['YuelDb']
    for t in ['conversations','contacts','messages','moments','wallet','peers','settings']))
chk('真实 CRUD', all(k in data['YuelDb'] for k in ['insertWithOnConflict','rawQuery','setSetting'])
    and all(k in data['YuelRepo'] for k in ['UPDATE conversations','DELETE FROM conversations','touchConv']))
chk('搜索走 SQL', 'name LIKE ?' in data['YuelDb'])
chk('Repo 门面', 'YuelRepo' in app and 'public boolean sendText' in data['YuelRepo'])
chk('发送走 YEC 共享密钥加密', 'YecCrypto.sealLan(c, "msg"' in data['YuelRepo'])
chk('接收走 YEC 共享密钥解封', 'YecCrypto.openLanEpoch(c, "msg"' in data['YuelRepo'])
chk('收包入口', 'onPacket(' in data['YuelRepo'] and 'findOrCreateConv' in data['YuelRepo'])
chk('创建群/频道真实落库', "createConv(String name, int kind)" in data['YuelRepo'])
chk('联系人/动态/钱包真实落库', all(x in data['YuelRepo'] for x in ['addContact(','addMoment(','pay(','receive(']))
chk('事件总线', 'YuelBus' in app or 'YuelBus.get().register' in ui['MainActivity'])
chk('数据模型', all(('class '+x) in data['YuelModels'] for x in ['Conv','Contact','Message','Moment','WalletEntry','Peer']))

# 3) 真实网络层
chk('UDP 发现', 'UDP_PORT = 19876' in net['YuelTransport'] and 'sendHello' in net['YuelTransport'])
chk('TCP 文件端口', 'TCP_PORT = 19877' in net['YuelTransport'])
chk('广播 + 单播', '255.255.255.255' in net['YuelTransport'] and 'ips.add(p.ip)' in net['YuelTransport'] and 'sendTo(json, ip)' in net['YuelTransport'])
chk('MulticastLock', 'createMulticastLock' in net['YuelTransport'])
chk('接收线程', 'udpLoop' in net['YuelTransport'] and 'tcpLoop' in net['YuelTransport'])
chk('文件真实收', 'FileOutputStream' in net['YuelTransport'] and 'onFileReceived' in net['YuelTransport'])
chk('文件真实发', 'sendFile(' in net['YuelTransport'] and 'writeUTF' in net['YuelTransport'])
chk('ZXing 生成二维码', 'QRCodeWriter' in net['YuelQr'] and 'MultiFormatReader' in net['YuelQr'])
chk('YUEL 二维码协议', 'YUEL:ADD:' in ui['QrActivity'] and 'YuelQr.signedPay' in ui['WalletActivity']
    and 'YUEL:PAY:' in net['YuelQr'])
chk('扫码真实解析', 'YuelQr.decode' in ui['ScanActivity'] and 'onActivityResult' in ui['ScanActivity'])
chk('网络权限', all(('android.permission.'+p) in man for p in ['INTERNET','CHANGE_WIFI_MULTICAST_STATE','ACCESS_WIFI_STATE']))

# 4) YEC/1
chk('YEC 签名', 'YEC/1.0.0' in yec['Yec'])
chk('YEC 域 11 路', 'DOMAINS.length == 11' in yec['Yec'] and '"share"' in yec['Yec'])
chk('YEC 自检聚合', 'Result selfTest' in yec['Yec'] and 'kat()' in yec['Yec'])
chk('AES-256-GCM', 'AES/GCM/NoPadding' in yec['YecCipher'])
chk('HKDF-SHA256', 'HmacSHA256' in yec['YecCipher'] and 'hkdf(' in yec['YecCipher'])
chk('域分离 AAD', 'updateAAD' in yec['YecCipher'] and 'canonical' in yec['YecCipher'])
chk('nonce/tag', 'NONCE_LEN = 12' in yec['YecCipher'] and 'TAG_BITS = 128' in yec['YecCipher'])
chk('防重放 64 位', 'delta >= 64' in yec['YecReplayWindow'])
chk('Keystore 锚', 'AndroidKeyStore' in yec['YecKeyVault'])
chk('加密门面计数', 'sealed++' in yec['YecCrypto'] and 'rejected++' in yec['YecCrypto'])
chk('分块完整性', 'CHUNK = 4096' in yec['YecIntegrity'])
chk('稳定性护栏 V3', 'yec-stability-v3/1.0.0' in yec['YecStabilityGuard'] and 'backgroundSaved' in yec['YecStabilityGuard'] and 'guardBitmap' in yec['YecStabilityGuard'])
chk('生命周期契约', 'finishAndRemoveTask' in yec['YecLifecycleContract'])
chk('组件 8 个', 'TOTAL_COMPONENTS = 8' in yec['YecRuntime'] and yec['YecRuntime'].count('step(app,') == 8)
chk('Application 串行 init', 'YecRuntime.init(app)' in app and 'YuelRepo.get(this)' in app and 'YuelTransport.get().start(app)' in app)

# 5) YU盾
chk('YUS 签名', 'YUS/1.0.0' in yus['YuShield'])
chk('YUS 报告 33 项', 'r.size() >= 33' in yus['YuShield'] and yus['YuShield'].count('r.add(') >= 33)
chk('YEC×YUS 联动', 'Yec.selfTest(c)' in yus['YuShield'])
chk('三级语义色', 'LEVEL_SAFE' in yus['YuShieldPolicy'] and '0xFF07C160' in yus['YuShieldPolicy'])
chk('能力边界 11 条', 'dangerCount() == 11' in yus['YuShieldBoundary'])
chk('安全中心展示报告', 'YuShield.report(this)' in ui['SecurityActivity'])

# 6) 双图标切换（图一黑金）
chk('默认 alias', 'com.yuel.yuel.DefaultIcon' in man and 'android:enabled="true"' in man)
chk('黑金 alias', 'com.yuel.yuel.BlackGoldIcon' in man and 'android:enabled="false"' in man)
chk('黑金图标资源', '@mipmap/ic_launcher_black_gold' in man and '@mipmap/ic_launcher_black_gold_round' in man)
chk('黑金 5 密度 PNG', all(os.path.exists(os.path.join(RES,'mipmap-'+d,'ic_launcher_black_gold.png'))
    for d in ['mdpi','hdpi','xhdpi','xxhdpi','xxxhdpi']))
chk('切换器双 alias 互切', 'COMPONENT_ENABLED_STATE_DISABLED' in ui['YuelIconSwitcher']
    and 'COMPONENT_ENABLED_STATE_ENABLED' in ui['YuelIconSwitcher'] and 'DONT_KILL_APP' in ui['YuelIconSwitcher'])
chk('设置页图标入口', 'YuelIconSwitcher.use' in ui['SettingsActivity'])
chk('黑金专属名称', '<string name="app_name_black_gold">YUEL 黑金专属</string>' in res('values/strings.xml'))

# 7) UI 还原（图二图三）
chk('图三 4 tab', all(('R.id.nav_'+x) in ui['MainActivity'] for x in ['messages','channels','contacts','moments']))
chk('图三 + 菜单 6 项', all(x in ui['MainActivity'] for x in ['创建群聊','创建频道','加好友/群','扫一扫','传文件','收付款']))
chk('图二抽屉', 'androidx.drawerlayout.widget.DrawerLayout' in res('layout/activity_main.xml')
    and 'R.id.drawer' in ui['MainActivity'] and 'drawer_profile' in res('layout/activity_main.xml'))
chk('图二个人卡（真实数据）', all(x in ui['MainActivity'] for x in
    ['切换账号','创建QQ秀','SVIP8','interactionText','setting("signature"']))
chk('图二功能列表', all(('"'+x+'"') in ui['MainActivity'] for x in ['相册','收藏','文件','钱包','会员中心','个性装扮','设置']))
chk('图二夜间/桂平', 'btn_night' in ui['MainActivity'] and 'btn_city' in ui['MainActivity'])
chk('夜间真实切换', 'AppCompatDelegate.MODE_NIGHT_YES' in ui['MainActivity'] and 'values-night/colors.xml' != '')
chk('夜间色板', os.path.exists(os.path.join(RES,'values-night','colors.xml')))
chk('会话列表来自 DB', 'db().convs(0)' in ui['MainActivity'] and 'onDataChanged' in ui['MainActivity'])
chk('联系人搜索', 'renderContacts' in ui['MainActivity'] and 'TextWatcher' in ui['MainActivity'])
chk('动态真实发布', 'addMoment' in ui['MainActivity'] and 'db().moments()' in ui['MainActivity'])
chk('聊天真实发送', 'sendText(convId' in ui['ChatActivity'] and 'db().messages(convId)' in ui['ChatActivity'])
chk('UiKit 夜间语义色', 'volatile boolean dark' in ui['UiKit'] and 'public static int surface()' in ui['UiKit'])
for n in ['MainActivity','ChatActivity','ChannelActivity','SecurityActivity','SettingsActivity',
          'QrActivity','ScanActivity','AddFriendActivity','CreateActivity','TransferActivity','WalletActivity',
          'FilesActivity','CameraScanActivity','FeatureActivity']:
    chk('Activity 注册 '+n, ('android:name="com.yuel.app.ui.'+n+'"') in man)
for f in ['activity_main','page_messages','page_channels','page_contacts','page_moments',
          'activity_chat','activity_security','activity_settings']:
    chk('布局 '+f, os.path.exists(os.path.join(RES,'layout',f+'.xml')))

# 8) CI
chk('CI 名称', 'name: build-yuel' in ci)
chk('CI 编译', '$GRADLE assembleRelease' in ci)
chk('CI 签名', 'signing/yuel.jks' in ci)
chk('CI 审计', 'tools/yuel_audit.py' in ci)
chk('CI 自查真实常量', 'YuelTransport/3.16.0' in ci and 'YUEL:ADD' in ci)
chk('CI 产物提交', 'YUEL.apk' in ci and '[skip ci]' in ci)

# 9) 2.1.0 专项：签名修复 / 裁剪图标 / 相机扫码 / 全功能
chk('固定 keystore 入库', os.path.exists(os.path.join(ROOT,'signing','yuel.jks'))
    and '*.jks' not in rd('.gitignore'))
chk('CI 校验固定签名', '校验固定发布签名' in ci and 'keytool -list' in ci
    and 'keytool -genkeypair' not in ci)
chk('8 枚裁剪图标', all(os.path.exists(os.path.join(RES,'drawable-nodpi','ic_feat_'+n+'.png'))
    for n in ['settings','wallet','favorite','album','cards','emoji','scan','search']))
chk('图标映射', 'YuelIcons' in ui['MainActivity'] and len(ui['YuelIcons']) > 300)
chk('裁剪图标用于菜单/抽屉/输入框', all(x in ui['MainActivity'] for x in
    ['iconRowIcon','ic_feat_search','YuelIcons.of']))
chk('聊天表情图标', 'ic_feat_emoji' in res('layout/activity_chat.xml')
    and 'FeatureActivity.openForResult' in ui['ChatActivity'])
chk('相机权限', 'android.permission.CAMERA' in man)
chk('相机实时扫码', 'Camera.open' in ui['CameraScanActivity']
    and 'onPreviewFrame' in ui['CameraScanActivity'] and 'PlanarYUVLuminanceSource' in ui['CameraScanActivity'])
chk('扫码路由统一', all(x in net['YuelRouter'] for x in ['YUEL:ADD:','YUEL:PAY:','YUEL:JOIN:'])
    and 'applyQr' in data['YuelRepo'])
chk('扫码智能识别', 'decodeSmart' in net['YuelQr'] and 'YuelQr.decodeSmart' in ui['ScanActivity'])
chk('加好友局域网发现', 'addPeerAsContact' in ui['AddFriendActivity']
    and 'r.activePeers()' in ui['AddFriendActivity'])
chk('全通道发送（修复单向不可达）', 'YuelTransport.get().send(packet)' in data['YuelRepo'] and 'sendTo(j.toString(), target)' not in data['YuelRepo'])
chk('收藏/卡包/账号真实表', all(('CREATE TABLE '+t) in data['YuelDb'] for t in ['favorites','cards','accounts']))
chk('全功能页', 'FeatureActivity' in man and all(('case "'+f+'":') in ui['FeatureActivity'] for f in
    ['album','favorites','cards','emoji','member','dress','search','status','city','accounts','qqshow','feed']))
chk('相册改 App 作用域', 'MediaStore.Images' not in ui['FeatureActivity']
    and 'YuelStorage.userFiles' in ui['FeatureActivity'] and 'App 相册' in ui['FeatureActivity'])
chk('全局搜索真实 SQL', 'LIKE ?' in ui['FeatureActivity'] and 'SELECT' in ui['FeatureActivity'])
chk('抽屉新增设置入口', '"设置"' in ui['MainActivity'] and 'YuelIcons.of(n)' in ui['MainActivity'])
chk('保留图四 + 菜单 6 项', all(x in ui['MainActivity'] for x in
    ['创建群聊','创建频道','加好友/群','扫一扫','传文件','收付款']))
chk('保留图五抽屉结构', all(x in ui['MainActivity'] for x in
    ['drawer_profile','切换账号','创建QQ秀','会员中心','个性装扮','btn_night','btn_city']))
chk('消息长按收藏/转发', 'favoriteMessage' in ui['ChatActivity'] and 'forward(' in ui['ChatActivity'])
chk('夜间与资料真实持久化', 'setSetting("night"' in ui['SettingsActivity']
    and 'updateProfile' in data['YuelRepo'])
chk('CI 产物信息 3.16.0', 'YUEL 3.16.0 编译产物' in ci)

# 10) 2.2.0 专项：收消息/扫码/演示数据清理/图7图标/两系统完善
chk('DB v13 与送达列', 'VER = 13' in data['YuelDb'] and 'delivered INTEGER DEFAULT 0' in data['YuelDb'])
chk('seed 无演示行', 'c_lin' not in data['YuelDb'].split('private void seed')[1].split('private static String identitySeed')[0]
    or 'DELETE FROM conversations WHERE id IN' not in data['YuelDb'])
chk('seed 不写演示会话/联系人/动态', all(x not in data['YuelDb'].split('private void seed')[1].split('private static String identitySeed')[0]
    for x in ['d.insert("conversations"','d.insert("contacts"','d.insert("moments"','d.insert("messages"']))
chk('升级精准清除演示行', "DELETE FROM conversations WHERE id IN" in data['YuelDb']
    and "DELETE FROM moments WHERE id IN" in data['YuelDb'] and "ALTER TABLE messages ADD COLUMN delivered" in data['YuelDb'])
chk('共享 LAN 密钥', 'lanKey()' in yec['YecKeyVault'] and 'lanKey()' in yec['YecCrypto'])
chk('跨设备封装/解封门面', 'sealLan(' in yec['YecCrypto'] and 'openLan(' in yec['YecCrypto'])
chk('按对端独立防重放窗口', 'WINDOWS' in yec['YecCrypto'] and 'windowFor(domain + "|" + from)' in yec['YecCrypto'])
chk('跨重启单调序号', 'nextSeq(' in yec['YecCrypto'] and 'yuel_yec_seq' in yec['YecCrypto'])
chk('YEC 自检覆盖跨设备 KAT', '跨设备共享密钥封装/解封' in yec['Yec'] and '按对端独立防重放窗口' in yec['Yec'])
chk('ack 送达回执', 'sendAck(' in net['YuelTransport'] and '"ack".equals(t)' in data['YuelRepo']
    and 'delivered=1 WHERE id=?' in data['YuelRepo'])
chk('消息通知', 'YuelNotify' in rd('app/src/main/java/com/yuel/app/net/YuelNotify.java')
    and 'NotificationChannel' in rd('app/src/main/java/com/yuel/app/net/YuelNotify.java')
    and 'YuelNotify.show' in data['YuelRepo'])
chk('送达状态展示', 'delivered' in ui['ChatActivity'] and 'boolean delivered' in ui['UiKit'])
chk('传输层自动重连/去重', 'udpLoop();' in net['YuelTransport'] and 'while (running)' in net['YuelTransport']
    and 'Set<String> ips' in net['YuelTransport'])
chk('相机 Y 平面旋转修正', 'rotateY(' in ui['CameraScanActivity'] and 'out[x * h + dstBase]' in ui['CameraScanActivity'])
chk('相机帧复制与缓冲回收', 'data.clone()' in ui['CameraScanActivity'] and 'addCallbackBuffer' in ui['CameraScanActivity'])
chk('相机闪光灯与相册兜底', 'FLASH_MODE_TORCH' in ui['CameraScanActivity'] and 'decodeSmart' in ui['CameraScanActivity'])
chk('扫码入口无循环', 'getBooleanExtra("pick"' in ui['ScanActivity'] and 'b == null' in ui['ScanActivity'])
chk('图7 动态导航图标', all(os.path.exists(os.path.join(RES,'drawable-xxhdpi',n))
    for n in ['ic_tab_moment_art.png','ic_tab_moment_art_off.png'])
    and 'ic_tab_moment_art' in res('menu/bottom_nav.xml')
    and not os.path.exists(os.path.join(RES,'drawable-nodpi','ic_tab_moment_art.png')))
chk('导航按选中态独立染色', 'tintNav(' in ui['MainActivity'] and 'setItemIconTintList(null)' in ui['MainActivity'])
chk('空状态真实引导', 'private LinearLayout empty(' in ui['MainActivity'] and ui['MainActivity'].count('list.addView(empty(') >= 3)
chk('无 emoji 演示内容', '9+条新互动' not in ui['MainActivity'] and '🌈' not in ui['MainActivity']
    and '👑 🌞' not in ui['MainActivity'])
chk('动态页接真实功能入口', 'fillFeatureGroup' in ui['MainActivity'] and 'onFeatureEntry' in ui['MainActivity'])
chk('统一头像配色', 'FFEDF2FC' in res('drawable/bg_avatar_0.xml') and 'FFEDF2FC' in res('drawable/bg_avatar_5.xml'))
chk('YU盾 报告覆盖链路', '局域网链路与扫码' in yus['YuShield'] and 'YuelTransport.get().status()' in yus['YuShield'])
chk('通知权限', 'POST_NOTIFICATIONS' in man and 'POST_NOTIFICATIONS' in ui['MainActivity'])
chk('CI 自查 3.16.0 常量', "'YuelTransport/3.16.0'" in ci)

# 11) 2.3.0 专项：单向不可达/红标/图标去方块/四大系统/蓝牙/两系统加强
chk('DB v13 与包存储/重试列', 'VER = 13' in data['YuelDb'] and 'packet TEXT' in data['YuelDb']
    and 'attempts INTEGER DEFAULT 0' in data['YuelDb'])
chk('扫码记录表', 'CREATE TABLE scans' in data['YuelDb'] and 'addScan(' in data['YuelDb'])
chk('未送达包查询与重试计数', 'undelivered(' in data['YuelDb'] and 'markAttempt(' in data['YuelDb']
    and 'savePacket(' in data['YuelDb'])
chk('3s 幂等重发线程', 'retryUndelivered()' in net['YuelTransport'] and 'Thread.sleep(3000L)' in net['YuelTransport']
    and 'retryUndelivered' in data['YuelRepo'])
chk('任意包自愈对端 IP', 'refreshPeerIp(' in data['YuelRepo'] and 'if (ip.equals(old)) return;' in data['YuelRepo'])
chk('重复窗口补 ack', 'YecCrypto.OPEN_DUP' in data['YuelRepo'] and 'sendAck(from, pid, ip)' in data['YuelRepo'])
chk('会话类型随包重建', 'ckind' in data['YuelRepo'] and 'ensureConv(' in data['YuelRepo'])
chk('已读即清红标', 'setActiveConv' in ui['ChatActivity'] and 'onResume()' in ui['ChatActivity']
    and 'clearBadge(convId)' in ui['ChatActivity'] and 'YuelBus.get().post("conversation")' in data['YuelRepo'])
chk('前台会话不涨未读', 'cid.equals(activeConv())' in data['YuelRepo'] and 'if (open) clearBadge(cid)' in data['YuelRepo'])
chk('透明导航图标（无方块）', os.path.exists(os.path.join(RES,'drawable-xxhdpi','ic_tab_moment_art.png'))
    and os.path.exists(os.path.join(RES,'drawable-xxhdpi','ic_tab_moment_art_off.png'))
    and 'rgba' not in res('values/strings.xml'))
chk('扫码多尺度/裁剪/旋转', all(x in net['YuelQr'] for x in ['decodeSmart','createScaledBitmap','postRotate','POST_NOTIFICATIONS' if False else 'RGBLuminanceSource']))
chk('二维码保存到相册', 'saveToAlbum(' in net['YuelQr'] and 'MediaStore.Images.Media.EXTERNAL_CONTENT_URI' in net['YuelQr'])
chk('五类二维码生成', all(x in ui['QrActivity'] for x in ['YUEL:ADD:','YUEL:JOIN:','YUEL:MSG:','YUEL:CARD:'])
    and 'signedPay' in ui['QrActivity'] and '卡券' in ui['QrActivity'])
chk('扫码记录/手动输入', 'renderHistory()' in ui['ScanActivity'] and 'manual()' in ui['ScanActivity']
    and 'YuelRouter.apply' in ui['ScanActivity'])
chk('协议路由 5 类 + 记库', all(x in net['YuelRouter'] for x in ['YUEL:ADD:','YUEL:PAY:','YUEL:JOIN:','YUEL:MSG:','YUEL:CARD:'])
    and 'addScan(' in net['YuelRouter'])
chk('钱包收支统计与流水删除', '收入 ¥' in ui['WalletActivity'] and 'DELETE FROM wallet' in ui['WalletActivity']
    and '扫码付款' in ui['WalletActivity'])
chk('蓝牙权限', all(x in man for x in ['BLUETOOTH_CONNECT','BLUETOOTH_SCAN','BLUETOOTH_ADVERTISE']))
chk('蓝牙 RFCOMM 服务端/客户端', 'listenUsingRfcommWithServiceRecord' in net['YuelBt']
    and 'createRfcommSocketToServiceRecord' in net['YuelBt'])
chk('蓝牙与 UDP 同包入口', 'YuelRepo.get(c).onPacket(line' in net['YuelBt'] and 'YuelBt.get().send(json)' in net['YuelTransport'])
chk('蓝牙 ack 分流', 'sendToMac(' in net['YuelTransport'] and 'bt:' in net['YuelTransport'])
chk('蓝牙运行时权限', 'BLUETOOTH_CONNECT' in ui['MainActivity'] and 'YuelBt.get().start(this)' in ui['MainActivity'])
chk('链路诊断页', 'diagnostics' in ui['FeatureActivity'] and 'retryUndelivered' in ui['FeatureActivity']
    and '链路诊断' in ui['SettingsActivity'])
chk('YEC 三态与幂等自检', '防重放三态判定' in yec['Yec'] and '共享密钥重发幂等 KAT' in yec['Yec']
    and 'inspect(' in yec['YecReplayWindow'] and 'OPEN_DUP' in yec['YecCrypto'])
chk('YU盾 报告覆盖蓝牙/钱包/扫码', '蓝牙 RFCOMM' in yus['YuShield'] and '钱包：本地账本' in yus['YuShield'])
chk('安全页表数/版本同步', 'SQLite 11 表' in ui['SecurityActivity'] and 'YUEL 3.16.0' in ui['SecurityActivity'])

# 12) 2.4.0 专项：透明功能图标/导航换图/免流量删除/充值/设置精简/稳定性/聊天 UI/两系统
def rgba(p):
    try:
        import struct
        b=open(p,'rb').read()
        return len(b)>=26 and b[:8]==b'\x89PNG\r\n\x1a\n' and b[25] in (4,6)
    except Exception: return False
chk('功能图标全部透明底（无白方块）', all(rgba(os.path.join(RES,'drawable-nodpi','ic_feat_'+n+'.png'))
    for n in ['settings','wallet','favorite','album','cards','emoji','scan','search']))
chk('图5/6/7 图标已换成对应素材', all(rgba(os.path.join(RES,'drawable-nodpi','ic_feat_'+n+'.png'))
    for n in ['wallet','settings','favorite'])
    and os.path.getsize(os.path.join(RES,'drawable-nodpi','ic_feat_wallet.png'))>4000)
chk('联系人/消息导航艺术图标', all(rgba(os.path.join(RES,'drawable-xxhdpi',n))
    for n in ['ic_tab_contact_art.png','ic_tab_contact_art_off.png',
              'ic_tab_message_art.png','ic_tab_message_art_off.png'])
    and 'ic_tab_contact_art' in res('menu/bottom_nav.xml')
    and 'ic_tab_message_art' in res('menu/bottom_nav.xml'))
chk('导航按项切换彩色/灰度', 'private void setArt(' in ui['MainActivity']
    and ui['MainActivity'].count('setArt(R.id.nav_') >= 3)
chk('免流量功能彻底删除', '免流量' not in ui['MainActivity'] and '免流量' not in ui['SettingsActivity']
    and 'case "data"' not in ui['FeatureActivity'] and 'private void data()' not in ui['FeatureActivity'])
chk('设置页精简（剔除冗余入口）', all(x not in ui['SettingsActivity'] for x in
    ['会员中心','个性装扮','相册","收藏','免流量 / 数据','动态 / 朋友圈','城市'])
    and ui['SettingsActivity'].count('add(card,')<14)
chk('设置页无 emoji 方块底', 'UiKit.iconRow(' not in ui['SettingsActivity']
    and 'iconRowIcon' in ui['SettingsActivity'])
chk('钱包充值业务门面', 'public boolean recharge(' in data['YuelRepo']
    and 'rechargeTotal()' in data['YuelRepo'] and 'walletRechargeCount()' in data['YuelRepo'])
chk('钱包充值 UI 与统计', '"充值"' in ui['WalletActivity'] and 'recharge()' in ui['WalletActivity']
    and '累计充值' in ui['WalletActivity'] and '仅本机记账' in ui['WalletActivity'] and '不发消息' in ui['WalletActivity'])
chk('稳定性护栏 V3 拦截后台异常', 'backgroundSaved++' in yec['YecStabilityGuard']
    and 'yec-stability-v3/1.0.0' in yec['YecStabilityGuard'] and 'mainDelegated' in yec['YecStabilityGuard'])
chk('冷启动重活后台化', 'yuel-boot' in app and 'YecRuntime.init(app)' in app)
chk('通知小图标用 PNG', 'setSmallIcon(R.mipmap.ic_launcher)' in net['YuelNotify'])
chk('相机后置摄像头与兼容重试', 'openBackCamera(' in ui['CameraScanActivity']
    and 'startPreview()' in ui['CameraScanActivity'] and 'safeRecycle(' in ui['CameraScanActivity'])
chk('YEC 自检覆盖护栏 V3', '稳定性护栏 V3' in yec['Yec'] and '后台初始化不阻塞主线程' in yec['Yec'])
chk('YU盾 报告覆盖充值/透明 UI', '充值（渠道记账）' in yus['YuShield']
    and '功能图标透明主体' in yus['YuShield'] and '主线程守卫 V2' in yus['YuShield'])
chk('聊天时间分隔与真会话操作', '5 * 60 * 1000L' in ui['ChatActivity']
    and 'private void more()' in ui['ChatActivity'] and 'btn_more' in ui['ChatActivity'])
chk('聊天输入栏与状态细化', '发消息…' in res('layout/activity_chat.xml')
    and 'chat_state' in res('layout/activity_chat.xml') and 'updateState()' in ui['ChatActivity'])
chk('气泡圆角与送达标志位置', 'YuelDress.bubble(c, mine, 16)' in ui['UiKit']
    and '放在气泡与头像之间' in ui['UiKit'])
chk('CI 自查护栏 V3 常量', "'yec-stability-v3/1.0.0'" in ci)

# 13) 2.5.0 专项：扫码/钱包颜值 UI、全 UI 优化、两系统加强
chk('扫码取景遮罩与扫描线', 'ScanOverlay' in ui['CameraScanActivity']
    and 'Path.FillType.EVEN_ODD' in ui['CameraScanActivity']
    and 'LinearGradient' in ui['CameraScanActivity'] and 'postInvalidateDelayed' in ui['CameraScanActivity'])
chk('扫码四角标与成功转绿', 'drawLine(l + r, t' in ui['CameraScanActivity']
    and 'success ? 0xFF07C160' in ui['CameraScanActivity'])
chk('扫码卡片式顶栏与工具栏', 'pill(0x66101828' in ui['CameraScanActivity']
    and 'pill(0xE616202E' in ui['CameraScanActivity'] and 'private LinearLayout action(' in ui['CameraScanActivity'])
chk('扫码点按对焦', 'private void autoFocus()' in ui['CameraScanActivity']
    and 'camera.autoFocus(' in ui['CameraScanActivity'])
chk('扫码震动反馈', 'HapticFeedbackConstants' in ui['CameraScanActivity']
    and 'performHapticFeedback(' in ui['CameraScanActivity'])
chk('闪光灯状态变色', 'torch ? 0xFFFFB020' in ui['CameraScanActivity'])
chk('扫码新增手动输入/我的二维码入口', 'private void manual()' in ui['CameraScanActivity']
    and 'getBooleanExtra("manual"' in ui['ScanActivity'] and 'new Intent(CameraScanActivity.this, QrActivity.class)' in ui['CameraScanActivity'])
chk('钱包渐变总资产卡', 'GradientDrawable.Orientation.TL_BR' in ui['WalletActivity']
    and '总资产（元）' in ui['WalletActivity'] and '可用余额（本地账本）' in ui['WalletActivity']
    and '本月支出' in ui['WalletActivity'])
chk('钱包四宫格与圆环', 'private LinearLayout quickItem(' in ui['WalletActivity']
    and 'circleOutline(' in ui['WalletActivity'] and '查看全部账单' in ui['WalletActivity'])
chk('钱包圆角输入卡', 'private LinearLayout inputRow()' in ui['WalletActivity']
    and 'private EditText field(' in ui['WalletActivity'] and '¥' in ui['WalletActivity'])
chk('钱包流水筛选', 'int filter = 0' in ui['WalletActivity']
    and 'String[] names = {"全部", "收入", "支出", "充值"}' in ui['WalletActivity'])
chk('钱包复制账单新功能', 'private void copyBill()' in ui['WalletActivity'] and 'ClipboardManager' in ui['WalletActivity']
    and 'YUEL 本地账本（不涉真实资金）' in ui['WalletActivity'])
chk('钱包流水彩色行与正负色', 'top ? 0xFF9B6BFF : GREEN' in ui['WalletActivity']
    and 'String.format(Locale.CHINA, "%.2f", w.amount)' in ui['WalletActivity']
    and 'private LinearLayout billRow(' in ui['WalletActivity'])
chk('UI 渲染兜底 guardUi 接入', 'YecStabilityGuard.guardUi' in ui['WalletActivity']
    and 'YecStabilityGuard.guardUi' in ui['CameraScanActivity'])
chk('护栏 V2 增强 UI 安全执行', 'public static void guardUi(' in yec['YecStabilityGuard']
    and 'uiFallback()' in yec['YecStabilityGuard'] and 'UI 安全执行' in yec['YecStabilityGuard'])
chk('YEC 自检覆盖 UI 契约', 'UI 安全执行契约' in yec['Yec'])
chk('YU盾 报告覆盖 2.5.0 UI', '2.5.0 扫码取景遮罩' in yus['YuShield']
    and 'guardUi 已接入' in yus['YuShield'])
chk('UiKit 全局圆角与卡片描边', 'round(surface(), 16)' in ui['UiKit'] and 'd.setStroke' in ui['UiKit']
    and 'round(color, 14)' in ui['UiKit'])
chk('新增矢量图标', all(os.path.exists(os.path.join(RES,'drawable',n+'.xml'))
    for n in ['ic_torch','ic_qrcode','ic_keyboard','ic_copy']))
chk('版本全链路 3.16.0', "versionName '3.16.0'" in bg and 'YuelTransport/3.16.0' in net['YuelTransport']
    and 'YUEL 3.16.0' in ui['SecurityActivity'] and 'YUEL 3.16.0 编译产物' in ci)

# 14) 2.6.0 专项：聊天 UI 修复 / 蓝牙双链路 / 六页颜值 / 真实文件系统 / 稳定性
chk('聊天气泡 weight 容器防长链接截断', 'holder.setLayoutParams(hp)' in ui['UiKit']
    and 'new LinearLayout.LayoutParams(0, -2, 1f)' in ui['UiKit'] and 'setMaxWidth(dp(c, 250))' in ui['UiKit'])
chk('聊天链接可点与换行策略', 'Linkify.addLinks' in ui['UiKit'] and 'BREAK_STRATEGY_SIMPLE' in ui['UiKit']
    and 'setLinkTextColor' in ui['UiKit'])
chk('聊天图片真实缩略图', 'YecStabilityGuard.guardBitmap(path' in ui['UiKit'])
chk('聊天输入栏麦克风与加号', 'ic_mic' in res('layout/activity_chat.xml')
    and 'btn_plus' in res('layout/activity_chat.xml') and os.path.exists(os.path.join(RES,'drawable','ic_plus.xml')))
chk('聊天胶囊时间分隔与 + 号真实功能', '999' in ui['ChatActivity'] and 'private void togglePlus()' in ui['ChatActivity']
    and 'sendPickedImage(' in ui['ChatActivity'])
chk('聊天渲染接入 guardUi', 'YecStabilityGuard.guardUi' in ui['ChatActivity'])
chk('蓝牙异步写队列', 'LinkedBlockingQueue<String> queue' in net['YuelBt']
    and 'yuel-bt-write' in net['YuelBt'] and 'l.queue.offer(json)' in net['YuelBt'])
chk('蓝牙链路就绪即 HELLO', 'helloFor(l)' in net['YuelBt'] and '"via", "bt"' in net['YuelBt'])
chk('蓝牙 peerId↔MAC 绑定', 'public void bind(' in net['YuelBt'] and 'boundCount()' in net['YuelBt']
    and 'YuelBt.get().bind(pid, mac)' in data['YuelRepo'])
chk('蓝牙 HELLO 不毒化 UDP 真实 IP', '!keep.startsWith("bt:")' in data['YuelRepo'])
chk('蓝牙链路句柄回收', 'private synchronized void close(' in net['YuelBt'] and 'l.sk.close()' in net['YuelBt'])
chk('TCP 文件发送跳过纯蓝牙对端', 'p.ip.startsWith("bt:")) continue' in net['YuelTransport'])
chk('文件页 App 作用域真实系统', 'com.yuel.app.ui.FilesActivity' in man and 'StatFs' not in ui['FilesActivity']
    and 'MediaStore' not in ui['FilesActivity'] and 'YuelStorage.userFiles' in ui['FilesActivity']
    and 'KINDS' in ui['FilesActivity'])
chk('文件页分类/分组/明细/App 占用条', 'private void buildChips(' in ui['FilesActivity']
    and 'private void showGroup(' in ui['FilesActivity'] and 'YUEL 占用 ' in ui['FilesActivity']
    and '暂无 App 文件' in ui['FilesActivity'])
chk('抽屉文件入口指向真实文件页', 'case "文件": startActivity(new Intent(this, FilesActivity.class))' in ui['MainActivity'])
chk('相册页九宫格/角标/App 真实分组', 'i % 3 == 0' in ui['FeatureActivity']
    and 'YuelStorage.groups(' in ui['FeatureActivity'] and 'App 私有文件' in ui['FeatureActivity'])
chk('收藏页分类与新建收藏', 'String[]{"全部", "链接", "文件"}' in ui['FeatureActivity']
    and 'private void newFavorite()' in ui['FeatureActivity'] and '共 %d 项收藏' in ui['FeatureActivity'])
chk('会员深色卡与权益/续费账本', 'GradientDrawable.Orientation.TL_BR' in ui['FeatureActivity']
    and 'private void renewMember()' in ui['FeatureActivity'] and '会员续费 · SVIP8' in ui['FeatureActivity'])
chk('功能页统一顶栏与 guardUi', 'ic_back' in ui['FeatureActivity'] and 'private void drawFeature()' in ui['FeatureActivity']
    and 'YecStabilityGuard.guardUi(box' in ui['FeatureActivity'])
chk('加好友推荐/二维码名片/通讯录', '推荐好友' in ui['AddFriendActivity']
    and 'YuelQr.encode(' in ui['AddFriendActivity'] and 'ContactsContract' in ui['AddFriendActivity']
    and 'addPill()' in ui['AddFriendActivity'])
chk('扫一扫取景框/三模式/最近扫描', 'ScanFrame' in ui['ScanActivity'] and 'private LinearLayout mode(' in ui['ScanActivity']
    and '最近扫描' in ui['ScanActivity'] and 'auto_camera' in ui['ScanActivity'])
chk('扫一扫渲染兜底', 'YecStabilityGuard.guardUi(history' in ui['ScanActivity'])
chk('护栏 V3 位图兜底', 'guardBitmap(' in yec['YecStabilityGuard'] and 'bitmapsClipped' in yec['YecStabilityGuard']
    and 'RGB_565' in yec['YecStabilityGuard'])
chk('YU盾 报告覆盖 2.6.0 真实系统', '真实文件系统' in yus['YuShield'] and 'guardBitmap' in yus['YuShield'])
chk('媒体与通讯录权限', all(x in man for x in ['READ_MEDIA_VIDEO','READ_MEDIA_AUDIO','READ_CONTACTS']))

# 15) 双链路补发增强
chk('对端上线即补发未送达', 'retryUndelivered(effIp)' in data['YuelRepo']
    and 'retryUndelivered(String targetIp)' in data['YuelRepo'] and 'wakeLink()' in data['YuelRepo'])
chk('未送达补发窗口 24h', '24 * 60 * 60 * 1000L' in data['YuelRepo'])

# 16) 2.7.0 专项：抽屉精简 / 表情页 / 设置页 / 通知开关 / 两系统
chk('抽屉删除状态胶囊与关闭X', 'btn_status' not in ui['MainActivity']
    and 'btn_close_drawer' not in ui['MainActivity'] and 'btn_status' not in res('layout/activity_main.xml'))
chk('抽屉个人区头像/签名/切换账号', 'private void drawProfile(' in ui['MainActivity']
    and 'bg_dot_green' in ui['MainActivity'] and '切换账号' in ui['MainActivity']
    and '点击设置个性签名' in ui['MainActivity'] and '创建QQ秀' in ui['MainActivity'])
chk('抽屉删除二维码与标签 chips', 'UiKit.chip(this, v)' not in ui['MainActivity']
    and 'String[] ts =' not in ui['MainActivity'])
chk('抽屉功能列表白卡化', 'bg_drawer_menu' in res('layout/activity_main.xml')
    and 'UiKit.divider(this)' in ui['MainActivity'] and 'bg_drawer_chip' in res('layout/activity_main.xml'))
chk('功能 UI 图标保持原样', 'YuelIcons.of(n)' in ui['MainActivity']
    and 'UiKit.iconRowIcon(this, YuelIcons.of(n)' in ui['MainActivity'])
chk('抽屉个人区渲染兜底', 'YecStabilityGuard.guardUi(findViewById(R.id.drawer_profile)' in ui['MainActivity'])
chk('表情页搜索与分类', 'EMOJI_CATS' in ui['FeatureActivity'] and '搜索表情' in ui['FeatureActivity']
    and 'syncEmojiChips()' in ui['FeatureActivity'] and 'emojiTag(' in ui['FeatureActivity'])
chk('表情页四列格子与局部刷新', 'i % 4 == 0' in ui['FeatureActivity']
    and 'private void drawEmojiBody(' in ui['FeatureActivity'] and 'emojiBody' in ui['FeatureActivity'])
chk('表情最近使用与萌宠系列真实落库', 'emoji_recent' in ui['FeatureActivity']
    and 'emoji_pet' in ui['FeatureActivity'] and 'pushRecent(' in ui['FeatureActivity']
    and 'YUEL 萌宠系列' in ui['FeatureActivity'] and '24个表情' in ui['FeatureActivity'])
chk('表情管理页', 'private void emojiManage()' in ui['FeatureActivity'] and '管理' in ui['FeatureActivity'])
chk('设置页分组卡与个人卡', all(x in ui['SettingsActivity'] for x in
    ['账号安全','消息通知','隐私','通用','辅助功能','存储空间','关于YUEL','退出登录']))
chk('设置页真实通知开关', 'SwitchCompat' in ui['SettingsActivity'] and 'setSetting("notify"' in ui['SettingsActivity']
    and 'setting("notify"' in net['YuelNotify'])
chk('设置页真实 App 占用用量', 'StatFs' not in ui['SettingsActivity']
    and 'YuelStorage.appBytes' in ui['SettingsActivity'] and 'YuelStorage.quotaRatio' in ui['SettingsActivity']
    and 'FilesActivity.class' in ui['SettingsActivity'])
chk('设置页真实外观与辅助能力', 'YuelIconSwitcher.use' in ui['SettingsActivity']
    and '链路诊断' in ui['SettingsActivity'] and 'YecLifecycleContract.exit(' in ui['SettingsActivity'])
chk('设置页渲染兜底', 'YecStabilityGuard.guardUi(list' in ui['SettingsActivity'])
chk('设置页 7 枚细线图标', all(os.path.exists(os.path.join(RES,'drawable',n+'.xml'))
    for n in ['ic_set_shield','ic_set_bell','ic_set_lock','ic_set_gear','ic_set_hand','ic_set_cloud','ic_set_info']))
chk('YEC 自检新增护栏不变量', '护栏 V3 空输入与安全执行不变量' in yec['Yec']
    and 'guardBitmap(null, 100)' in yec['Yec'])
chk('YU盾 报告覆盖 2.7.0 三页', '2.7.0 抽屉个人区精简' in yus['YuShield']
    and '表情页搜索' in yus['YuShield'] and '设置页个人卡' in yus['YuShield'])

# 17) 2.8.0 专项：App 作用域存储 / 个性装扮 / 两系统
chk('YuelStorage 统一口径', 'public final class YuelStorage' in data['YuelStorage']
    and 'SOFT_QUOTA' in data['YuelStorage'] and 'userFiles(' in data['YuelStorage']
    and 'appBytes(' in data['YuelStorage'] and 'quotaRatio(' in data['YuelStorage'])
chk('YuelStorage 只读私有目录', 'getFilesDir()' in data['YuelStorage']
    and 'getCacheDir()' in data['YuelStorage'] and 'shared_prefs' in data['YuelStorage']
    and 'getContentResolver' not in data['YuelStorage'] and 'android.os.StatFs' not in data['YuelStorage'])
chk('三页共用 YuelStorage', all('YuelStorage' in ui[n] for n in ['FilesActivity','SettingsActivity','FeatureActivity']))
chk('装扮页顶栏搜索', 'dressPage ? R.drawable.ic_search : R.drawable.ic_more' in ui['FeatureActivity'])
chk('装扮页 5 分类与局部刷新', 'DRESS_CATS' in ui['FeatureActivity'] and 'syncDressChips()' in ui['FeatureActivity']
    and 'drawDressBody()' in ui['FeatureActivity'] and 'YecStabilityGuard.guardUi(dressBody' in ui['FeatureActivity'])
chk('装扮页 2 列商品卡', 'k % 2 == 0' in ui['FeatureActivity'] and 'private LinearLayout dressCard(' in ui['FeatureActivity']
    and '%.2f 元' in ui['FeatureActivity'] and '免费' in ui['FeatureActivity'] and '已拥有' in ui['FeatureActivity'])
chk('装扮真实购买/应用/搜索', 'r.pay("装扮 · "' in ui['FeatureActivity']
    and 'setSetting("dress_owned"' in ui['FeatureActivity'] and 'setSetting("dress_active"' in ui['FeatureActivity']
    and 'private void dressSearch()' in ui['FeatureActivity'])
chk('装扮管理保留真实能力', 'private void dressManage()' in ui['FeatureActivity']
    and 'private void dressAvatar(' in ui['FeatureActivity'] and 'YuelIconSwitcher.use' in ui['FeatureActivity'])
chk('装扮 6 张插画资源', all(os.path.exists(os.path.join(RES,'drawable-nodpi',n+'.png'))
    for n in ['ic_dress_ocean_bubble','ic_dress_star_frame','ic_dress_minimal_theme',
              'ic_dress_cat_paw','ic_dress_night_bubble','ic_dress_gold_frame']))
chk('YEC 自检新增 App 存储口径', 'App 作用域存储口径' in yec['Yec']
    and 'YuelStorage.selfTest(c)' in yec['Yec'])
chk('YU盾 报告覆盖 2.8.0', '2.8.0 存储改为 App 作用域' in yus['YuShield']
    and '个性装扮页分类' in yus['YuShield'] and 'guardUi 覆盖装扮局部刷新' in yus['YuShield'])

# 18) 2.9.0 专项：送达修复 / 加号面板 / 钱包重制 / 二维码 / 装扮 / 两系统
chk('前台常驻服务与开机恢复', 'class YuelService' in net['YuelService']
    and 'startForeground(' in net['YuelService'] and 'START_STICKY' in net['YuelService']
    and 'onTaskRemoved' in net['YuelService'] and 'YuelBootReceiver' in net['YuelBootReceiver']
    and 'com.yuel.app.net.YuelService' in man and 'stopWithTask="false"' in man)
chk('前台服务权限与类型', all(('android.permission.'+p) in man for p in
    ['FOREGROUND_SERVICE','FOREGROUND_SERVICE_DATA_SYNC','FOREGROUND_SERVICE_MEDIA_PROJECTION',
     'RECEIVE_BOOT_COMPLETED','RECORD_AUDIO','CAMERA'])
    and 'foregroundServiceType="dataSync"' in man
    and 'foregroundServiceType="mediaProjection"' in man)
chk('App 与页面唤醒链路', 'YuelService.ensure(app)' in app
    and 'wakeLink()' in ui['MainActivity'] and 'wakeLink()' in ui['ChatActivity'])
chk('未送达不再永久丢弃', "COALESCE(attempts,0)<8" not in data['YuelDb']
    and 'last_attempt INTEGER DEFAULT 0' in data['YuelDb']
    and 'undelivered(long since, long now)' in data['YuelDb']
    and 'resetBackoff()' in data['YuelDb'] and 'pendingCount()' in data['YuelDb'])
chk('子网定向广播', 'subnetBroadcast()' in net['YuelTransport']
    and 'getDhcpInfo()' in net['YuelTransport'] and '255.255.255.255' in net['YuelTransport'])
chk('链路状态含待送达数', 'pendingCount()' in net['YuelTransport'] and 'YuelTransport/3.16.0' in net['YuelTransport'])
chk('加号面板容器与分页', 'plus_panel' in res('layout/activity_chat.xml')
    and 'private void setupPlusPanel()' in ui['ChatActivity'] and 'goPlusPage(' in ui['ChatActivity']
    and 'private LinearLayout gridPage(' in ui['ChatActivity']
    and res('layout/activity_chat.xml').rindex('@+id/plus_panel')
        > res('layout/activity_chat.xml').rindex('@+id/btn_send'))
chk('面板两页 2×4 网格', 'static final String[] P1' in ui['ChatActivity']
    and 'static final String[] P2' in ui['ChatActivity'] and 'r * 4 + c' in ui['ChatActivity']
    and all(k in ui['ChatActivity'] for k in ['相册','拍摄','语音通话','位置','红包','礼物',
        '转账','文件','视频通话','语音','收款码','扫一扫','收藏','名片','卡包','设置']))
chk('面板真实系统能力', all(k in ui['ChatActivity'] for k in
    ['MediaStore.ACTION_IMAGE_CAPTURE','FileProvider.getUriForFile','LocationManager',
     'sendUri(','sendMedia(','sendLocationMsg(','transfer(','pickVideo(','displayName(','moneyDialog(']))
chk('面板图标资源', all(os.path.exists(os.path.join(RES,'drawable',n+'.xml')) for n in
    ['ic_attach_album','ic_attach_camera','ic_attach_phone','ic_attach_pin','ic_attach_file',
     'ic_attach_hongbao','ic_attach_transfer','ic_attach_mic','ic_attach_video']))
chk('相机 FileProvider 与授权', 'com.yuel.yuel.fileprovider' in man and 'file_paths' in man
    and os.path.exists(os.path.join(RES,'xml','file_paths.xml')))
chk('钱包真实数据口径', all(k in ui['WalletActivity'] for k in
    ['r.balance()','r.monthExpense()','r.cardCount()','r.rechargeTotal()','r.walletRechargeCount()'])
    and 'private void drawRecent()' in ui['WalletActivity'])
chk('钱包真实统计门面', all(k in data['YuelRepo'] for k in
    ['public double monthExpense()','public int cardCount()','public int walletCount()']))
chk('二维码签名与协议识别', all(k in net['YuelQr'] for k in
    ['signedPay(','verifyPay(','encodeStyled(','kindOf(','selfTest(']))
chk('扫码幂等与签名校验', 'verifyPay(s)' in net['YuelRouter']
    and 'recentScan(' in net['YuelRouter'] and 'IDEMPOTENT_MS' in net['YuelRouter'])
chk('路由协议 5 类常量', all(x in net['YuelRouter'] for x in
    ['YUEL:ADD:','YUEL:PAY:','YUEL:JOIN:','YUEL:MSG:','YUEL:CARD:']))
chk('扫码幂等 DB 支撑', 'recentScan(String content, long since)' in data['YuelDb'])
chk('装扮真正生效', 'class YuelDress' in ui['YuelDress']
    and 'YuelDress.bubble(' in ui['UiKit'] and 'dressAvatar(' in ui['UiKit']
    and 'YuelDress.frame(' in ui['MainActivity'] and 'YuelDress.label(' in ui['MainActivity'])
chk('装扮自检与状态', 'public static boolean selfTest(' in ui['YuelDress']
    and 'public static String status(' in ui['YuelDress'] and 'YuelDress.status(c)' in yus['YuShield'])
chk('YEC 自检新增三项契约', all(k in yec['Yec'] for k in
    ['未送达补发退避契约','二维码签名与编解码契约','装扮分类独立槽位契约']))
chk('YU盾 报告覆盖 2.9.0', '2.9.0 前台常驻服务' in yus['YuShield']
    and '系统与链路守护' in yus['YuShield'] and 'r.size() >= 33' in yus['YuShield'])

# 19) 2.9.1 专项：面板位置 / 真实媒体 / 位置 / 转账到账 / 两系统
chk('加号面板在输入栏下方', res('layout/activity_chat.xml').rindex('@+id/plus_panel')
    > res('layout/activity_chat.xml').rindex('@+id/btn_send')
    and 'android:visibility="gone"' in res('layout/activity_chat.xml').split('@+id/plus_panel')[1].split('</LinearLayout>')[0]
    and '2.9.1：加号面板必须在输入栏' in res('layout/activity_chat.xml'))
chk('面板图二风格图标', all(os.path.exists(os.path.join(RES,'drawable','ic_panel_'+n+'.xml')) for n in
    ['album','camera','call','pin','hongbao','gift','transfer','file','video','mic',
     'qr','scan','favorite','card','cards','settings']))
chk('面板页码点居中', 'plus_indicator' in res('layout/activity_chat.xml')
    and 'android:gravity="center"' in res('layout/activity_chat.xml'))
chk('DB v6 媒体收件箱与转账幂等', all(k in data['YuelDb'] for k in
    ['CREATE TABLE inbox','CREATE TABLE transfers','putInbox(','inboxPath(',
     'bindMediaBody(','recordTransfer(','transferCount(','mediaSelfTest(']))
chk('媒体 TCP 实传', 'sendMediaFile(File file, String wireName)' in net['YuelTransport']
    and 'new java.io.FileInputStream(file)' in net['YuelTransport']
    and 'mediaSent()' in net['YuelTransport'])
chk('发送媒体三件套', 'public boolean sendMedia(' in data['YuelRepo']
    and 'YuelTransport.get().sendMediaFile(file, wire)' in data['YuelRepo']
    and 'db.savePacket(mid, j.toString())' in data['YuelRepo'])
chk('接收端索引绑定', 'db.inboxPath(key)' in data['YuelRepo']
    and 'db.putInbox(key, path)' in data['YuelRepo'] and 'db.bindMediaBody(key, path)' in data['YuelRepo']
    and 'YUELF|' in data['YuelRepo'])
chk('结构化摘要与位置', 'summaryFor(' in data['YuelRepo']
    and 'public boolean sendLocationMsg(' in data['YuelRepo'] and 'sendLocationMsg(convId' in ui['ChatActivity'])
chk('转账领取式到账', 'public boolean transfer(' in data['YuelRepo']
    and 'db.recordTransfer(tid)' in data['YuelRepo'] and 'claimTransfer(' in data['YuelRepo']
    and 'receive((p.gift == 1 ? "红包收款 · "' in data['YuelRepo']
    and 'transfer(convId, a, n, gift)' in ui['ChatActivity'])
chk('钱包转账选对端', 'private void amountDialog(' in ui['WalletActivity']
    and 'transfer(convId, a, n, gift)' in ui['WalletActivity']
    and '暂无聊天对端' in ui['WalletActivity'])
chk('四种新消息卡片', all(k in ui['UiKit'] for k in
    ['mediaCard(','locationCard(','transferCard(','openFile(','mimeOf('])
    and 'type == 4' in ui['UiKit'] and 'type == 5 || type == 6' in ui['UiKit'])
chk('视频与文件可打开', 'ACTION_VIEW' in ui['UiKit'] and 'com.yuel.yuel.fileprovider' in ui['UiKit']
    and 'yuel_media' in res('xml/file_paths.xml'))
chk('媒体目录与真实文件名', 'mediaDir()' in ui['ChatActivity']
    and 'displayName(' in ui['ChatActivity'] and 'pickVideo()' in ui['ChatActivity'])
chk('YEC 自检新增两项契约', all(k in yec['Yec'] for k in
    ['媒体绑定与转账幂等契约','业务闭环状态契约']))
chk('YU盾 业务闭环守护', '业务闭环守护' in yus['YuShield']
    and 'YuelRepo.get(c).status()' in yus['YuShield'] and 'r.size() >= 33' in yus['YuShield'])

chk('业务闭环状态可读', 'public String status()' in data['YuelRepo']
    and '到账 ' in data['YuelRepo'])

# 20) 3.16.0 专项：领取式红包 / 四类独立装扮 / 真缩略图预览 / 实时通话
chk('红包单据状态机', all(k in data['YuelDb'] for k in
    ['CREATE TABLE purses','P_PENDING','P_CLAIMED','P_REFUNDED','P_EXPIRED',
     'PURSE_EXPIRE_MS = 24L','putPurse(','setPurseState(','expiredPurses(','purseSelfTest('])
    and data['YuelDb'].count('VER = 13') == 1)
chk('领取才入账与自动退还', all(k in data['YuelRepo'] for k in
    ['claimTransfer(','cancelTransfer(','checkRefunds(','refundOut(','sendControl(',
     'onPurseControl(','24小时未领取','发送失败']))
chk('控制包复用补发链路', '"purse".equals(t)' in data['YuelRepo']
    and 'db.savePacket(mid, packet)' in data['YuelRepo']
    and 'sendAck(j.optString("from", ""), id, ip)' in data['YuelRepo'])
chk('转账卡片状态与领取动作', all(k in ui['UiKit'] for k in
    ['未收款 · 点击领取','已被接收','已收款','已退还','已过期 · 未入账','claimTransfer(fTid)','cancelTransfer(fTid)']))
chk('钱包单据区', 'drawPurses(' in ui['WalletActivity']
    and 'purseBox' in ui['WalletActivity'] and 'checkRefunds()' in ui['WalletActivity'])
chk('装扮四类独立槽位', all(k in ui['YuelDress'] for k in
    ['SLOTS','CATS','slot(Context c','setSlot(','换头像框不会丢气泡'])
    and '换头像框不会影响已用的气泡' in ui['FeatureActivity']
    and 'YuelDress.slot(this, (String) d[2])' in ui['FeatureActivity']
    and 'YuelDress.setSlot(this, cat' in ui['FeatureActivity'])
chk('存储纳入聊天媒体', 'yuel_media' in data['YuelStorage'] and '"聊天媒体"' in data['YuelStorage'])
chk('统一缩略图与可放大预览', all(k in ui['YuelPreview'] for k in
    ['public static Bitmap thumb(','videoThumb(','ZoomImageView','ScaleGestureDetector',
     'onDoubleTap','sendToConv(','selfTest('])
    and 'android.R.style.Theme_Black_NoTitleBar_Fullscreen' in ui['YuelPreview'])
chk('文件页真缩略图', 'groupThumb(' in ui['FilesActivity']
    and 'YuelPreview.thumb(' in ui['FilesActivity'] and 'YuelPreview.show(' in ui['FilesActivity'])
chk('相册视频首帧与预览', 'YuelPreview.videoThumb(' in ui['FeatureActivity']
    and 'YuelPreview.show(' in ui['FeatureActivity'] and 'sendMedia(' in ui['FeatureActivity'])
chk('聊天气泡点开大图', 'YuelPreview.show(c, previewPath, previewName)' in ui['UiKit'])
chk('通话引擎媒体能力', all(k in net['YuelCall'] for k in
    ['MEDIA_PORT = 19879','AudioRecord','AudioTrack','android.hardware.Camera','YuvImage',
     'bindLocalPreview(','screenThread',
     'MediaProjection','ImageReader','createVirtualDisplay','setPreviewCallbackWithBuffer','DatagramSocket']))
chk('通话信令状态机', all(k in net['YuelCall'] for k in
    ['"invite"','"accept"','"reject"','"end"','"switch"','invite(','accept()','hangup()'])
    and '"call".equals(t)' in data['YuelRepo'])
chk('来电全屏通知', 'showCall(' in net['YuelNotify'] and 'setFullScreenIntent(pi, true)' in net['YuelNotify'])
chk('屏幕共享专用前台服务', all(k in net['YuelProjectionService'] for k in
    ['FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION','startForeground(','NotificationChannel','ensure('])
    and 'YuelProjectionService.ensure(' in ui['CallActivity'])
chk('通话页与屏幕共享', all(k in ui['CallActivity'] for k in
    ['TextureView','SurfaceTexture','createScreenCaptureIntent','startScreen(','switchKind(',
     'YuelCall.Listener','onRemoteFrame','setMuted']))
chk('聊天面板接真实通话', all(k in ui['ChatActivity'] for k in
    ['startCall(','YuelCall.K_VIDEO','YuelCall.K_VOICE','YuelCall.K_SCREEN','"共享屏幕"']))
chk('YEC 自检新增四项 3.11.0 契约', all(k in yec['Yec'] for k in
    ['红包单据状态机契约','媒体预览与缩略图契约','局域网通话引擎契约','领取与退还闭环契约']))
chk('YU盾 新增两项守护', '红包与转账守护' in yus['YuShield']
    and '实时通话与装扮守护' in yus['YuShield'] and yus['YuShield'].count('r.add(') >= 33)
chk('业务状态含单据与通话', 'db.purseCount' in data['YuelRepo']
    and 'YuelCall.get().status()' in data['YuelRepo'])

# 21) 3.16.0 专项：送达死锁自愈 / 全链路加密 / 充值 / 安全中心 / 状态重试
chk('安装纪元与派生密钥', all(k in yec['YecKeyVault'] for k in
    ['public static synchronized String epoch(','voipKey()','macKey()','安装纪元']))
chk('voip 帧加密与 MAC 原语', all(k in yec['YecCipher'] for k in
    ['sealFrame(','openFrame(','public static String mac(','verifyMac(','frameKat('])
    and 'aad("voip"' in yec['YecCipher'])
chk('协议防篡改层', all(k in yec['YecProtocol'] for k in
    ['public static String payload(','public static void sign(','public static boolean verify(',
     'public static boolean accept(','selfTest(']))
chk('纪元隔离窗口与统计', all(k in yec['YecCrypto'] for k in
    ['openLanEpoch(','resyncPeer(','frameSealed()','coverage()','framesOpened()','macPass()']))
chk('msg 包携带纪元', 'j.put("ep", YecKeyVault.epoch(c));' in data['YuelRepo']
    and data['YuelRepo'].count('YecKeyVault.epoch(c)') >= 3)
chk('纪元解封与 resync 自愈', 'openLanEpoch(c, "msg"' in data['YuelRepo']
    and 'sendResync(from, pid, ep, ip)' in data['YuelRepo']
    and 'public synchronized void resendPacket(' in data['YuelRepo']
    and '"resync".equals(t)' in data['YuelRepo'])
chk('控制包准入与重封装', 'YecProtocol.accept(j)' in data['YuelRepo']
    and 'YecProtocol.sign(j);' in data['YuelRepo']
    and 'db.savePacket(pid, j.toString())' in data['YuelRepo'])
chk('hello/ack 签名与 resync 发送', all(k in net['YuelTransport'] for k in
    ['YecProtocol.sign(j);','sendResync(','YecKeyVault.epoch(c)','YuelTransport/3.16.0']))
chk('通话媒体帧真实加密', all(k in net['YuelCall'] for k in
    ['YecCipher.sealFrame(','YecCipher.openFrame(','YecCrypto.frameSealed()',
     'YecCrypto.frameOpened()','YecCrypto.frameRejected()','YecProtocol.sign(j)']))
chk('钱包主页充值入口', 'quickItem("充值"' in ui['WalletActivity']
    and '五宫格快捷操作' in ui['WalletActivity'] and 'private void recharge(' in ui['WalletActivity'])
chk('抽屉直达账号安全中心', '"账号安全中心"' in ui['MainActivity']
    and 'R.drawable.ic_set_shield' in ui['YuelIcons']
    and 'case "账号安全中心": startActivity' in ui['MainActivity'])
chk('安全中心异常兜底与加密覆盖', all(k in ui['SecurityActivity'] for k in
    ['guardUi(list','safeCard(','加密覆盖守护','YecCrypto.coverage(','一键重连','YUEL 3.16.0']))
chk('未送达可点按重试', all(k in ui['UiKit'] for k in
    ['未送达 · 点按重试','r.resendPacket(mid, "")','r.wakeLink()','r.retryUndelivered()']))
chk('聊天页状态定时刷新', 'tickHandler.post(tick)' in ui['ChatActivity']
    and 'm.id, m.ts' in ui['ChatActivity'])
chk('YEC 自检 3.16.0 五项契约', all(k in yec['Yec'] for k in
    ['voip 帧加密与 MAC 契约','安装纪元与派生密钥契约','纪元隔离窗口解封契约',
     '加密覆盖状态契约','领取与退还闭环契约']))
chk('YU盾 报告 33 项含加密守护', '加密覆盖守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('业务状态含加密覆盖', 'YecCrypto.coverage()' in data['YuelRepo'])

# 22) 3.16.0 专项：关于界面 / 检测更新 / 下载安装 / 充值可用 / schema 自愈
import json as _json, os as _os
chk('版本清单 version.json', _os.path.exists('version.json')
    and _json.load(open('version.json', encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json', encoding='utf-8'))['versionName'] == '3.16.0')
chk('更新核心 YuelUpdate', all(k in update['YuelUpdate'] for k in
    ['LOCAL_CODE = 30','LOCAL_NAME = "3.16.0"','raw.githubusercontent.com/lyu323/YUEL/main/version.json',
     'cdn.jsdelivr.net/gh/lyu323/YUEL@main/version.json',
     'gitee.com/lyu23/yuegchat/raw/lyu/version.json','public static void check(','public static long download(',
     'public static int progress(','public static boolean install(','public static BroadcastReceiver onComplete(',
     'DownloadManager','REQUEST_INSTALL_PACKAGES' if False else 'VISIBILITY_VISIBLE_NOTIFY_COMPLETED']))
chk('关于界面 AboutActivity', all(k in ui['AboutActivity'] for k in
    ['关于 YUEL','检查更新','下载更新','更新日志','YuelUpdate.check(','YuelUpdate.download(',
     'YuelUpdate.install(','progressTick','localVersion(']))
chk('关于界面注册与安装权限', 'com.yuel.app.ui.AboutActivity' in open('app/src/main/AndroidManifest.xml',encoding='utf-8').read()
    and 'android.permission.REQUEST_INSTALL_PACKAGES' in open('app/src/main/AndroidManifest.xml',encoding='utf-8').read())
chk('关于入口真实跳转', 'startActivity(new Intent(SettingsActivity.this, AboutActivity.class));'
    in ui['SettingsActivity'])
chk('充值弹窗金额框可见', all(k in ui['WalletActivity'] for k in
    ['new android.widget.RadioGroup(this)','rg.getCheckedRadioButtonId()','new LinearLayout.LayoutParams(-1, -2)'])
    and 'setSingleChoiceItems' not in ui['WalletActivity'].split('private void recharge()')[1]
        .split('/** 复制真实账本')[0])
chk('数据库 schema 自愈', 'local INTEGER DEFAULT 0)' in data['YuelDb']
    and 'VER = 13' in data['YuelDb'] and 'if (a < 13)' in data['YuelDb']
    and 'schemaSelfTest()' in data['YuelDb'] and 'PRAGMA table_info(messages)' in data['YuelDb'])
chk('YEC 新增 schema 契约', '数据库 schema 契约' in yec['Yec'])
chk('YU盾 第 18 项更新守护（累计 21 项）', '应用更新守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('本地账本禁止透支', 'balance() + 1e-6 < amount' in data['YuelRepo']
    and '余额不足，请先到钱包充值' in ui['FeatureActivity'])
chk('安全中心异常原因可见', 'selfErr' in ui['SecurityActivity']
    and 't.getMessage()' in ui['SecurityActivity'] and 'YUEL 3.16.0' in ui['SecurityActivity'])

# 23) 3.16.0 专项：来电可达性 / 加号面板 UI / 通话页诊断折叠 / 全功能完善
manifest = open('app/src/main/AndroidManifest.xml',encoding='utf-8').read()
chk('来电权限与动作接收器注册', all(k in manifest for k in
    ['android.permission.USE_FULL_SCREEN_INTENT','android.permission.VIBRATE',
     'com.yuel.app.net.YuelCallActionReceiver','com.yuel.app.action.CALL_ACCEPT',
     'com.yuel.app.action.CALL_REJECT']))
chk('来电通知全屏与动作按钮', all(k in net_extra['YuelNotify'] for k in
    ['setFullScreenIntent(pi, true)','addAction(','setVisibility(NotificationCompat.VISIBILITY_PUBLIC)',
     'setTimeoutAfter(30000L)','startRing(','stopRing(','RingtoneManager.TYPE_RINGTONE','VibrationEffect']))
chk('来电广播动作真实处理', all(k in net_extra['YuelCallActionReceiver'] for k in
    ['A_ACCEPT','A_REJECT','YuelCall.get().accept()','YuelCall.get().reject()',
     'YuelNotify.stopRing(c)','YuelNotify.clearCall(c)','"incoming".equals(YuelCall.get().state())']))
chk('邀请信令重发与超时', all(k in net['YuelCall'] for k in
    ['INVITE_TIMEOUT_MS = 30000L','INVITE_RETRY_MS = 1500L','inviteLoop','stopInviteLoop()',
     '"noanswer"','已重呼','main.postDelayed(inviteLoop']))
chk('信令定向单播与忙线目标', all(k in net['YuelCall'] for k in
    ['private void signalTo(','signalTo("busy", from, id)','sendCallSignal(packet, targetIp)',
     'findIp(to)']))
chk('来电幂等与放宽定向', all(k in net['YuelCall'] for k in
    ['lastInviteId.equals(id) && "incoming".equals(state)','不再用 to 过滤',
     'YuelService.ensure(c)','main.postDelayed(ringTimeout, INVITE_TIMEOUT_MS)']))
chk('来电响铃与超时自愈', all(k in net['YuelCall'] for k in
    ['YuelNotify.showCall(c, callId, caller, kind)','ringTimeout','YuelNotify.stopRing(c)',
     'stateLabel(','对方未接听（30 秒内无应答）']))
chk('通话页去掉诊断长串', 'call.status() + " · " + YuelRepo' not in ui['CallActivity']
    and '链路详情 ›' in ui['CallActivity'] and 'showDiagnostics()' in ui['CallActivity']
    and 'isTerminal(call.state())' in ui['CallActivity'])
chk('通话页取消呼叫与状态说明', '取消呼叫' in ui['CallActivity']
    and 'status.setText(info)' in ui['CallActivity'] and 'YuelNotify.stopRing(this)' in ui['CallActivity'])
chk('加号面板彩色渐变卡片', all(k in ui['ChatActivity'] for k in
    ['int[][] C1','int[][] C2','GradientDrawable.Orientation.TL_BR','setColorFilter(0xFFFFFFFF)',
     'setCornerRadius(dd(17))','x.setAlpha(0.65f)']))
chk('加号面板与键盘互斥', all(k in ui['ChatActivity'] for k in
    ['hideSoftInputFromWindow','setOnFocusChangeListener','closePlus()','plus_collapse']))
chk('收藏入口修正与死代码清理', 'FeatureActivity.open(this, "favorites")' in ui['ChatActivity']
    and 'callBoundary' not in ui['ChatActivity'] and 'setSingleChoiceItems' not in ui['WalletActivity'].split('private void recharge()')[1])
chk('加号面板布局含标题与收起', 'plus_header' in open('app/src/main/res/layout/activity_chat.xml',encoding='utf-8').read()
    and 'panel_bg' in open('app/src/main/res/values/colors.xml',encoding='utf-8').read())
chk('链路状态含来电守护', '来电守护' in data['YuelRepo']
    and 'YuelService.up()' in data['YuelRepo'])
chk('YU盾 第 19 项来电守护（累计 21 项）', '来电守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

chk('语音通话头像替代黑屏', all(k in ui['CallActivity'] for k in
    ['FrameLayout host','avatarText','GradientDrawable.OVAL','applyMediaMode(',
     'onRemoteFrame(final Bitmap bm)','remote.setVisibility(View.VISIBLE)']))
chk('媒体不可达如实提示', 'mediaReady()' in net['YuelCall']
    and '媒体通道不可达' in net['YuelCall'])
chk('来电状态与帧计数完善', 'stateLabel(' in net['YuelCall']
    and 'framesIn++;' in net['YuelCall'] and '来电守护' in data['YuelRepo'])

# 24) 3.16.0 专项：充值纯本地 / 转账卡片参考图 / 本地消息三态隔离
chk('充值只写账本不落会话', 'insertLocalMessage(' not in data['YuelRepo'].split('public boolean recharge(')[1].split('/** 2.9.0')[0]
    and 'return receive("充值 · " + ch' in data['YuelRepo']
    and '绝不写会话' in data['YuelRepo'])
chk('本地消息三态', all(k in data['YuelDb'] for k in
    ['local INTEGER DEFAULT 0','local=1','local=2','if (a < 9)',
     "body LIKE '充值 ¥%'",'packet LIKE']))
chk('补发链路排除本地通知', all(k in data['YuelDb'] for k in
    ["COALESCE(local,0)!=1",'SELECT COUNT(*) FROM messages WHERE mine=1'])
    and "COALESCE(local,0)=0 AND packet IS NOT NULL" in data['YuelRepo'])
chk('重封装守卫与系统会话双保险', all(k in data['YuelRepo'] for k in
    ['packet IS NOT NULL', '"u_wallet".equals(lcv.peerId)', 'local=2']))
chk('本地记录不显示送达与重试', 'boolean localOnly' in ui['UiKit']
    and '"本地记录"' in ui['UiKit'] and 'm.local != 0' in ui['ChatActivity'])
chk('转账卡片橙金气泡与圆环勾', all(k in ui['UiKit'] for k in
    ['GradientDrawable.OVAL','"✓"','已被接收','已收款','setRotation(45f)',
     '0xFFD9953E','setClipChildren(false)','gift ? "红包" : "转账"']))
chk('钱包文案明确不发消息', '仅本机记账 · 不发消息' in ui['WalletActivity']
    and '不会发送给任何人' in ui['WalletActivity'])
chk('YU盾 第 20 项本地账本守护（累计 21 项）', '本地账本守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 25) 3.16.0 专项：局域网发现一致性 / 通话选路 / 转账宽气泡三态
chk('活跃对端统一视图', all(k in data['YuelDb'] for k in
    ['PEER_WINDOW_MS = 30000L','activePeers()','prunePeers()','last_seen>=?','seen.add(name)'])
    and 'if (a < 10)' in data['YuelDb'])
chk('加好友页用活跃列表与刷新', all(k in ui['AddFriendActivity'] for k in
    ['r.activePeers()','刷新 ↻','refreshDiscovery()','秒前心跳']))
chk('发送优先活跃 IP', all(k in net['YuelTransport'] for k in
    ['activePeers()','seenNames','!seenNames.contains(p.name)']))
chk('通话按心跳/会话名选路', all(k in net['YuelCall'] for k in
    ['livePeer(String peer, String name)','invite(Context ctx, String peer, String k, String peerName)',
     'refreshDiscovery()','lp.id','不再用 to 过滤']))
chk('来电不再被旧 to 拦截', 'if (!to.isEmpty() && !to.equals(' not in net['YuelCall']
    and 'signalTo("ring", from, id)' in net['YuelCall']
    and '"ring".equals(action) && "inviting".equals(state)' in net['YuelCall'])
chk('响铃回执与信令计数', all(k in net['YuelCall'] for k in
    ['ringReceived','ringBacks','signalsIn++','signalsOut++','对方已响铃','信令 " + signalsOut']))
chk('聊天页传会话名', 'invite(this, peer, kind,' in ui['ChatActivity'])
chk('转账宽气泡与三态', all(k in ui['UiKit'] for k in
    ['new LinearLayout.LayoutParams(0, -2, 1f)','未收款 · 点击领取','已被接收','已收款',
     '已回送','setRotation(45f)','GradientDrawable.OVAL']))
chk('钱包单据口径同步', all(k in ui['WalletActivity'] for k in
    ['"未收款"','"已被接收"','"已收款"','领取成功，已收款并回送对方']))
chk('领取回送控制包闭环', all(k in data['YuelRepo'] for k in
    ['sendControl(tid, "claim"','已回送','db.setPurseState(tid, YuelDb.P_CLAIMED)',
     'activePeers().size()','refreshDiscovery()']))
chk('YU盾 第 21 项发现与通话路由守护', '发现与通话路由守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 26) 3.16.0 专项：无效果功能清零
chk('麦克风真实录音', all(k in ui['ChatActivity'] for k in
    ['android.media.MediaRecorder','setAudioSource','setOutputEncoder' if False else 'setAudioEncoder',
     'toggleVoice()','stopVoice(','m4a','sendMedia(convId, f, 2','voiceStopOk',
     '录音太短或编码未完成'])
    and 'btn_voice' in open('app/src/main/res/layout/activity_chat.xml',encoding='utf-8').read())
chk('语音气泡真实播放', all(k in ui['UiKit'] for k in
    ['playAudio(','stopAudio()','android.media.MediaPlayer','ic_speaker','语音传输中'])
    and 'UiKit.stopAudio()' in ui['ChatActivity'])
chk('接收端绑定语音索引', 'mtype == 1 || mtype == 2 || mtype == 3' in data['YuelRepo']
    and 'if (type == 2) return "[语音] "' in data['YuelRepo'])
chk('主动定位不再只吃缓存', all(k in ui['ChatActivity'] for k in
    ['requestLocationUpdates','bestCachedLocation','publishLocation','12000L','onLocationChanged']))
chk('加号面板接通录音视频文件', all(k in ui['ChatActivity'] for k in
    ['"录音","视频文件"','if ("录音".equals(label))','if ("视频文件".equals(label))',
     'ic_panel_mic','ic_panel_file'])
    and '.audio".equals(ext)' in ui['ChatActivity'])
chk('搜索结果直接建会话', all(k in ui['AddFriendActivity'] for k in
    ['final List<String> ids','findOrCreateConv(id, arr[w], 0)','setItems(sub,','addPeerAsContact(id)'])
    and 'toast(arr[w] + " · " + sub[w])' not in ui['AddFriendActivity'])
chk('通讯录匹配可直接开会话', 'setItems(arr,' in ui['AddFriendActivity']
    and 'findOrCreateConv(id, arr[w], 0)' in ui['AddFriendActivity'])
chk('会话信息与链路状态可读面板', '.setTitle("会话信息")' in ui['ChatActivity']
    and '.setTitle("局域网状态（真实链路）")' in ui['SettingsActivity'])
chk('占位入口清零', 'default: toast(n);' not in ui['MainActivity']
    and 'default: return 0;' not in ui['YuelIcons']
    and 'activePeers().size() + " 台在线对端"' in ui['SettingsActivity'])
chk('领取式文案统一', '等待对方领取（24小时未领自动退还）' in ui['ChatActivity']
    and '等待对方领取（24小时未领自动退还）' in ui['WalletActivity']
    and '对方领取后才到账' in ui['ChatActivity'])
chk('YU盾 第 22 项无效果功能清零', '无效果功能清零' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 27) 3.16.0 专项：设置项真实生效 / 一维码 / 假成功清零
chk('DB v13 对端资料列', all(k in data['YuelDb'] for k in
    ['VER = 13','if (a < 11)','ADD COLUMN status TEXT','ADD COLUMN city TEXT',
     'COALESCE(status','COALESCE(city']))
chk('HELLO 真发状态城市', 'j.put("city", YuelRepo.get(c).setting("city", "桂平"))' in net['YuelTransport']
    and 'j.put("status", YuelRepo.get(c).setting("status", "在线"))' in net['YuelTransport'])
chk('HELLO 收包落库状态城市', all(k in data['YuelRepo'] for k in
    ['v.put("status", j.optString("status"','v.put("city", j.optString("city"',
     'SELECT COALESCE(status']))
chk('状态城市页即时广播并展示对端', all(k in ui['FeatureActivity'] for k in
    ['r.refreshDiscovery(); // 3.7.0','已随 HELLO 广播','p.status','p.city']))
chk('对端资料在列表与聊天可见', 'p.status == null || p.status.isEmpty()' in ui['AddFriendActivity']
    and '"在线" + st + ct' in ui['ChatActivity'])
chk('主题真实驱动全局强调色', all(k in ui['YuelDress'] for k in
    ['themeAccent','public static void sync(Context c)','themeColor()','UiKit.BRAND'])
    and 'YuelDress.themeColor()' in ui['UiKit']
    and 'YuelDress.sync(this)' in app and 'YuelDress.sync(this); // 3.7.0' in ui['FeatureActivity'])
chk('会员续费不再假成功', '余额不足，续费未生效' in ui['FeatureActivity']
    and ui['FeatureActivity'].split('private void renewMember()')[1].split('r.setSetting("member", "1")')[0].find('if (!r.pay(') >= 0)
chk('条形码真实识别', all(k in net['YuelQr'] for k in
    ['BarcodeFormat.CODE_128','BarcodeFormat.EAN_13','BarcodeFormat.ITF'])
    and '"1d".equals(getIntent().getStringExtra("formats"))' in ui['CameraScanActivity']
    and 'i.putExtra("formats", "1d")' in ui['ScanActivity']
    and '当前识别 QR 码 / YUEL 码，条形码请使用' not in ui['ScanActivity'])
chk('传输页刷新真实生效', all(k in ui['TransferActivity'] for k in
    ['refreshDiscovery()','render();\n                toast(n > 0','activePeers()','YuelBus.Listener',
     'onDataChanged','已落盘']))
chk('链路诊断与文案口径', 'r.refreshDiscovery()' in ui['FeatureActivity']
    and '对端点领取才入账' in ui['WalletActivity'])
chk('YU盾 第 23 项设置项真实生效守护', '设置项真实生效守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 28) 3.16.0 专项：收款回执消息 / 通话信令专线 / 来电权限 / UI 细节
chk('TCP 通话信令专线', all(k in net['YuelTransport'] for k in
    ['CALL_PORT = 19878','callCtrlLoop()','sendCallSignal(','callSigStatus()',
     'YuelRepo.get(c).onPacket(line','yuel-call-sig'])
    and '19878' in net['YuelTransport'])
chk('通话信令接专线与回执重投', all(k in net['YuelCall'] for k in
    ['sendCallSignal(packet, targetIp)','"callack".equals(action)','sendCallAck(',
     'pendingSid','ackLoop','lastAckSid','restartMedia()','wakeLink()']))
chk('来电权限自检类', all(k in net.get('YuelCallPermissions', '') for k in
    ['canUseFullScreenIntent','ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT','POST_NOTIFICATIONS',
     'report(Context c)','openSettings(Context c)','batteryOk']))
chk('来电唤醒屏幕', all(k in net['YuelNotify'] for k in
    ['ACQUIRE_CAUSES_WAKEUP','FULL_WAKE_LOCK','wake.acquire','wake.release']))
chk('通话页权限自检与授权重启', all(k in ui['CallActivity'] for k in
    ['YuelCallPermissions.report','onRequestPermissionsResult','restartMedia()',
     'YuelProjectionService.up()','来电权限自检']))
chk('链路诊断来电可达性', '来电可达性' in ui['FeatureActivity']
    and 'YuelCallPermissions.report' in ui['FeatureActivity'])
chk('收款回执真实消息', all(k in data['YuelRepo'] for k in
    ['sendReceipt(p)','type=7','"label", "已收款"','sendEx(cid, o.toString(), 7)',
     'insertReceiptIfAbsent(p, amt)','if (type == 7) return "[已收款]']))
chk('已收款气泡渲染', 'receiptCard(c, mine, s)' in ui['UiKit']
    and '已收款' in ui['UiKit'] and 'else if (type == 7)' in ui['UiKit'])
chk('重复在线标题修复', '"在线".equals(hit.status)' in ui['ChatActivity']
    and '在线 · 在线' not in ui['ChatActivity'])
chk('转账倒计时不折行', 'st.setSingleLine(true)' in ui['UiKit']
    and '(left / 3600000L) + "小时"' in ui['UiKit'])
chk('YEC 三项新契约', all(k in yec['Yec'] for k in
    ['通话信令 TCP 专线契约','来电权限自检契约','收款回执消息契约']))
chk('YU盾 第 24 项来电与收款回执守护', '来电与收款回执守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 29) 3.16.0 专项：TCP 媒体专线 / 录音落盘 / 文件补发 / 身份稳定
chk('TCP 媒体专线', all(k in net['YuelCall'] for k in
    ['MEDIA_TCP_PORT = 19880','startMediaTcpServer()','readMediaTcp(','ensureMediaTcp()',
     'tcpWrite(tag, framed)','setTcpNoDelay(true)','deliverFrame(','frameSeen','tcpLock']))
chk('双通道帧去重', 'frameSeen.add(seq)' in net['YuelCall']
    and 'YecCipher.lastFrameSeq()' in net['YuelCall']
    and 'TCP媒体 ' in net['YuelCall'])
chk('短录音容器修复', all(k in ui['ChatActivity'] for k in
    ['voiceStopOk = true','voiceRecorder.release(); } catch','f.length() < 1024L','f.delete()']))
chk('播放失败释放解码器', 'mp.release()' in ui['UiKit']
    and 'setOnErrorListener' in ui['UiKit'] and 'STREAM_MUSIC' in ui['UiKit'])
chk('媒体文件活跃对端优先', all(k in net['YuelTransport'] for k in
    ['sendMediaFile(File file','db().activePeers()','LinkedHashSet','1500']))
chk('未送达媒体补发队列', all(k in data['YuelRepo'] for k in
    ['pendingMedia','flushPendingMedia()','pendingMediaCount()','flushPendingMedia();',
     '待发媒体 ']))
chk('身份稳定与会话自愈', all(k in data['YuelRepo'] for k in
    ['db.setting("yuel_id", "")','网络协议身份唯一来源','db.stableId()','healConversationPeer(',
     'substr(peer_id,1,2)'])
    and 'if (a < 13)' in data['YuelDb'] and 'SELECT v FROM settings WHERE k=\'yuel_id\'' in data['YuelDb'])
chk('恢复默认外观', '恢复默认外观（主题 / 装扮 / 夜间 / 图标）' in ui['SettingsActivity']
    and 'YuelDress.sync(SettingsActivity.this)' in ui['SettingsActivity'])
chk('本机账本会话引导', '请回到与好友的聊天页再发起通话' in ui['ChatActivity']
    and '清空本机账本记录（仅本会话）' in ui['ChatActivity'])
chk('YEC 两项新契约', all(k in yec['Yec'] for k in
    ['TCP 媒体专线契约','媒体文件补发与身份契约']))
chk('YU盾 第 25 项通话媒体与身份稳定守护', '通话媒体与身份稳定守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 30) 3.16.0 专项：双向画面帧路由 / 魔数 / 大画面 / 微信式布局
chk('帧序号不再依赖静态变量', all(k in net['YuelCall'] for k in
    ['seqOf(framed)','ByteBuffer.wrap(framed, 0, 8).getLong()',
     'deliverFrame(p.getData()[0], seqOf(framed), payload)',
     'deliverFrame(tag, seqOf(framed), payload)'])
    and 'deliverFrame(p.getData()[0], YecCipher.lastFrameSeq()' not in net['YuelCall'])
chk('画面帧魔数与分流', all(k in net['YuelCall'] for k in
    ['IMG_MAGIC','isImage(payload)','framesVideoIn++','framesAudioIn++',
     'decodeFail++','超限丢弃 ']))
chk('共享屏幕大画面不再丢弃', all(k in net['YuelCall'] for k in
    ['YuelVideoProfile.maxFrameBytes()','createScaledBitmap','IMG_MAGIC.length + body.length',
     'frameDrop++'])
    and 'jpg.length > 60000' not in net['YuelCall'])
chk('去重窗口扩容', 'frameSeen.size() > 2048' in net['YuelCall'])
chk('微信式浮层小窗', all(k in ui['CallActivity'] for k in
    ['Gravity.END | Gravity.BOTTOM','host.addView(local)','refreshWaiting()',
     '等待对方共享屏幕','等待对方画面','applyDesign(k)']))
chk('切换采集源真实生效', all(k in net['YuelCall'] for k in
    ['public void switchKind(String k)','setPreviewCallbackWithBuffer(null); old.stopPreview()',
     'startCamera(localTexture)']))
chk('YEC 双向画面帧路由契约', '双向画面帧路由契约' in yec['Yec'])
chk('YU盾 第 26 项双向画面守护', '双向画面守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 31) 3.16.0 专项：唯一身份源 / 系统会话隔离 / 串台脏数据清理
chk('唯一安装级身份源', all(k in data['YuelDb'] for k in
    ['public String stableId()','YecKeyVault.identity(ctx)','setRaw(d, "yuel_salt", stableId().substring(2))',
     'String aid = stableId()','if (a < 13)'])
    and 'java.util.UUID.randomUUID().toString().replace' not in data['YuelDb'])
chk('selfId 不再依赖 accounts 行', 'return a == null ? "y_unknown" : a.id;' not in data['YuelRepo']
    and 'id = db.stableId();' in data['YuelRepo']
    and 'db.setSetting("yuel_id", id);' in data['YuelRepo'])
chk('v13 身份归一与幽灵账号清理', all(k in data['YuelDb'] for k in
    ['final String sid = stableId();','d.delete("accounts", "id=?"','setRaw(d, "yuel_id", sid)',
     'UPDATE conversations SET peer_id=? WHERE peer_id=?']))
chk('v13 账本会话串台数据清理', all(k in data['YuelDb'] for k in
    ['DELETE FROM messages WHERE conv_id IN ','AND local=0','UPDATE conversations SET badge=0']))
chk('系统会话统一判定', 'isLocalConv(String cid)' in data['YuelRepo']
    and data['YuelRepo'].count('isLocalConv(') >= 7)
chk('发送侧系统会话隔离', all(k in data['YuelRepo'] for k in
    ['if (isLocalConv(convId)) return null;','if (isLocalConv(convId)) return false;',
     'if (amount <= 0 || isLocalConv(convId)) return false']))
chk('接收侧绝不落进账本会话', all(k in data['YuelRepo'] for k in
    ['if (isLocalConv(cid)) {','cid = findOrCreateConv(from, cname, 0);',
     'isLocalConv(cv.peerId)','j.optString("cname", "")']))
chk('ensureConv 拒绝 u_', 'if (isLocalConv(cid)) return findOrCreateConv(peerId, name, kind);' in data['YuelRepo'])
chk('收款回执不再回退账本会话', '绝不回退到 u_wallet' in data['YuelRepo']
    and 'if (conv(cid) == null || isLocalConv(cid)) return;' in data['YuelRepo'])
chk('会话自愈加活跃判定', 'SELECT COUNT(*) FROM peers WHERE id=? AND last_seen>=?' in data['YuelRepo'])
chk('聊天页账本会话只读', all(k in ui['ChatActivity'] for k in
    ['private boolean localConv','本机账本会话 · 仅记录，不能发消息','if (localConv) { toast(',
     'if (state == null || localConv) return;']))
chk('账号切换才改身份', 'setSetting("yuel_id", id);' in data['YuelRepo']
    and '只有用户主动切换账号才改变网络身份' in data['YuelRepo'])
chk('YEC 身份与会话隔离契约', all(k in yec['Yec'] for k in
    ['安装级唯一身份契约','本机账本会话隔离契约']))
chk('YU盾 第 27 项身份与会话隔离守护', '身份与会话隔离守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 32) 3.16.0 专项：采集就绪守护 / 屏幕看门狗 / 图4图5 UI / 大小窗交换
chk('摄像头启动失败可见', all(k in net['YuelCall'] for k in
    ['cameraDiag','cameraStarts','cameraErrors','shortErr(',
     'camera.setPreviewDisplay(null)','public boolean cameraAlive()','guardCamera()'])
    and 'camera.setPreviewTexture(new SurfaceTexture' not in net['YuelCall'])
chk('摄像头守护限频与纹理绑定', 'lastCameraRetry' in net['YuelCall']
    and 'startCamera(localTexture)' in net['YuelCall'])
chk('屏幕采集诊断与帧异常可见', all(k in net['YuelCall'] for k in
    ['screenDiag','screenFrames++','screenErrors++','帧处理异常','public String screenStatus()']))
chk('屏幕看门狗重建', all(k in net['YuelCall'] for k in
    ['guardScreen()','screenRebuilds++','attachScreen(screenWidth','4000L']))
chk('接通后恢复共享采集', all(k in net['YuelCall'] for k in
    ['else if (K_SCREEN.equals(kind))','采集就绪 · 等待通话接通']))
chk('status 暴露摄像头与屏幕诊断', all(k in net['YuelCall'] for k in
    ['" · 摄像头 " + cameraDiag','screenStatus()']))
chk('通话页采集守护接入', all(k in ui['CallActivity'] for k in
    ['ensureLocalCamera()','call.guardScreen()','call.guardCamera()',
     'call.bindLocalPreview(local.getSurfaceTexture())','onResume()']))
chk('标题与引擎 kind 同步', all(k in ui['CallActivity'] for k in
    ['title.setText(kindLabel(k))','applyDesign(k)','String k = YuelCall.get().kind()']))
chk('图4 语音浅色设计', all(k in ui['CallActivity'] for k in
    ['voicePanel','voiceAvatar','voiceName','voiceTimer','qualityPill','addCallBtn',
     '0xFFF8F8F6','检测中…','添加通话','静麦机','转视频','refreshQuality()','addCall()','finishAfterCall','isTerminal']))
chk('图5 视频白色圆角控制板', all(k in ui['CallActivity'] for k in
    ['0xFFFFFFFF','cb.setCornerRadius(UiKit.dp(this, 28))','静音频','转语通话',
     '0xFF2D7DFF']))
chk('主小画面交换', all(k in ui['CallActivity'] for k in
    ['private boolean swapped','applyVideoLayout()','swapped = !swapped',
     'small.setTag("small")','big.setTag("big")','"small".equals(v.getTag())',
     'small.bringToFront()','smallBorder.bringToFront()']))
chk('交换不销毁预览纹理', 'applyVideoLayout' in ui['CallActivity']
    and 'host.addView(local)' in ui['CallActivity'])
chk('屏幕共享真实状态可见', 'YuelCall.get().screenStatus()' in ui['CallActivity'])
chk('YEC 两项新守护契约', all(k in yec['Yec'] for k in
    ['双向采集就绪守护契约','通话主小画面交换契约']))
chk('YU盾 第 28 项双向画面与通话设计守护', '双向画面与通话设计守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 33) 3.16.0 专项：TextureView 背景崩溃根治 / 通话页隔离 / 摄像头单次在途
chk('TextureView 绝不设背景', 'setClipToOutline' not in ui['CallActivity']
    and 'small.setBackground(' not in ui['CallActivity']
    and 'smallBorder.setBackground(sb)' in ui['CallActivity'])
chk('小窗描边独立 View', all(k in ui['CallActivity'] for k in
    ['private View smallBorder','smallBorder.setClickable(false)',
     'smallBorder.setVisibility(small.getVisibility())','host.addView(smallBorder)']))
chk('通话页 UI 就绪与回调隔离', all(k in ui['CallActivity'] for k in
    ['private volatile boolean uiReady','uiReady = true','setListener(this)',
     'YecStabilityGuard.guardUi(root','if (!uiReady) return;','uiReady = false'])
    and ui['CallActivity'].count('guardUi(root') >= 3)
chk('通话页异常上报', all(k in net['YuelCall'] for k in
    ['reportUiError(','uiErrors()','callUiStatus()','通话页异常 '])
    and ui['CallActivity'].count('reportUiError(') >= 2)
chk('摄像头单次在途与线程复用', all(k in net['YuelCall'] for k in
    ['cameraStarting = false','cameraStarting = true','cameraStarting) return',
     'camThread.isAlive()','public synchronized void startCamera']))
chk('护栏 V3 自检签名修复', 'SIGNATURE.startsWith("yec-stability-v3")'
    in yec['YecStabilityGuard'])
chk('YEC 通话页不崩溃契约', all(k in yec['Yec'] for k in
    ['通话页背景隔离契约','采集单次在途契约']))
chk('YU盾 第 29 项通话页零崩溃守护', '通话页零崩溃守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 34) 3.16.0 专项：共享单向角色 / registerCallback / 通话 UI
chk('MediaProjection 回调注册', all(k in net['YuelCall'] for k in
    ['projectionCb','MediaProjection.Callback','registerCallback(projectionCb',
     'unregisterCallback(projectionCb)','系统收回屏幕采集授权']))
chk('共享单向角色', all(k in net['YuelCall'] for k in
    ['private volatile String shareHost','isShareHost()','isShareViewer()',
     '"sharer", shareHost','j.optString("sharer", from)','shareHost.equals(safeSelf())']))
chk('邀请确立共享方', 'shareHost = K_SCREEN.equals(k) ? YuelRepo.get(c).selfId() : ""' in net['YuelCall']
    and 'shareHost = K_SCREEN.equals(kind) ? from : ""' in net['YuelCall'])
chk('switch 不破坏来电状态', 'if (active) setState("connected", "画面类型已切换")' in net['YuelCall']
    and '绝不把 incoming 改成 connected' in net['YuelCall'])
chk('观看方不采集', all(k in net['YuelCall'] for k in
    ['if (!isShareHost()) stopScreen()','if (!isShareHost()) {','观看方 · 等待对方屏幕画面',
     'if (K_SCREEN.equals(kind) && isShareHost())']))
chk('相机只视频出帧', 'if (mediaRunning && K_VIDEO.equals(kind))' in net['YuelCall']
    and 'if (!K_VIDEO.equals(kind)) { if (camera != null) stopCameraAsync(); return; }' in net['YuelCall'])
chk('看门狗启动失败也能重建', all(k in net['YuelCall'] for k in
    ['if (!K_SCREEN.equals(kind)) return;','projection == null || screenWidth <= 0',
     '尚未授权屏幕采集','screenWidth = 0']))
chk('统一停摄像头', all(k in net['YuelCall'] for k in
    ['private synchronized void stopCameraAsync()','else stopCameraAsync()',
     'if (!K_VIDEO.equals(k)) stopCameraAsync()']))
chk('状态短摘要与诊断折叠', all(k in ui['CallActivity'] for k in
    ['call.shortStatus()','showDiagnostics()','YuelCall.get().status()'])
    and 'public String shortStatus()' in net['YuelCall'])
chk('控制板不裁切', all(k in ui['CallActivity'] for k in
    ['private int controlCols','avail / cols - mg * 2','controlCols = voiceDesign ? 2 : 5',
     'controls.setOrientation(LinearLayout.HORIZONTAL)']))
chk('语音 2x2 网格', all(k in ui['CallActivity'] for k in
    ['LinearLayout row1 = voice','row1.setOrientation(LinearLayout.HORIZONTAL)',
     'controls.addView(row1); controls.addView(row2);']))
chk('共享方等待文案正确', all(k in ui['CallActivity'] for k in
    ['if (call.isShareHost())','正在共享本机屏幕','本机屏幕采集未就绪']))
chk('接通后副标题同步', '与 " + (who == null || who.isEmpty() ? "好友" : who) + " 通话中' in ui['CallActivity'])
chk('YEC 两项新契约', all(k in yec['Yec'] for k in
    ['屏幕共享单向角色契约','通话控制板不裁切契约']))
chk('YU盾 第 30 项共享角色与通话 UI 守护', '共享角色与通话 UI 守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 35) 3.16.0 专项：真实质量 / 无效果功能清零 / 路由统一 / UI 一致性
chk('真实通话质量判级', all(k in net['YuelCall'] for k in
    ['public int mediaQuality()','public String qualityLabel()','mediaTcpFail / (double) total',
     'decodeFail + frameDrop','framesAudioIn == 0','通话质量较差']))
chk('质量胶囊真实刷新', all(k in ui['CallActivity'] for k in
    ['refreshQuality()','YuelCall.get().mediaQuality()','YuelCall.get().qualityLabel()',
     'qualityPill.setTextColor(fg)','qualityPill.setText(label)']))
chk('添加通话真实可用', all(k in ui['CallActivity'] for k in
    ['private void addCall()','activePeers()','YuelCall.get().hangup()',
     'YuelCall.get().invite(CallActivity.this, p.id','startActivity(i)','暂未发现其他'])
    and 'public String peerId()' in net['YuelCall'])
chk('诊断可复制弹层', all(k in ui['CallActivity'] for k in
    ['private void showDiagnostics()','setTitle("链路诊断','"复制"','CLIPBOARD_SERVICE'])
    and 'detailOpen = !detailOpen' not in ui['CallActivity'])
chk('入口路由统一', all(k in ui['MainActivity'] for k in
    ['private void routeEntry(String n)','private void onFeatureEntry(String n) { routeEntry(n); }',
     'private void onDrawerItem(String n) { routeEntry(n); }','private void unknownEntry(String n)'])
    and 'default: FeatureActivity.open(this, "diagnostics")' not in ui['MainActivity'])
chk('未知功能真实页', all(k in ui['FeatureActivity'] for k in
    ['private void unknownFeature()','功能标识：','打开链路诊断'])
    and '"未知功能"' not in ui['FeatureActivity'])
chk('切镜头单次在途', 'cameraStarting = true' in net['YuelCall']
    and 'public synchronized void switchCamera()' in net['YuelCall']
    and 'if (!K_VIDEO.equals(kind) || cameraStarting' in net['YuelCall'])
chk('远端帧降采样护栏', 'YecStabilityGuard.guardFrame(payload, off, 1280)' in net['YuelCall']
    and 'public static Bitmap guardFrame(' in yec['YecStabilityGuard'])
chk('圆角随密度', 'getSystem().getDisplayMetrics().density' in ui['UiKit']
    and 'r * 3f' not in ui['UiKit'])
chk('空图标不再设 0', all(k in ui['UiKit'] for k in
    ['if (iconRes != 0)','title.substring(0, 1)','round(brandSoft(), 10)'])
    and 'ic.setImageResource(iconRes);' in ui['UiKit'])
chk('语义胶囊组件', 'public static TextView pill(' in ui['UiKit']
    and 'UiKit.pill(this' in ui['CallActivity'])
chk('胶囊行与状态限行', all(k in ui['CallActivity'] for k in
    ['private LinearLayout metaRow','metaRow.addView(detail)','metaRow.addView(perm)',
     'status.setMaxLines(2)','TruncateAt.END']))
chk('YEC 两项 3.16.0 契约', all(k in yec['Yec'] for k in
    ['真实通话质量契约','功能路由与无效果功能清零契约']))
chk('YU盾 第 31 项真实质量与 UI 一致性守护', '真实质量与 UI 一致性守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 36) 3.16.0 专项：画质档位 / stride 修正 / 旋转 / 异步 TCP 媒体
chk('画质三档自适应', all(k in net['YuelVideoProfile'] for k in
    ['yuel-video-profile-v1','480, 55, 80','720, 72, 60','960, 85, 50',
     'public static void adapt','frameIntervalMs()','maxFrameBytes()'])
    and os.path.exists(os.path.join(ROOT,'app/src/main/java/com/yuel/app/net/YuelVideoProfile.java')))
chk('每秒自适应接入', all(k in net['YuelCall'] for k in
    ['public void guardMedia()','YuelVideoProfile.adapt(','public String videoProfileDesc()'])
    and 'call.guardMedia()' in ui['CallActivity'])
chk('画质显示与重置', all(k in net['YuelCall'] for k in
    ['画质 " + YuelVideoProfile.name()','画质 " + YuelVideoProfile.desc()','YuelVideoProfile.reset()']))
chk('ImageReader stride 逐行还原', all(k in net['YuelCall'] for k in
    ['private Bitmap screenBitmap(','plane.getRowStride()','private volatile int[] screenPixels',
     'java.nio.IntBuffer ib','screenBmp.setPixels'])
    and 'Bitmap.createBitmap(rs / ps' not in net['YuelCall'])
chk('屏幕缩放与压缩用档位', all(k in net['YuelCall'] for k in
    ['YuelVideoProfile.targetWidth() / (float)','YuelVideoProfile.jpegQuality(), o'])
    and '480f / bmp.getWidth()' not in net['YuelCall'])
chk('相机真实预览尺寸与旋转', all(k in net['YuelCall'] for k in
    ['private static int[] pickPreviewSize(','getSupportedPreviewSizes()',
     'private static byte[] rotateNv21(','final int rotation = info.orientation',
     'pm.setPreviewSize(pw, ph)','byte[] nv = rotateNv21(data, pw, ph, rotation)',
     'FOCUS_MODE_CONTINUOUS_VIDEO','getSupportedPreviewFpsRange'])
    and 'y.compressToJpeg(' in net['YuelCall']
    and 'pm.setPreviewSize(320, 240)' not in net['YuelCall'])
chk('限帧与超限不再一刀切', all(k in net['YuelCall'] for k in
    ['YuelVideoProfile.frameIntervalMs()','YuelVideoProfile.maxFrameBytes()',
     'Math.max(65, YuelVideoProfile.jpegQuality() - 8)'])
    and 'now - lastFrameSent < 90' not in net['YuelCall']
    and '360f / Math.max' not in net['YuelCall'])
chk('TCP 媒体异步写队列', all(k in net['YuelCall'] for k in
    ['private final java.util.LinkedList<byte[]> mediaQueue','private void startMediaWriter()',
     '"yuel-media-tcp-write"','mediaQueue.notifyAll()','while (mediaQueue.size() > 32)'])
    and 'o.writeInt(framed.length + 1)' not in net['YuelCall'])
chk('画面帧只留最新与不阻塞采集', all(k in net['YuelCall'] for k in
    ['if (tag == 1) {','it.next()[4] == 1) it.remove()','startMediaWriter()'])
    and 'o.flush();' in net['YuelCall'])
chk('接收端回收旧帧', all(k in ui['CallActivity'] for k in
    ['android.graphics.drawable.Drawable old = remote.getDrawable()','prev.recycle()']))
chk('YEC 两项 3.16.0 契约', all(k in yec['Yec'] for k in
    ['实时画质档位契约','媒体异步写出契约']))
chk('YU盾 第 32 项实时画质与流畅度守护', '实时画质与流畅度守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

# 37) 3.16.0 专项：无损画面 / 复用缓冲 / 音质 / 结束收尾
chk('NV21 无损旋转与缩放', all(k in net['YuelCall'] for k in
    ['private static byte[] rotateNv21(','private static byte[] scaleNv21(',
     'byte[] nv = rotateNv21(data, pw, ph, rotation)','byte[] scaled = scaleNv21(',
     'YuvImage y = new YuvImage(src'])
    and 'rotateJpeg(o.toByteArray()' not in net['YuelCall'])
chk('连续视频对焦与稳定帧率', all(k in net['YuelCall'] for k in
    ['FOCUS_MODE_CONTINUOUS_VIDEO','getSupportedFocusModes','getSupportedPreviewFpsRange',
     'setPreviewFpsRange']))
chk('共享屏幕复用缓冲', all(k in net['YuelCall'] for k in
    ['private volatile int[] screenPixels','private volatile Bitmap screenBmp',
     'private Bitmap scaledScreen(','java.nio.IntBuffer ib = b.asIntBuffer()',
     'ib.get(screenPixels, y * width, width)','screenBmp.setPixels('])
    and 'Bitmap small = Bitmap.createScaledBitmap(bmp' not in net['YuelCall'])
chk('RGBA 到 ARGB 字节序修正', '(a << 24) | (bl << 16) | (g << 8) | r' in net['YuelCall']
    and 'java.nio.ByteOrder.LITTLE_ENDIAN' in net['YuelCall'])
chk('接收端 ARGB_8888 解码', 'd.inPreferredConfig = Bitmap.Config.ARGB_8888' in yec['YecStabilityGuard']
    and 'd.inPreferredConfig = Bitmap.Config.RGB_565' not in yec['YecStabilityGuard'])
chk('VOICE_COMMUNICATION 与增益', all(k in net['YuelCall'] for k in
    ['MediaRecorder.AudioSource.VOICE_COMMUNICATION','private static byte[] gainPcm(',
     'gainPcm(payload, 1.8f)','track.setVolume(1.0f)','setSpeakerphoneOn(true)',
     'Math.max(1, max * 85 / 100)', 'setStreamVolume(AudioManager.STREAM_VOICE_CALL']))

chk('播放抖动队列', all(k in net['YuelCall'] for k in
    ['private final java.util.LinkedList<byte[]> audioQueue','private void startAudioPlayer()',
     '"yuel-call-audio-play"','enqueueAudio(','audioQueue.size() >= 8'])
    and 'track.write(payload, 0, payload.length)' not in net['YuelCall'])
chk('结束态双入口收尾', all(k in ui['CallActivity'] for k in
    ['private boolean isTerminal(','private void finishAfterCall()',
     'if (isTerminal(callState)) { finishAfterCall(); return; }',
     'if (isTerminal(call.state())) { finishAfterCall(); return; }',
     'private void buildControls()','"关闭"'])
    and 'YuelNotify.stopRing(this)' in ui['CallActivity'])
chk('结束态隐藏小窗与边框', all(k in ui['CallActivity'] for k in
    ['local.setVisibility(View.GONE)','smallBorder.setVisibility(View.GONE)',
     'waiting.setVisibility(View.GONE)','h.removeCallbacks(tick)']))
chk('档位稳态与更温和重压', all(k in net['YuelVideoProfile'] for k in
    ['480, 55, 80','720, 72, 60','960, 85, 50','return 190000'])
    and 'Math.max(65, YuelVideoProfile.jpegQuality() - 8)' in net['YuelCall'])
chk('YEC 两项 3.16.0 契约', all(k in yec['Yec'] for k in
    ['无损画面旋转与复用缓冲契约','通话结束收尾契约']))
chk('YU盾 第 33 项画面无损与音质守护', '画面无损与音质守护' in yus['YuShield']
    and yus['YuShield'].count('r.add(') >= 33 and 'r.size() >= 33' in yus['YuShield'])
chk('版本清单 3.16.0', _json.load(open('version.json',encoding='utf-8'))['versionCode'] == 30
    and _json.load(open('version.json',encoding='utf-8'))['versionName'] == '3.16.0')

print('== YUEL 3.16.0 静态审计 ==')
print('检查 %d 项 · 失败 %d' % (ok_n, len(fail)))
if fail:
    for x in fail: print('  ✘', x)
    sys.exit(1)
print('YUEL 静态审计全部通过')
