# PocketWebShell 0.1.69

第二轮纵深安全加固与供应链清零版本。上一份 GitHub Release 是 0.1.68，本说明覆盖 0.1.69。

## 纵深安全加固

基于 `0.1.68` 基线开展 Web 引擎、本地存储/备份/外部文件接收、Android IPC/网络/更新链与供应链四方向深度安全审计（记录见 `docs/security/05-findings-register.md`），本版本落地全量加固修复：

- **外部文件自读隔离与统一 `intent://` 策略（V1 / V2）**：新增 `IncomingUriGuard`，拒绝外部 `VIEW/SEND` 读取自身 `FileProvider`、应用私有沙箱及 `/proc`/`/sys`/`/dev`，并在魔数嗅探中拦截 SQLite 3 头与非 UTF-16 NUL 二进制；抽取共享 `SafeIntentUriParser` 供 `ShellWebView` 与 `BrowserScreen` 共用，强制 `CATEGORY_BROWSABLE`、仅允许 `ACTION_VIEW`、禁止显式 `component`/`selector`/`package` 与自指向本应用、剥离四项 `FLAG_GRANT_*` 与 `clipData`、递归拦截嵌套 `Intent` 并对自动外跳与跨站本地子资源请求加主框架手势/同源门控。
- **本地应用按 Origin 隔离（V3）**：`LocalWebHost` 为每个 `localAppId`（含已保存离线应用 `app-*` 与外部临时导入文档 `tmp-*`）分配独立子域 Origin（`<originLabel>.local.appassets.androidplatform.net`），响应头补充 `Cross-Origin-Resource-Policy: same-origin`、`X-Frame-Options: SAMEORIGIN` 与 `X-Content-Type-Options: nosniff`，消除离线应用间共享 `localStorage`/`IndexedDB`/DOM 同源面。
- **零 `SslErrorHandler.proceed()` 与 `CleartextGate` Fail-Closed（V4）**：彻底移除 `ShellWebViewClient` 中未使用的 `SslErrorHandler.proceed()` 死代码与回调闭包，后台标签证书错误即时取消并使用 `error.url` 呈现真实故障主机，同步更新《使用说明》；`CleartextGate` 对异常 `http:` URL 改为 Fail-Closed，文件下载与崩溃恢复先过明文确认，`shouldInterceptRequest` 兜底拦截未授权主框架明文 `POST`；下载禁止 HTTPS→HTTP 降级携带 `Referer`/`Cookie` 及向 GitHub 公开包附带 Cookie。
- **备份 Zip Bomb 解压预算与路径围栏（V5）**：补齐首轮 F6 遗留的展开体积边界——`BackupImportGuard` 增加 `backup.json` 4 MiB 上限、单图标 5 MiB 上限、整次导入累计 512 MiB / 10,000 条目解压预算，导入/导出加 `Mutex` 互斥并拒绝重复 `localAppSourceKey`/`runtimeProfileKey` 二次放大；导入统一清空外部 `importSourceKey`、`bundleLocalIcon` 限制在应用受控目录内，并兼容中文/IDN 域名导入。
- **SSRF / DNS Rebinding 与更新链加固（V6）**：新增 `PublicOnlyDns` 在 DNS 解析层按原始 IPv4/IPv6 字节屏蔽回环、私网、CGNAT（`100.64.0.0/10`）、链路本地、IPv6 ULA（`fc00::/7`）、NAT64 及 IPv4-mapped 嵌套地址，覆盖 `SiteMetadataFetcher`、Coil 图标加载（加 5 MiB 上限与禁止 SSL 降级）与 `WebPageProbe`；`AppUpdateChecker` 禁止重定向并锚定官方 GitHub 仓库与资产域名；`SiteIconRepository` 增加 SVG 危险标签/实体/`<use>` 数量预检。
- **平台控制面与隐私收敛（V7）**：修复 `ShellBlobTransfer` 零字节循环、日志注入与 FD/缓存泄漏；`window.open` 启用手势门控；修复 `INCOMING_HTML` 导航外站后的地址栏欺骗；修复文件捕获取消时的 `owners.file` 死锁；仅调试构建开放外部 `EXTRA_URL`；`DownloadEventsReceiver` 忽略未知下载 ID、`DownloadIntents` 移除 `FLAG_GRANT_PREFIX_URI_PERMISSION`；Room 日志表限留 2,000 条且崩溃日志不落盘原始异常消息，剪贴板限 256 KB 并附加 `EXTRA_IS_SENSITIVE`（API 33+）；壁纸导入校验 20 MiB 与 100 MP 像素上限；云备份启用 `disableIfNoEncryptionCapabilities="true"` 并排除 SQLite `-wal`/`-shm`/`-journal`、`localapps/` 与下载记录 DataStore。

## 供应链清零与构建加固（V8）

- **彻底移除 `pinyin4j`**：用 Android API 29+ 内置 `android.icu.text.Transliterator`（配合 `Normalizer.Form.NFD` 规范化）替代停更的 `com.belerweb:pinyin4j:2.5.1`，新生成的 `docs/security/sbom-v0.1.69.cdx.json` 共 **240 个运行期组件**（9 个本仓 `GPL-3.0-or-later` 子模块 + 231 个外部组件：`229 Apache-2.0` + `1 MIT` + `1 BSD-3-Clause`），实现 **0 项 `BSD-4-Clause` / 0 项 SCA 许可证告警**。
- **依赖与签名加固**：升级 `com.squareup.okhttp3:okhttp-android` 至 `5.5.1`；关闭 `minSdk = 29` 下冗余的 APK v1 JAR 签名（保留 v2/v3）；在 `gradle/wrapper/gradle-wrapper.properties` 锁定 Gradle 9.5.0 官方 SHA-256；CI 工作流设置 `persist-credentials: false` 与 PR 只读缓存。

## 测试与验证

- `testDebugUnitTest :app:assembleDebug`：全模块单元测试合计 **433 项运行、0 失败**（含新增 `SafeIntentUriPolicyTest`、`IncomingUriGuardTest`、`PublicOnlyDnsTest` 及 `LocalWebHost`/`CleartextGate`/`DownloadPolicy`/`BackupImportGuard`/`GitHubReleaseParser`/`AllAppsIndex`/`BrowserMakeApp` 回归用例；Windows 非管理员环境按 `Assume` 跳过 1 项需 POSIX symlink 特权用例，Linux CI 全量执行）。
- `:app:cyclonedxDirectBom`：成功生成 `docs/security/sbom-v0.1.69.cdx.json`（CycloneDX 1.6，240 个运行期组件，0 `BSD-4-Clause` 告警）。
- 正式签名与校验：使用仓库外发布密钥库构建 `PocketWebShell-v0.1.69.apk`，通过 `apksigner verify --verbose --print-certs` 与 SHA-256 校验，签名证书与既往正式版一致。

## 已知边界

- 本次未在本地真机/模拟器重跑 `:app:connectedDebugAndroidTest`，交付前已以同号 Debug 构建完成本地归档与全量 JVM 单元测试验证。
- Android WebView 底层渲染与目标站点自有 Cookie/存储策略仍受系统 WebView 与站点自身约束，详见 `SECURITY.md` 威胁模型。
