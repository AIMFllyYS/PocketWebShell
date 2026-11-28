# PocketWebShell 0.1.68

安全审查加固、架构文档治理与开源供应链基线更新。上一份 GitHub Release 是 0.1.67，本说明覆盖 0.1.68。

## 安全审查加固

基于 2026-11-16 完整安全审查记录（`docs/security/01~05`），本版本关闭多项备份导入、系统备份与 WebView 导航安全缺口：

- **备份导入路径与体积守卫（F1 / F6）**：新增 `BackupImportGuard`，解压备份 zip 时拒绝路径穿越（含符号链接越界与同前缀兄弟目录越界），并在拷贝进缓存前将输入上限限定为 512 MiB。
- **Android 系统备份排除敏感数据（F2）**：新增 `backup_rules.xml` 与 `data_extraction_rules.xml`，云备份与换机传输不再包含 `app_webview` 与旧 Cookie 数据库；应用内「导出全部数据」仍完整包含 Cookie 与网站存储，并在导出提示与隐私说明两处明确提示。
- **主框架导航与 `intent://` 收紧（W1 / W4）**：新增 `ShellNavigation`，主框架不再加载 `data:` 和 `blob:` 文档（页面子资源保持正常）；派发 `intent://` 前剥离 URI 授权 flag 与 `clipData`，并拒绝携带嵌套 `Intent`。
- **可导出日志脱敏（F7 / F8）**：桌面探针与无 host 地址不再将页面正文或完整路径前缀写入可导出日志。

## 威胁模型、供应链 SBOM 与开源审计

- **升级 `SECURITY.md`**：按实际发行代码对齐「发行界面不调用 `SslErrorHandler.proceed()`」的真实安全边界，补充标准 In-Scope / Out-of-Scope 威胁模型（Threat Model）。
- **接入 CycloneDX 1.6 SBOM**：引入 `org.cyclonedx.bom` 3.6.1，仅按需扫描 `:app:releaseRuntimeClasspath` 生成运行期软件物料清单，归档至 `docs/security/sbom-v0.1.68.cdx.json`（共 241 个组件）。
- **依赖许可证与评审核验文档**：新增 `docs/LICENSE-AUDIT.md`（逐项核验 241 个运行期组件与 `GPL-3.0-or-later` 兼容性，澄清 `pinyin4j` Maven 元数据误标）与 `docs/EVALUATION.md`（5 分钟独立构建、签名与 SBOM 复现指南）。

## 架构拆分与文档治理

- 拆分 `ShellWebView`、`WebSessionRequests`、`StorageManagementPage`、`GlobalDownloadHost`、`HomeScreen`、`HtmlFilePickerScreen`、`UpdateLogScreen` 等超长宿主文件并清理死代码，主屏网格与多标签会话不变量保持不变。
- 新增 `docs/README.md`、`docs/DOC-LIFECYCLE.md`、`docs/CODING-STANDARDS.md` 与 `docs/core-browser-session.md`，统一文档索引与模块边界规范。

## 测试与验证

- `testDebugUnitTest :app:assembleDebug`：83 个测试套、单元测试合计 428 项，0 失败（含新增的 `BackupImportGuardTest` 与 `ShellNavigationTest`；Linux CI 全量执行含 POSIX symlink 用例，Windows 非管理员环境按 `Assume` 跳过该项并保留全平台 sibling-prefix 越界单测）。
- `:app:cyclonedxDirectBom`：成功生成 `docs/security/sbom-v0.1.68.cdx.json`（CycloneDX 1.6，241 个运行期组件）。
- 正式签名与校验：使用仓库外发布密钥库构建 `PocketWebShell-v0.1.68.apk`，通过 `apksigner verify --verbose --print-certs` 与 SHA-256 校验，签名证书与既往正式版一致。

## 已知边界

- 本次未在本地真机/模拟器重跑 `:app:connectedDebugAndroidTest`，交互路径以现有单元测试与模块拆分边界约束保障。
- Android WebView 底层渲染与站点自有 Cookie / 存储策略仍受系统 WebView 与目标网站约束，详见 `SECURITY.md` 威胁模型。
