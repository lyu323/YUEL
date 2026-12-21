# YUEL 1.0.0 · UI 还原与图标

## App 图标（图一）
用户提供 1440×1440 「深紫蓝渐变圆角方 + 盾牌 + 双翼 + Y」原图，
LANCZOS 重采样生成 5 套密度（48/72/96/144/192）× `ic_launcher.png` + `ic_launcher_round.png`
（round 版叠圆形 alpha 遮罩兼容强制圆形图标启动器）。

## 设计令牌
蓝 `#2D7DFF` / 绿 `#07C160` / 红点 `#FA5151` / 背景 `#F4F6FA` / 白卡 `#FFFFFF` /
主文字 `#1A1C22` / 副文字 `#8A909C` / 分割线 `#EDEFF4`；14dp 卡片、10dp 输入/气泡、
`Theme.MaterialComponents.Light.NoActionBar` 强制浅色。

## 页面对照（图二~五）
| 设计图 | YUEL 实现 | 文件 |
| --- | --- | --- |
| 消息列表 | 头像渐变圆+在线点+红点角标、标题/摘要/时间、右箭头 | `page_messages.xml` / `MainActivity.buildMessages` / `UiKit.conversationRow` |
| 聊天页 | 返回+昵称「在线」+更多、左白右蓝气泡、图片与语音气泡、输入栏 | `activity_chat.xml` / `ChatActivity` / `UiKit.bubble` |
| 动态页 | 朋友圈/QQ空间/视频号/扫一扫 + 看一看 分组卡 | `page_moments.xml` / `YuelData.MOMENTS_*` |
| 联系人 | 搜索框（实时过滤）、联系人行、右侧 A-Z 索引 | `page_contacts.xml` / `MainActivity.buildContacts` |
| 我页 | 头像+昵称+YUEL号+二维码、设置/钱包/收藏/相册/卡包/表情 | `page_me.xml` / `YuelData.ME_MENU` |
| 叠层聊天 | 二级页返回栈自然形成 | `ChatActivity` / `SettingsActivity` |

底部 4 tab 用 Material `BottomNavigationView` + 4 个自绘 vector 图标，
`nav_tint.xml` 控制选中态蓝/未选灰；单 Activity 缓存 4 个页面 View，切换不重建。

## 交互
会话/联系人点击进聊天；发送消息走 YEC 加密闭环后上屏；联系人搜索实时过滤；
动态/我页条目点击提示；设置 → 安全中心（两系统报告）；主界面双击返回按契约退出。
