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
