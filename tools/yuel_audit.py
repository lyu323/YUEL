#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""YUEL 1.0.0 静态审计：文件齐备、两个核心系统、UI 还原、CI 契约。"""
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
        'YecMetrics','YecStabilityGuard','YecLifecycleContract','YecRuntime']}
yus = {n: java('core/yus/' + n + '.java') for n in
       ['YuShield','YuShieldPolicy','YuShieldReport','YuShieldBoundary']}
ui = {n: java('ui/' + n + '.java') for n in
      ['MainActivity','ChatActivity','SecurityActivity','SettingsActivity','UiKit','YuelData']}
app = java('core/YuelApp.java')
man = rd('app/src/main/AndroidManifest.xml')
bg = rd('app/build.gradle')
ci = rd('.github/workflows/build.yml')

# 1) 项目骨架
for f in ['build.gradle','settings.gradle','gradle.properties','README.md','LICENSE-NOTICE.md',
          'app/build.gradle','app/proguard-rules.pro','tools/yuel_audit.py']:
    chk('骨架 '+f, os.path.exists(os.path.join(ROOT,f)))
chk('仓库名 YUEL', "rootProject.name = \"YUEL\"" in rd('settings.gradle'))
chk('应用名 YUEL', '<string name="app_name">YUEL</string>' in res('values/strings.xml'))
chk('applicationId com.yuel.app', "applicationId 'com.yuel.app'" in bg)
chk('版本 1.0.0', "versionName '1.0.0'" in bg and 'versionCode 1' in bg)
chk('compileSdk 34', 'compileSdk 34' in bg)
chk('UI 依赖 material', "'com.google.android.material:material:1.11.0'" in bg)
chk('无旧项目残留', 'yuegchat' not in bg.lower() and 'yuegchat' not in man.lower())
chk('无 Rust/后端依赖（只要两个系统）', not os.path.exists(os.path.join(ROOT,'rust'))
    and not os.path.exists(os.path.join(ROOT,'backend')))
def has_files(d):
    if not os.path.isdir(d): return False
    return any(len(fns) > 0 for _, _, fns in os.walk(d))
chk('无前序项目残留源码', not has_files(os.path.join(JAVA,'yec'))
    and not has_files(os.path.join(JAVA,'yushield'))
    and not os.path.exists(os.path.join(JAVA,'ui','DemoData.java'))
    and not os.path.exists(os.path.join(JAVA,'ui','Pages.java')))
chk('无前序项目残留资源', not has_files(os.path.join(RES,'drawable-nodpi'))
    and not os.path.exists(os.path.join(ROOT,'app','src','main','ic_launcher-playstore.png')))

# 2) YEC/1
chk('YEC 签名', 'YEC/1.0.0' in yec['Yec'])
chk('YEC 域 11 路', 'DOMAINS.length == 11' in yec['Yec'] and '"share"' in yec['Yec'])
chk('YEC 自检聚合', 'Result selfTest' in yec['Yec'] and 'kat()' in yec['Yec'])
chk('AES-256-GCM', 'AES/GCM/NoPadding' in yec['YecCipher'])
chk('HKDF-SHA256', 'HmacSHA256' in yec['YecCipher'] and 'hkdf(' in yec['YecCipher'])
chk('域分离 AAD', 'updateAAD' in yec['YecCipher'] and 'canonical' in yec['YecCipher'])
chk('nonce 12B / tag 128', 'NONCE_LEN = 12' in yec['YecCipher'] and 'TAG_BITS = 128' in yec['YecCipher'])
chk('KAT 固定向量', 'cipherKat()' in yec['YecCipher'] and 'kat()' in yec['YecCipher'])
chk('防重放 64 位', 'delta >= 64' in yec['YecReplayWindow'] and 'bitmap' in yec['YecReplayWindow'])
chk('Keystore 锚', 'AndroidKeyStore' in yec['YecKeyVault'] and 'KeyGenParameterSpec' in yec['YecKeyVault'])
chk('内容密钥封装', 'K_WRAPPED' in yec['YecKeyVault'] and 'contentKey(' in yec['YecKeyVault'])
chk('加密门面计数', 'sealed++' in yec['YecCrypto'] and 'rejected++' in yec['YecCrypto'])
chk('加解密闭环', 'loopback(' in yec['YecCrypto'])
chk('分块完整性', 'CHUNK = 4096' in yec['YecIntegrity'] and 'fail-closed' in yec['YecIntegrity'])
chk('稳定性护栏', 'yec-stability-v1/1.0.0' in yec['YecStabilityGuard'] and 'MAX_TEXT = 600' in yec['YecStabilityGuard'])
chk('生命周期契约', 'yec-lifecycle/1.0.0' in yec['YecLifecycleContract'] and 'finishAndRemoveTask' in yec['YecLifecycleContract'])
chk('组件 8 个', 'TOTAL_COMPONENTS = 8' in yec['YecRuntime'] and yec['YecRuntime'].count('step(app,') == 8)
chk('Application 串行 init', 'YecRuntime.init(this)' in app and 'YecStabilityGuard.install()' in app)

