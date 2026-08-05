# 企鹅通知进化

免 ROOT 优化 QQ 通知：多会话/多消息/多渠道。基于通知监听（NotificationListenerService）与无障碍服务（AccessibilityService）实现，无需 ROOT、无需 Xposed。

**[📖使用手册](https://github.com/ichenhe/QQ-Notify-Evolution/wiki)**

## 主要功能

支持 QQ 标准版（含 QQ NT 9.x）与 TIM。

**强制腐朽的 QQ 通知进化为现代化的样式，包括以下特性：**

- 适配原生分渠道通知，可对私聊、群聊、特别关心、空间消息设置不同的提示方式。
- 使用原生通知音量与振动，高度兼容智能手环与手表。
- 遵循 Android 消息应用通知样式最佳实践，支持显示多组会话与历史消息。
- 独立运行模式：应用直接接管 QQ 通知并重新发布增强版通知。

## 适配状态

- QQ 9.3.30（NT 架构）实测可用：单条/多条私聊、群聊、多联系人消息均正常接管
- Android 14 / 15 / 16（compileSdk 36, targetSdk 36）

## 感谢

- [QQ-Notfiy-Improve](https://github.com/Jinhaihan/QQ-Notfiy-Improve)（已获授权）
- [QQNotfAndShare](https://github.com/ekibun/QQNotfAndShare)（原始项目）
- [QQNotifyPlus](https://github.com/ekibun/QQNotifyPlus)（QQ 与 QZone 图标）
