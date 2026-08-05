# Findings: QQ-Notify-Evolution 接手调研

## 1. 原项目机制（代码确认，2026-08 阅读 master @ f24b935）

- **免 ROOT 双轨制**：`NotificationListenerService`（通知监听）+ `AccessibilityService`（无障碍）+ 可选 Nevo 插件模式
- **独立模式（Legacy）链路**：
  1. `NotificationMonitorService.onNotificationPosted` 收到 QQ/TIM 通知
  2. `InnerNotificationProcessor.resolveNotification` → `DelegateNotificationResolver` → `QQNotificationResolver`/`TimNotificationResolver`
  3. 解析器用**正则匹配通知的 title/ticker/content 文本**识别：私聊 / 群聊 / 特别关心 / Q空间动态 / 隐藏消息详情 / 关联QQ消息 / 合并消息
  4. `NotificationProcessor` 重新 post 增强通知（分组会话、头像、历史消息、多渠道）+ `cancel` 原始通知
- **无障碍服务**（AccessibilityMonitorService）：仅监听 TYPE_WINDOW_STATE_CHANGED，QQ 主界面（SplashActivity/LiteActivity/Qzone）打开时通知 service 清历史缓存 —— **不解析 UI**
- 头像：AvatarManager 缓存；通知渠道 4 个（私聊/特别关心/群聊/Q空间）

## 2. 断代与现状（2026-08 时点）

| 项 | 原项目最后状态 | 现在 |
|---|---|---|
| QQ | 8.9.85.12820 (2023-11) | 9.7.x（NT 架构，2023-09 起全量切换） |
| TIM | 3.5.5.3198 | 仍存续（NT 化） |
| Android | 13 (targetSdk 33) | 14/15/16（compileSdk 36 本机已装） |
| 维护 | v2.2.6 (2023-11-13) | 2024-03 仅 CI 修复，2025-07 仅赞助链接 |
| 开放 issue | — | #37「需要更新支持QQ 9.1」(2024-10) 确认 9.1 起失效 |

- 原项目 star 165 / fork 6；F-Droid 有收录（AGPL-3.0）
- 生态参照：QNotified/QAuxiliary/TCQT/ono 均为 **Xposed** 路线（需 root/LSPosed）；本项目免 ROOT 路线在 QQ NT 时代反而稀缺
- 关键事实：QQ NT 通知仍走系统通知（NotificationManager），免 ROOT 接管机制在 NT 时代**理论可行**，需重新逆向通知格式

## 3. GKD 的 Shizuku 实现方式（调研，gkd.li 文档 + gkd-kit/gkd issues）

GKD（无障碍点击工具）对 Shizuku 的用法：
1. **界面识别**：无障碍 API 无法准确判断子界面（activityId），Shizuku 下用 `dumpsys` 系命令拿窗口信息 → 准确识别当前界面，避免规则误触
2. **强制点击**：Shizuku shell 权限发 `input tap`，应用无法识别为自动化点击（无障碍点击可被检测/拦截）
3. **工作空间**：`pm list packages` 等识别多用户空间应用
4. **自动授权**（issue #108，**未实现**，社区强烈需求）：Shizuku 下 `settings put secure` 自动开启无障碍/悬浮窗权限，免去手动与系统设置斗争；备注：author 提到"shizuku 授权的无障碍权限更稳定"
5. **无感保活**：Shizuku 下 appops/常驻配置，后台更稳
6. 注意：GKD FAQ 提到原版 Shizuku 年久失修，社区推荐 thedjchi/Shizuku 分支

**Shizuku 技术本质**：RikkaApps/Shizuku 用 `app_process` 以 adb/root 权限启动 Java 进程，普通应用经 binder 调它获得 shell 级 API；开发用 `rikka.shizuku` 库（`ShizukuProvider` + `Shizuku.bindService`/`newProcess`）。ADB 启动每次重启需重新授权（无线调试方式 Android 11+）。

## 4. Shizuku 对本项目的潜在价值（分析，待 grill 确认）

| 能力 | 现状（无 Shizuku） | Shizuku 增量 | 价值 |
|---|---|---|---|
| 通知数据获取 | NotificationListener 的 StatusBarNotification（extras 完整？Android 8+ 有部分脱敏风险） | `dumpsys notification --noredact` 可能拿到未脱敏完整数据（需实测） | 高：逆向 QQ NT 格式的关键工具；运行时兜底解析 |
| 通知消除 | 监听权限下 `cancelNotification(key)` 可取消任意通知 | `cmd notification cancel` / binder 直调 INotificationManager | 低-中：等效，但可绕过个别 ROM 对监听 cancel 的限制 |
| 自动授权 | 手动去系统设置开无障碍+通知监听（QQ NT 时代设置项深，体验差） | `settings put secure enabled_accessibility_services/enabled_notification_listeners` 一键开启 | 高：GKD 社区验证的最大体验增量；需处理"受限制的设置"（ACCESS_RESTRICTED_SETTINGS / AppOps） |
| 保活 | 前台服务 + 忽略电池优化引导 | appops 设置、更稳的常驻 | 中 |
| 界面识别 | 无障碍事件有限 | dumpsys window 判定前台界面（清历史缓存的时机更准） | 低（本项目不解析 UI） |

