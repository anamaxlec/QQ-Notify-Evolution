# Task Plan: QQ-Notify-Evolution 接手与适配（QQ 9.x NT + Android 14/15/16 + Shizuku 评估）

## Goal
将 QQ-Notify-Evolution fork（anamaxlec/QQ-Notify-Evolution）适配到 QQ 9.x NT 架构与 Android 14/15/16，
评估并（按结论）集成 Shizuku 能力以增强通知接管/消除/授权体验，最终产出可用的独立模式 APK。

## Current Phase
Phase 1（调研与方向确认）

## Phases

### Phase 1: 调研与方向确认
- [x] 项目机制调研（通知监听 + 无障碍 + 重新发布通知，正则解析 QQ 通知文本）
- [x] 现状盘点（最后适配 QQ 8.9.85 / Android 13，2023-11；QQ 现已 9.7.x NT）
- [x] GKD Shizuku 实现方式调研（界面识别 / 强制点击 / 工作空间 / 自动授权需求 / 无感保活）
- [x] 构建链现状与版本选型（AGP 8.13.0 / Kotlin 2.2.21 / Gradle 8.14.3 / compileSdk 36）
- [ ] 与用户 grill 确认所有关键决策（Shizuku 定位、目标版本、测试策略等）
- **Status:** in_progress

### Phase 2: 技术方案设计
- [ ] Shizuku 增强方案设计（接管/消除/自动授权/逆向辅助，含降级路径）
- [ ] QQ NT 解析策略设计（正则 vs 结构化 extras）
- [ ] 架构决策文档（design doc）
- **Status:** pending

### Phase 3: 基线构建
- [x] 构建链升级代码改动（WIP commit 763f47e 已保存）
- [ ] Nevo 移除收尾（剩余文件：strings.xml、AdvancedOptions、InnerNotificationProcessor 注释等）
- [ ] 全量编译通过（assembleDebug）
- [ ] 单元测试通过
- **Status:** pending

### Phase 4: 逆向 QQ NT 通知格式
- [ ] 确定抓包方案（app 内 dump / Shizuku dumpsys / adb）
- [ ] 真机抓取 QQ 9.x 各类通知真实数据（私聊/群聊/特别关心/Q空间/合并消息/隐藏详情）
- [ ] 整理格式文档（fields/patterns 对照）
- **Status:** pending

### Phase 5: 解析器重写 + Shizuku 集成
- [ ] 按真实数据重写 QQNotificationResolver
- [ ] Shizuku 集成（按 Phase 2 设计结论）
- [ ] 通知接管/消除链路增强
- **Status:** pending

### Phase 6: Android 14/15/16 合规
- [ ] targetSdk 36 行为变更处理（前台服务类型、RECEIVER_EXPORTED、edge-to-edge 等）
- [ ] 权限流程（POST_NOTIFICATIONS / 无障碍 / 通知监听）完善
- **Status:** pending

### Phase 7: 测试与发布
- [ ] 真机全流程测试
- [ ] 版本号/签名/Release 流程
- **Status:** pending

## Key Questions
1. Shizuku 的角色：可选增强（无 Shizuku 降级可用）还是必需依赖？【推荐：可选增强】
2. 通知消除走 NotificationListener.cancelNotification 还是 Shizuku（cmd notification / binder）？边界在哪？
3. 是否实现"Shizuku 一键自动授权"（无障碍+通知监听）？GKD 有此需求但尚未实现，这是最大体验增量【推荐：做】
4. 逆向数据源：app 内 NotificationListener dump（用户侧可自助）vs Shizuku dumpsys --noredact（shell 权限，数据可能更全）【推荐：app 内 dump 为主 + Shizuku 辅助】
5. QQ 目标版本：仅最新 9.7.x 还是 9.x 区间兼容？【推荐：9.7.x 为主，解析器做成宽松匹配】
6. TIM 是否保留支持？（独立模式）【推荐：保留，代价低】
7. 发布渠道：GitHub Release / F-Droid / 酷安 / 自用？影响签名与 CI 配置
8. 测试设备：真机型号/系统版本？能否配合 adb 抓包？（MCP/开发机方案未定）
9. minSdk 26 是否保留？targetSdk 36 确认？
10. 无障碍服务在 QQ NT 下的可用性验证策略（QQ NT 自绘 UI 对无障碍树的影响）

## Decisions Made
| Decision | Rationale |
|----------|-----------|
| 砍掉 Nevo 插件模式，只做独立模式 | 用户确认；同时 jcenter 已死无法拉 nevo sdk（构建已验证失败） |
| AGP 8.13.0 + Kotlin 2.2.21 + Gradle 8.14.3 + compileSdk 36 | 8.x 末代最稳，本机已有 AGP 8.13 缓存；Kotlin 2.2 内置 Compose 编译器 |
| Compose BOM 2025.06.01 + icons 显式 1.7.8 | BOM 2026 有 material3 破坏性变化风险；icons 库冻结后 BOM 不再管理 |
| 工作目录 ~/Work/QQ-Notify-Evolution | fork 后本地开发位置 |

## Errors Encountered
| Error | Attempt | Resolution |
|-------|---------|------------|
| jcenter 无法解析 com.oasisfeng.nevo:sdk:2.0.0-rc01 | 1 | 确认必须移除 Nevo；jcenter 已死 |
| git commit 报 Author identity unknown | 1 | 设置仓库级 user.name/email（anamaxlec） |
| edit 工具 empty oldText 报错 | 1 | 原子性失败整批回滚，修正后重试 |

## Notes
- 用户要求：先 plan 文档，再干活；用 grill 模式拷问确认设计
- 用户强调：不碰 Xposed 内容，纯无障碍路线，最多用 Shizuku
- 当前 WIP commit 763f47e 保存了构建链升级 + Nevo 移除的中间态（尚未验证编译）
