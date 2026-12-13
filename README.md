# 语言记忆助手 V1.5

Android 本地语言学习应用。新增目标语言、母语（中/英/西六种组合），独立课程进度、全课程备份、版本检查与账号接入。原西语/中文访客存储键不变；其他语言起步词库60词、12句，每词一条双语例句。保持场景自动切换及朗读。登录账号使用独立本机课程，未实现云同步。

## 账号部署（尚未配置）
采用 AppAuth Android 与 OIDC 授权码 + PKCE，系统浏览器登录，密码/验证码不经过学习 WebView，令牌不写入词库。AppAuth 处理授权响应；本机用 HTTPS userinfo 确认账号后分配独立课程。当前会话仅保留内存状态，重启需重新登录，退出为本机退出。`app/src/main/assets/auth-config.json` 填写认证平台的公开 issuer、native client_id，**不要放客户端密钥、短信密钥或 OAuth secret**。可使用 Logto，issuer 通常为该租户的 /oidc 地址。注册 Redirect URI `com.spanishlearning.local://com.spanishlearning.local/callback`；如平台要求标准 scheme://host/path 形式，应同时修改 AppAuth callback、manifest 和平台配置。开启邮箱/手机注册、SMTP/SMS 验证、Google 连接器。微信浏览器流程只能在开通对应微信开放平台资质及连接器后测试并启用 `wechat_web_enabled`；原生微信 App 拉起仍需独立 OpenSDK 集成、AppID 及签名审核。本版不假装已有认证服务。Google/微信密钥只在服务端控制台填写。公网发布前必须联调账号、隐私政策、注销和数据保护流程。

## 升级
设置中检查 GitHub Releases 最新版；无正式 Release 时可打开 Actions 下载已成功构建的 APK。当前 CI 使用调试签名，跨次安装可能不兼容。正式连续升级需同一受保护的签名密钥（勿提交公开仓库），迁移前备份。当前未启用自动下载或静默安装。