# 3) YU盾
chk('YUS 签名', 'YUS/1.0.0' in yus['YuShield'])
chk('YUS 报告 12 项', 'r.size() == 12' in yus['YuShield'] and yus['YuShield'].count('r.add(') >= 12)
chk('YEC×YUS 联动', 'Yec.selfTest(c)' in yus['YuShield'] and 'YecRuntime.status()' in yus['YuShield'])
chk('三级语义色', 'LEVEL_SAFE' in yus['YuShieldPolicy'] and '0xFF07C160' in yus['YuShieldPolicy'])
chk('报告容器限长', 'limitText' in yus['YuShieldReport'])
chk('能力边界 11 条', 'dangerCount() == 11' in yus['YuShieldBoundary'] and 'rootChannelClosed' in yus['YuShieldBoundary'])
chk('安全中心页展示报告', 'YuShield.report(this)' in ui['SecurityActivity'])

# 4) UI 还原
chk('4 tab 骨架', 'R.id.nav_messages' in ui['MainActivity'] and 'R.id.nav_moments' in ui['MainActivity'])
chk('页面缓存防重建', 'View[] pages = new View[4]' in ui['MainActivity'])
chk('会话列表', 'YuelData.CONVERSATIONS' in ui['MainActivity'])
chk('联系人搜索', 'TextWatcher' in ui['MainActivity'] and 'R.id.az_index' in ui['MainActivity'])
chk('动态分组', 'YuelData.MOMENTS_1' in ui['MainActivity'])
chk('我页菜单', 'YuelData.ME_MENU' in ui['MainActivity'])
chk('聊天加密闭环', 'YecCrypto.loopback' in ui['ChatActivity'])
chk('气泡三型', 'type == 1' in ui['UiKit'] and 'type == 2' in ui['UiKit'])
chk('设置入口', 'SettingsActivity.class' in ui['MainActivity'])
chk('退出契约', 'YecLifecycleContract.exit' in ui['MainActivity'])
for f in ['activity_main','page_messages','page_contacts','page_moments','page_me',
          'activity_chat','activity_security','activity_settings']:
    chk('布局 '+f, os.path.exists(os.path.join(RES,'layout',f+'.xml')))
for f in ['bg_card','bg_search','bubble_mine','bubble_peer','bg_badge','bg_dot_green',
          'ic_tab_message','ic_tab_contact','ic_tab_moment','ic_tab_me','ic_back','ic_chevron']:
    chk('drawable '+f, os.path.exists(os.path.join(RES,'drawable',f+'.xml')))
chk('浅色主题', 'Theme.MaterialComponents.Light.NoActionBar' in res('values/styles.xml'))
chk('蓝主色', '#FF2D7DFF' in res('values/colors.xml'))
chk('图标 5 密度', all(os.path.exists(os.path.join(RES,'mipmap-'+d,'ic_launcher.png'))
                     for d in ['mdpi','hdpi','xhdpi','xxhdpi','xxxhdpi']))
chk('Manifest 图标/名称', '@mipmap/ic_launcher' in man and '@string/app_name' in man)
chk('Manifest 4 个 Activity', man.count('<activity ') == 4)

# 5) CI
chk('CI 名称', 'name: build-yuel' in ci)
chk('CI 编译', '$GRADLE assembleRelease' in ci)
chk('CI 签名', 'signing/yuel.jks' in ci)
chk('CI 审计', 'tools/yuel_audit.py' in ci)
chk('CI 产物提交', 'YUEL.apk' in ci and '[skip ci]' in ci)

print('== YUEL 静态审计 ==')
print('检查 %d 项 · 失败 %d' % (ok_n, len(fail)))
if fail:
    for x in fail: print('  ✘', x)
    sys.exit(1)
print('YUEL 静态审计全部通过')
