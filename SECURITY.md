# Security Policy

## Supported versions

项目目前处于早期发布阶段，只为最新 GitHub Release 提供安全修复。旧版本用户应先升级到最新版本再验证问题。

## Reporting a vulnerability

请使用 GitHub 仓库的 **Security → Report a vulnerability** 私下提交安全报告。如果私有报告入口不可用，请联系仓库维护者，但不要创建公开 Issue。

报告建议包含：

- 受影响版本、Android 版本和 WebView 版本；
- 最小复现步骤与预期/实际结果；
- 涉及的 URL、Intent、JavaScript bridge、Cookie/Profile 或文件访问范围；
- 影响判断及可行缓解方案；
- 必要的日志或截图，提交前移除 Cookie、Token、浏览历史和个人信息。

维护者会尽快确认收到报告，并在复现、修复和发布节点更新状态。请在修复发布前避免公开披露可直接利用的细节。

## Security boundaries & Threat Model

PocketWebShell 是构建于 Android System WebView（Chromium）之上的宿主容器，采用**默认安全（Secure-by-Default）控制面**设计。网页内容、标题、图标、链接和 JavaScript 消息均视为不可信输入。为避免模糊安全承诺，本节明确区分防护范围内（In-Scope）与平台固有边界（Out-of-Scope）。

### 1. 防护范围（In-Scope：宿主控制面）

| 威胁面 | 实施控制 | 核心源码与回归测试 |
| :--- | :--- | :--- |
| **JS 桥接逃逸** | 全仓零 `addJavascriptInterface`；Blob 下载仅经受限单向通道 + 32 MiB/分片上限传输 | `core/webengine/.../ShellBlobTransfer.kt`、`BlobDownloadPayloadTest.kt` |
| **TLS 劫持与明文降级** | 仅信任系统 CA、`MIXED_CONTENT_NEVER_ALLOW`；发行界面不调用 `SslErrorHandler.proceed()`（仅取消/重试，15 秒无决定自动取消）；主框架 `http://` 必须经 `CleartextGate` 显式确认 | `ShellWebViewClient.kt`、`CleartextGate.kt`、`CleartextGateTest.kt` |
| **导航与 Intent 劫持** | `UrlRouter` 与 `ShellNavigation` 强制 Scheme 白名单，禁用 `file:`/`content:`/`javascript:` 及主框架 `data:`/`blob:`；`intent://` 拒绝显式 `component`/`package`/`selector`、剥离 URI 授权 flag 与 `clipData`、拒绝嵌套 Intent | `UrlRouter.kt`、`ShellNavigation.kt`、`UrlRouterTest.kt`、`ShellNavigationTest.kt` |
| **本地文件跨源与目录穿越** | `LocalWebHost` 按 `localAppId` 绑定主文档 Origin（离开本地源即对子资源返回本地 403），拒绝 `..` 及编码穿越并执行 canonical 路径校验；元数据抓取阻断私网地址 | `LocalWebHost.kt`、`LocalWebHostBoundaryTest.kt` |
| **备份 Zip-Slip 与数据泄漏** | `.pws` 导入执行 512 MiB 上限与 `BackupImportGuard` 严格路径/canonical 校验；Android 云备份与换机规则排除 `app_webview` 与旧 Cookie 库 | `BackupImportGuard.kt`、`BackupImportGuardTest.kt`、`backup_rules.xml`、`data_extraction_rules.xml` |
| **日志脱敏与供应链完整性** | 日志仅记 host/数值，不写入完整查询串、Cookie、页面 viewport 原文或无 host URL 正文；不自建更新服务器，GitHub Release APK 附带 SHA-256、公钥 `.pem` 与 CycloneDX SBOM；发布私钥、JKS 和凭据永不进入仓库或 Release 资产 | `docs/RELEASE.md`、`docs/LICENSE-AUDIT.md`、`docs/security/05-findings-register.md` |

### 2. 固有边界与非防护目标（Out-of-Scope）

- **上游渲染器与多进程硬沙箱**：应用复用 Android System WebView，不修改 Chromium 内核；标签页与站点壳默认共享 Default Profile（支持按 eTLD+1 定向擦除网站数据，但不宣称具备独立多进程沙箱隔离）。
- **物理或已 Root 设备**：不防护已获 Root 权限或具备系统级注入能力的恶意软件。
- **平台层明文子资源**：`network_security_config.xml` 允许平台层明文以支持用户确认后的主框架 HTTP 导航；子资源明文拦截受具体系统 WebView 版本约束，HTTPS 页面的混合内容仍严格禁止。
- **前台服务保活边界**：前台服务不构成永久后台执行保证，Doze、厂商省电策略、低内存回收与网页自身节流仍由系统控制。

详细安全审查记录与加固追踪见 [docs/security/README.md](docs/security/README.md) 与 [docs/security/05-findings-register.md](docs/security/05-findings-register.md)。
