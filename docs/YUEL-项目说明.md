# YUEL 2.3.0 · 新项目说明

## 仓库
`https://github.com/lyu323/YUEL` 自行创建，不带入旧项目任何源码/资源/产物；
2.0.0 的真实功能层（data/net/ui）同样从零编写，未套用旧项目代码。

## 目录
```
core/YuelApp.java       串行启动两系统 + 数据层 + 传输层
core/yec/               YEC/1（10 类）    core/yus/  YU盾（4 类）
data/                   YuelDb / YuelRepo / YuelBus / YuelModels
net/                    YuelTransport（UDP+TCP） / YuelQr（ZXing）
ui/                     13 个类：主框架、聊天、频道、7 个功能页、UiKit、图标切换器
res/                    布局/深色语义色/双套 5 密度图标
.github/workflows/      CI 编译签名 + 审计 + 自查 + 回传 YUEL.apk
tools/yuel_audit.py     108 项静态审计
```

## 双图标
`DefaultIcon`（默认启用，蓝紫）与 `BlackGoldIcon`（默认禁用，黑金）两个 activity-alias
指向同一个 `MainActivity`；`YuelIconSwitcher.use()` 用
`PackageManager.setComponentEnabledSetting(..., DONT_KILL_APP)` 互切，设置页一键切换。

## 验证
审计 108 项全过；CI 编译签名、dex 常量与 5 密度 PNG 尺寸自查全绿，产物回传 `YUEL.apk`。
