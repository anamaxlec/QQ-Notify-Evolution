# 安装包签名

- 用户要求：以后交付给用户安装的 APK 必须延续原来的正式签名，不得使用调试签名或新生成的密钥替代。内部调试可以使用 debug 构建。
- 本机原签名文件为 `~/.keystores/qnevo-release.keystore`，配套凭据文件为 `~/.keystores/qnevo-release.pwd`。通过项目已有的 `QNEVO_SIGNING_*` 环境变量传给 release 构建；不得将密码、私钥或凭据文件内容写入仓库、日志或回复。
- 交付前使用 `apksigner verify --print-certs` 验证 APK，并与此前正式 APK 的证书比较。保持包名一致，版本号应允许覆盖此前正式版。
- 原签名文件不可用时，说明缺少的配置，不得生成其他签名的安装包作为替代。
