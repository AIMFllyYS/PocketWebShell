# 评审核验指南（5 分钟复现与核心代码索引）

本文档面向开源项目评审与安全审计人员，提供**零外部密钥、零后端依赖**的本地复现命令、发布制品验签步骤、SBOM 核验命令以及核心工程与安全代码的直达索引。

## 1. 一键构建与自动化测试（约 2 分钟）

环境要求：JDK 17+（已在 JDK 17 / JDK 21 验证）、Android SDK 37（`ANDROID_HOME` 指向本地 SDK 路径）。

Windows PowerShell：

```powershell
# 执行全模块单元测试并编译 Debug APK
.\gradlew.bat testDebugUnitTest :app:assembleDebug

# 生成运行期 APK 依赖的 CycloneDX SBOM（仅含 releaseRuntimeClasspath，不含测试期依赖）
.\gradlew.bat :app:cyclonedxDirectBom
```

macOS / Linux：

```bash
./gradlew testDebugUnitTest :app:assembleDebug
./gradlew :app:cyclonedxDirectBom
```

> **校园网加速提示**：若直连 Google Maven / Maven Central 较慢，可在用户目录 `~/.gradle/init.d/mirrors.gradle` 临时配置镜像代理，无需修改仓库源码。

## 2. 发布制品完整性与公钥验签（30 秒）

所有正式 Release 资产均提供签名 APK、SHA-256 校验文件与公开证书 `.pem`（不包含任何私钥），不依赖自建更新服务器：

```powershell
# 1) 核对 SHA-256 摘要
Get-FileHash .\PocketWebShell-v<version>.apk -Algorithm SHA256
Get-Content .\PocketWebShell-v<version>.apk.sha256

# 2) 使用 Android build-tools 校验 APK 签名
apksigner verify --verbose --print-certs .\PocketWebShell-v<version>.apk

# 3) 比对公开证书指纹，确认与历代 Release 签名者一致
openssl x509 -in .\PocketWebShell-release-cert.pem -noout -fingerprint -sha256
```

## 3. 核心架构与安全控制源码索引

| 评估维度 | 核心实现文件 | 对应自动化测试 |
| :--- | :--- | :--- |
| **WebView 真 LRU 池化与保护锁** | `core/webengine/src/main/kotlin/com/webshell/core/webengine/WebViewPool.kt` | `core/webengine/src/test/.../WebViewPoolProtectionTest.kt` |
| **渲染进程崩溃单次恢复闸门** | `core/webengine/src/main/kotlin/com/webshell/core/webengine/RendererRecoveryGate.kt` | `core/webengine/src/test/.../RendererRecoveryGateTest.kt` |
| **Scheme / Intent / 主框架安全导航** | `core/webengine/src/main/kotlin/com/webshell/core/webengine/UrlRouter.kt`<br>`core/webengine/src/main/kotlin/com/webshell/core/webengine/ShellNavigation.kt`<br>`core/webengine/src/main/kotlin/com/webshell/core/webengine/SafeIntentUriParser.kt` | `UrlRouterTest.kt`<br>`ShellNavigationTest.kt`<br>`SafeIntentUriPolicyTest.kt` |
| **本地文档按应用 Origin 隔离与穿越防御** | `core/webengine/src/main/kotlin/com/webshell/core/webengine/LocalWebHost.kt`<br>`feature/viewer/src/main/kotlin/com/webshell/feature/viewer/IncomingUriGuard.kt` | `LocalWebHostBoundaryTest.kt`<br>`IncomingUriGuardTest.kt` |
| **明文 HTTP 确认闸门与零 proceed TLS 策略** | `core/webengine/src/main/kotlin/com/webshell/core/webengine/CleartextGate.kt`<br>`core/webengine/src/main/kotlin/com/webshell/core/webengine/ShellWebViewClient.kt` | `CleartextGateTest.kt` |
| **Blob 分块下载（绕开 Binder 上限）** | `core/webengine/src/main/kotlin/com/webshell/core/webengine/ShellBlobTransfer.kt`<br>`core/webengine/src/main/kotlin/com/webshell/core/webengine/BlobDownloadPayload.kt` | `BlobDownloadPayloadTest.kt` |
| **备份 Zip-Slip 与 512 MiB 解压预算守卫** | `core/data/src/main/kotlin/com/webshell/core/data/backup/BackupImportGuard.kt` | `core/data/src/test/.../BackupImportGuardTest.kt` |
| **SSRF / DNS Rebinding 防护（公网 DNS 解析层）** | `core/data/src/main/kotlin/com/webshell/core/data/metadata/PublicOnlyDns.kt` | `core/data/src/test/.../PublicOnlyDnsTest.kt` |
| **Android 云备份排除 WebView Cookie** | `app/src/main/res/xml/backup_rules.xml`<br>`app/src/main/res/xml/data_extraction_rules.xml` | `docs/security/05-findings-register.md`（F2 / V7） |
| **按站存储账本与 eTLD+1 定向擦除** | `core/webengine/src/main/kotlin/com/webshell/core/webengine/storage/SiteDataEraser.kt`<br>`core/webengine/src/main/kotlin/com/webshell/core/webengine/storage/StorageAccounting.kt` | `SiteDataEraserContractTest.kt`<br>`StorageAccountingTest.kt` |
| **Launcher3 级独立 DragLayer 桌面** | `feature/home/src/main/kotlin/com/webshell/feature/home/LauncherGeometry.kt`<br>`feature/home/src/main/kotlin/com/webshell/feature/home/HomeGestures.kt` | `LauncherGeometryTest.kt`<br>`app/src/androidTest/.../HomeGestureInstrumentedTest.kt` |
| **开源合规与供应链文档** | `LICENSE`、`SECURITY.md`、`docs/OPEN-SOURCE.md`、`docs/LICENSE-AUDIT.md` | `docs/security/01~05`、`docs/security/sbom-v0.1.69.cdx.json` |
