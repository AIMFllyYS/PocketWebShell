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
| **JS 桥接逃逸** | 全仓零 `addJavascriptInterface`；Blob 下载仅经受限单向通道 + 32 MiB/分片数与非空块上限传输，失败仅记固定错误枚举 | `core/webengine/.../ShellBlobTransfer.kt`、`BlobDownloadPayloadTest.kt` |
| **TLS 劫持与明文降级** | 仅信任系统 CA、`MIXED_CONTENT_NEVER_ALLOW`；全仓零 `SslErrorHandler.proceed()` 字节码（证书错误一律取消并仅提供重试）；主框架 `http://`（含文件下载与 `POST` 兜底）经 Fail-Closed `CleartextGate` 确认，下载禁止 HTTPS→HTTP 降级携带 `Referer`/`Cookie` | `ShellWebViewClient.kt`、`CleartextGate.kt`、`DownloadPolicy.kt`、`CleartextGateTest.kt` |
| **导航、Intent 与外部文件防自读** | `UrlRouter` 与 `ShellNavigation` 强制 Scheme 白名单；统一 `SafeIntentUriParser` 强制 `CATEGORY_BROWSABLE`、仅允许 `ACTION_VIEW`、禁显式目标与内部 `file`/`content`、禁自包名回环、剥离 URI 授权与 `clipData`、拒绝嵌套 Intent 且外跳需主框架用户手势；`IncomingUriGuard` 阻断外部 `VIEW/SEND` 读取自有 `FileProvider` 与应用私有沙盒及 SQLite/NUL 二进制 | `SafeIntentUriParser.kt`、`IncomingUriGuard.kt`、`SafeIntentUriPolicyTest.kt`、`IncomingUriGuardTest.kt` |
| **本地应用 Origin 隔离与 SSRF 防护** | `LocalWebHost` 为每个 `localAppId` 分配独立子域 Origin（`<label>.local.appassets.androidplatform.net`）并加 `CORP`/`XFO`/`nosniff` 与跨站子资源阻断；`PublicOnlyDns` 在连接解析层统一拦截私网/回环/CGNAT/IPv6 ULA/NAT64/映射地址（消除 DNS Rebinding），覆盖元数据抓取、Coil 图片加载与 `WebPageProbe` | `LocalWebHost.kt`、`PublicOnlyDns.kt`、`LocalWebHostBoundaryTest.kt`、`PublicOnlyDnsTest.kt` |
| **备份 Zip-Slip / Zip Bomb 与系统备份** | `.pws` 导入执行 512 MiB 拷贝上限、4 MiB `backup.json` 内存上限、累计解压 512 MiB / 10,000 条目预算、禁止同键二次放大，导入清除 `importSourceKey` 并围栏图标打包目录；Android 云备份强制 `disableIfNoEncryptionCapabilities="true"` 并排除 `app_webview/`、SQLite WAL/Journal、`localapps/` 与下载记录 | `BackupImportGuard.kt`、`BackupImportGuardTest.kt`、`backup_rules.xml`、`data_extraction_rules.xml` |
| **日志脱敏、更新链与供应链完整性** | 日志仅记 host/数值并限制 Room 留存 2,000 条、崩溃记录剥离原始异常消息、剪贴板加敏感标记；更新接口禁重定向且锚定官方仓库路径；GitHub Release 附带 SHA-256 与公钥 `.pem`，仓库随版本归档 CycloneDX 1.6 SBOM（`0.1.69` 起零 `pinyin4j`/无 `BSD-4-Clause` 告警）；发布私钥与凭据永不入仓 | `AppUpdateChecker.kt`、`docs/RELEASE.md`、`docs/LICENSE-AUDIT.md`、`docs/security/05-findings-register.md` |

### 2. 固有边界与非防护目标（Out-of-Scope）

- **上游渲染器与多进程硬沙箱**：应用复用 Android System WebView，不修改 Chromium 内核；标签页与站点壳默认共享 Default Profile（支持按 eTLD+1 定向擦除网站数据，但不宣称具备独立多进程沙箱隔离）。
- **物理或已 Root 设备**：不防护已获 Root 权限或具备系统级注入能力的恶意软件。
- **平台层明文子资源**：`network_security_config.xml` 允许平台层明文以支持用户确认后的主框架 HTTP 导航；子资源明文拦截受具体系统 WebView 版本约束，HTTPS 页面的混合内容仍严格禁止。
- **前台服务保活边界**：前台服务不构成永久后台执行保证，Doze、厂商省电策略、低内存回收与网页自身节流仍由系统控制。

详细安全审查记录与加固追踪见 [docs/security/README.md](docs/security/README.md) 与 [docs/security/05-findings-register.md](docs/security/05-findings-register.md)。
