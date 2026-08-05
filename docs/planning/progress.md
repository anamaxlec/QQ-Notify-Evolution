# Progress Log: QQ-Notify-Evolution 接手

## 2026-08-05 会话（第一轮）

- [x] 调研原项目机制、断代现状、开放 issue、竞品生态
- [x] fork 到 anamaxlec/QQ-Notify-Evolution，克隆到 ~/Work/QQ-Notify-Evolution
- [x] 版本选型（AGP 8.13.0/Kotlin 2.2.21/Gradle 8.14.3/compileSdk 36/BOM 2025.06.01）
- [x] 构建验证：AGP 解析 OK；失败点 = jcenter nevo sdk 死源（确认 Nevo 必删）
- [x] 用户决策：只做独立模式、本机有 Android Studio、Shizuku 最多作为增强（方向）
- [x] 用户叫停快速实现 → 转入 plan 模式：GKD Shizuku 调研完成、planning 文档已建
- [x] 环境确认：gh CLI 已登录 anamaxlec；本机 JDK 21 + SDK 34/35/36/36.1 + Pixel_10 AVD；adb 无设备连接
- [ ] 待办：grill 确认关键决策 → 收尾 Nevo 移除 → 编译通过 → 逆向 QQ NT 格式 → 重写解析器 → Shizuku 集成（按结论）→ Android 合规 → 打包

## 构建验证记录
| 尝试 | 结果 |
|------|------|
| 首次 assembleDebug（Gradle 8.14.3 下载 + AGP 8.13.0） | 失败：com.oasisfeng.nevo:sdk:2.0.0-rc01 无法从 jcenter 解析 |
| 结论 | jcenter 只读源已不可用；移除 Nevo 是硬需求而非可选 |

## 2026-08-05 会话（第二轮）— 适配完成

- [x] 收尾 Nevo 移除（strings/AdvancedOptions/MyApplication/PermissionScreen），BUILD SUCCESSFUL
- [x] 模拟器（Pixel_10, arm64）安装 QQ 9.3.30（豌豆荚 25pp CDN 直链）
- [x] Android 16 权限授权流程：settings put 会被系统重置，必须走 UI（通知读取/无障碍都有确认弹窗）
- [x] 逆向 QQ 9.3.30 通知格式：单条/多条私聊、群聊全部兼容旧解析器；多联系人不再合并；通知分组 AUTOGROUP_SUMMARY 接管后自动消失
- [x] 模块全链路验证：通知接管（QQ_Friend/QQ_Group 渠道正确）、头像复用、无障碍清缓存（SplashActivity + PublicFragmentActivity）
- [x] Android 14+ 合规：UpgradeService 前台服务类型 dataSync
- [x] 版本号修复：tag v2.3.0，version 2.3.0_dev(20119)
- [x] 单元测试通过；README 更新
- 提交：229c2cd（3 commits 总）
- 交付物：app/build/outputs/apk/debug/app-debug.apk（19MB，debug 签名，可安装自用）
- 待用户决策：推送 fork / 签名密钥 / 发布渠道
