# 企鹅通知进化

免 ROOT 优化 QQ 通知：多会话/多消息/多渠道。基于通知监听（NotificationListenerService）与无障碍服务（AccessibilityService）实现，无需 ROOT、无需 Xposed。

**[📖使用手册](https://github.com/ichenhe/QQ-Notify-Evolution/wiki)**

## 主要功能

支持 QQ 标准版（含 QQ NT 9.x）与 TIM。

**强制腐朽的 QQ 通知进化为现代化的样式，包括以下特性：**

- 适配原生分渠道通知，可对私聊、群聊、特别关心、空间消息设置不同的提示方式。
- 使用原生通知音量与振动，高度兼容智能手环与手表。
- 在「图标样式」选择「QQ（填充）」可使用实心通知栏图标，保留企鹅与消息气泡外形；切换会静默更新已有聊天通知。
- 遵循 Android 消息应用通知样式最佳实践，支持显示多组会话与历史消息。
- 在「高级选项 → 群聊通知样式」选择原生或自绘：默认使用原生消息布局，自绘使用接近原生的字体、行距与发送者分组；切换时更新当前群聊通知并保留历史。
- 群名不再添加未读数前缀；原生样式保留系统计数，其位置和展开后的清零由系统控制。自绘样式在时间旁显示浅色数字小标，可在「高级选项 → 未读提示位置」选择时间左侧或右侧，默认左侧，展开、收起后仍保留，此选项不改变原生通知。群头像仅用于会话，成员优先使用真实头像，缺失时按各自昵称生成，并兼容旧版群头像缓存。
- 独立运行模式：应用直接接管 QQ 通知并重新发布增强版通知。

## 适配状态

- QQ 9.3.30（NT 架构）实测可用：单条/多条私聊、群聊、多联系人消息均正常接管
- Android 14 / 15 / 16（compileSdk 36, targetSdk 36）
- 本轮已在 Android 16 模拟器验证临时私聊合并、消息历史、头像透明边缘及样式切换；QQ 9.3.70.41925 与 Samsung S24+ / One UI 的实际显示仍需设备实测。

## 感谢

- [QQ-Notfiy-Improve](https://github.com/Jinhaihan/QQ-Notfiy-Improve)（已获授权）
- [QQNotfAndShare](https://github.com/ekibun/QQNotfAndShare)（原始项目）
- [QQNotifyPlus](https://github.com/ekibun/QQNotifyPlus)（QQ 与 QZone 图标）
