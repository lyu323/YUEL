# YUEL 3.7.0 · 第二遍「无效果功能清零」

## 1 状态/城市：发了但没人收
`sendHello()` 一直 `put("status", ...)`，但 `onPacket` 的 hello 分支只写
`id/name/ip/last_seen`；`city` 连发都没发。所以状态页写「并广播给局域网对端」、
城市页写「城市已设为 X」在对端毫无体现。

- DB v11：`peers` 增 `status`、`city` 两列；`activePeers()/peers()` 一并带出；
  `refreshPeerIp()` 的 IP 自愈会保留已学资料，不清空；
- `sendHello()` 带 `city`，收包 `v.put("status"/"city")` 落库；
- 展示：加好友推荐行、聊天顶部状态行（在线 · 状态 · 城市）、在线状态页、城市页；
- 状态/城市页设置后 `refreshDiscovery()` 立即广播，提示带真实在线对端数。

## 2 主题装扮花了钱看不出变化
`YuelDress.accent()` 只被猫爪挂件的小圆点背景调用；没启用挂件时选「极简主题」
（¥6）没有任何可见效果。

- 新增主题强调色静态缓存 `sync(Context)` / `themeColor()`；
- `UiKit.brand()` 优先返回主题色，全局按钮、链接、强调文字、图标 tint 随之变化；
- 应用启动同步一次；装扮应用、取消、清空后即时 sync + 事件总线刷新；
- 气泡/头像框/挂件四槽仍互不覆盖（selfTest 回归保留）。

## 3 会员续费假成功
旧 `renewMember()` 顺序是 `member=1` → `member_expire` → `pay()`，且无论
pay 成败都 toast「已续期至…」。改为 pay 成功才写设置，失败不改状态并引导充值，
双 toast 合并为一条准确提示。

## 4 条形码模式
ZXing 的 `POSSIBLE_FORMATS` 此前写死 `QR_CODE`，ScanActivity 的「条形码」
只弹一句提示。现在 `YuelQr.hints()` 与相机扫码都支持 QR + CODE_128/39/93、
EAN_13/8、UPC_A/E、ITF、CODABAR；`formats=1d` 打开相机时只解一维，
取景提示改为「对准取景框横线」；结果走同一 `applyQr()`，落 scans 与收藏。

## 5 刷新按钮与文案
- TransferActivity「刷新局域网发现」→ `refreshDiscovery()` + `render()` + 活跃视图；
  接收记录解析 `YUELF|key|name|path` 显示真实文件名与「已落盘」；注册总线自动刷新；
- 链路诊断「刷新发现 / 蓝牙重连」同步接 `refreshDiscovery()`；
- 钱包转账注释与文案与 3.0.0 起的领取式实现一致。

## 验证与边界
静态审计 428 项；YU盾 23 项含「设置项真实生效守护」；版本 3.7.0 / versionCode 20。
对端需同样升级到 3.7.0 才能显示状态/城市；条形码识别依赖相机授权与光线；
主题色只影响本机的 UI 强调色，不发给对端。