**风险**：Shizuku 是可选依赖，无它时必须完整降级可用；引入 rikka.shizuku 依赖 + 授权引导 UI + 兼容性（Shizuku 未运行/部分失败）处理。

## 5. 构建链现状与选型

- 原：Gradle 8.0 / AGP 8.1.3 / Kotlin 1.9.10 / compileSdk 34 / targetSdk 33 / BOM 2023.10.01 / jcenter(nevo sdk)
- 本机：JDK 21 / SDK platforms 34-36.1 / AGP 8.13.0 缓存 / Pixel_10 AVD (android-36.1)
- 选型（已改代码，WIP commit 763f47e）：Gradle 8.14.3 / AGP 8.13.0 / Kotlin 2.2.21 + compose plugin / compileSdk 36 / targetSdk 36 / BOM 2025.06.01 / icons-extended 1.7.8 显式 / 删 jcenter
- **已验证**：AGP/Kotlin 解析成功、Build-Tools 35 自动安装；唯一失败点是 jcenter 拉 nevo sdk（死源）→ Nevo 必须移除

## 6. 代码改造现状（WIP）

已删/改：NevoDecorator.kt、NevoNotificationProcessor.kt（文件已删）；Manifest Nevo service；根 build.gradle.kts（AGP/Kotlin/jcenter）；app/build.gradle.kts（sdk/target/BOM/icons/nevo 依赖）；Utils.kt（const/渠道前缀）；PreferencesUtils.kt（Mode 枚举保留 Legacy、nevo tips 删）；NotificationMonitorService/StaticReceiver/UpgradeService（Mode 逻辑简化）；MainViewModel/MainActivity/MainPreferenceViewModel/MainPreferenceScreen/PermissionViewModel（Nevo UI 删）；git identity 已设
待收尾：strings.xml 删残留字符串；AdvancedOptionsScreen/ViewModel 删 deleteNevoChannel；MyApplication.kt 改 getNotificationChannels 调用；PermissionScreen 删 mode 分支；编译验证

## 7. QQ 9.3.30 通知格式逆向（实测，2026-08-05 模拟器 adb dumpsys --noredact）

### 私聊
- 单条：title=`昵称` / ticker=`昵称: 内容` / text=`内容` / largeIcon=发送者头像 BITMAP(130x130) —— **与旧格式兼容**
- 同人连发：title=`昵称(N条新消息)` / ticker=`昵称(N条新消息): 最后内容` / text=`最后内容` —— **与旧格式兼容**（昵称可能含空格，如"工 具 人"）
- 多人合并：title=`A、B、C`（顿号分隔发送者列表） / ticker=`A、B、C: X: 内容` / text=`X: 内容`（最后发送者:内容） —— **旧格式不兼容**（旧版是"有 x 个联系人给你发过来y条新消息"）
- channel 全部为 CHANNEL_ID_SHOW_BADGE（普通消息），无结构化 extras（无会话ID/群号）

### 通知分组（新）
- QQ 9.3.30 将消息通知放入系统通知组 `g:Aggregate_AlertingSection`（AUTOGROUP_SUMMARY），带 GROUP_SUMMARY 摘要通知
- 模块重新发布通知时必须处理该分组，避免与 QQ 自己的摘要冲突/双重通知

### 环境要点
- Android 16 上 `settings put secure enabled_notification_listeners` 会被系统重置，授权必须走 UI（设置→通知→通知读取、回复和控制→Allow；无障碍同理，有确认弹窗）
- 模块 NotificationMonitorService 已绑定但在 logcat 无 Detect 日志（待查，可能 ReleaseTree 过滤或 resolveNotification 早期 return）
- QQ 昵称展示带字间空格（"工 具 人"），正则需容忍

## 8. 逆向验证结论（2026-08-05 第二轮，模拟器实机）

### 模块全链路验证通过
- 通知监听收到 QQ 通知 → 解析 → 重新发布增强通知（QQ_Friend/QQ_Group 渠道）→ cancel 原始通知
- 私聊单条/多条、群聊均被旧解析器正确接管（说明 QQ 9.3.30 这些格式与旧版兼容）
- Android 16 上模块通知正常（ShortcutManager 动态快捷方式正常）

### 格式兼容性矩阵
| 场景 | 旧格式 (8.9) | QQ 9.3.30 实测 | 兼容 |
|---|---|---|---|
| 单条私聊 | title=昵称, ticker=`昵称: 内容` | 相同 | ✅ |
| 同人多条 | title=`昵称(N条新消息)` | 相同（昵称可能含空格） | ✅ |
| 群聊 | ticker=`群名: 昵称: 内容` | 相同（模块解析成功） | ✅ |
| 多人私聊合并 | `有 x 个联系人给你发过来y条新消息` | title=`A、B、C` 顿号列表, text=`X: 内容` | ⚠️ 待验证（可能误判群聊） |
| 通知分组 | 无 | `g:Aggregate_AlertingSection` AUTOGROUP_SUMMARY | ⚠️ 需处理 |
| 大图标 | 发送者头像 | BITMAP largeIcon（同） | ✅ |

### QQ NT 无障碍
- SplashActivity 类名保留（模块清缓存机制仍有效）
- QQ NT 主界面当前 activity=PublicFragmentActivity（设置页），主界面 Activity 待确认

### 环境发现
- QQ 进前台会 cancel 自己的通知（12:09 观察到 cancel 风暴 rate limit）—— 可能干扰"清历史"时序
- QQ 通知 id 递增（266/271/513/514），同一会话用固定 id 更新

## 9. 多人私聊验证结论（2026-08-05 第三轮）

- 两个不同联系人各发一条消息 → QQ 9.3.30 发**两条独立通知**（每会话一条），模块各自接管为独立会话
- **QQ 9.3.30 不再合并多联系人消息**（旧版"有 x 个联系人给你发过来y条新消息"格式未再出现）
- 结论：解析器保留多人合并分支作兜底即可，非主路径
- 群聊格式确认：`工 具 人、Sorata、Simple is good`（顿号）是**群名**，群聊格式=旧格式兼容

## 10. Shizuku 增强调研（2026-08-05，第二轮调研）

### 背景触发
用户真机（Android 13+）从 GitHub 直装 APK，无障碍/通知使用权被「受限设置」锁定无法开启 —— 正是 Shizuku 杀手锏场景。

### Shizuku 能力本质
- app_process 启动特权 Java 进程（adb shell UID 能力），非 root；经用户授权后应用可代理 shell 级 Binder 调用
- 能力：settings / appops / pm / cmd / input / dumpsys / 系统服务 Binder
- 限制：受 Android 权限、SELinux、版本、OEM 策略约束；MIUI 等需额外「USB 调试（安全设置）」

### 受限设置机制与绕过（GKD 源码实证）
- 「受限设置」= 设置 UI 检查 AppOps OP_ACCESS_RESTRICTED_SETTINGS，未允许则锁定无障碍/通知使用权等敏感项
- GKD 做法（PrivilegeContext.grantSelf）：
  1. AppOps setMode 授予自身 OP_ACCESS_RESTRICTED_SETTINGS / OP_POST_NOTIFICATION / OP_SYSTEM_ALERT_WINDOW / OP_ACCESS_ACCESSIBILITY / OP_FOREGROUND_SERVICE_SPECIAL_USE
  2. grantRuntimePermission: WRITE_SECURE_SETTINGS / POST_NOTIFICATIONS / GET_APP_OPS_STATS
- 全自动授权链路：WRITE_SECURE_SETTINGS + `settings put secure enabled_accessibility_services`（⚠️ 必须追加保留现有服务，AutoJs6 踩过覆盖坑）
- rikka.shizuku API：Manifest 加 ShizukuProvider（exported + INTERACT_ACROSS_USERS_FULL 权限）；Shizuku.checkSelfPermission() → requestPermission() → bindUserService()/newProcess()；依赖 dev.rikka.shizuku:api/:provider

### 对本项目的增强点评估（优先级排序）
| 增强 | 方案 | 复杂度 | 价值 |
|---|---|---|---|
| ① 一键解锁受限设置 | AppOps setMode(OP_ACCESS_RESTRICTED_SETTINGS, 自家uid) | 低 | **高**（解决用户当前痛点，解锁后可手动开权限） |
| ② 全自动授权 | grantRuntimePermission(WRITE_SECURE_SETTINGS) + settings put secure 追加写入 enabled_accessibility_services / enabled_notification_listeners | 中 | 高（GKD 社区求而不得的体验） |
| ③ 通知数据增强 | dumpsys notification --noredact 兜底解析/调试 | 低-中 | 中（逆向工具价值大，运行时兜底小） |
| ④ 保活 | appops 后台限制、前台服务 specialUse | 低 | 低-中 |

### 风险与降级
- 无 Shizuku 时全部照旧（手动授权），Shizuku 是可选增强
- 无障碍列表写入必须「读现有值 + 追加 + 写回」，否则关掉用户其他无障碍服务
- 厂商 ROM 兼容性（MIUI/ColorOS 各有坑）；原版 Shizuku 年久失修，社区推荐 thedjchi/Shizuku 分支
- ⚠️ 待实测：Android 12+ 通知监听授权是否走 secure settings 实时生效（模拟器上之前 settings put 后 NMS 未刷新，UI 授权才生效 —— 需要验证 Shizuku 写 settings 的等效性；替代路径：直接调 INotificationManager.setNotificationListenerAccessGranted）

### 下一步建议
模拟器（可 root）搭 Shizuku 实测：验证 ①AppOps 解锁 ②settings put 通知监听等效性 ③无障碍追加写入，确认后再决定集成范围
