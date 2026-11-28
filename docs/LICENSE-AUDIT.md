# 第三方依赖许可证兼容审计与供应链 SBOM 报告

> **审计版本**：`0.1.69`（`versionCode = 70`）  
> **目标组合许可证**：`GNU General Public License v3.0 or later`（SPDX：`GPL-3.0-or-later`）  
> **SBOM 实测制品**：[docs/security/sbom-v0.1.69.cdx.json](security/sbom-v0.1.69.cdx.json)（CycloneDX `1.6`，由 `org.cyclonedx.bom:3.6.1` 对 `:app:releaseRuntimeClasspath` 实测生成）

---

## 1. 审计结论摘要

1. **本项目版权清白性**：
   - `0.1.63` 及更早正式版曾以 `Apache-2.0` 发布；自 `0.1.64` 起切换为 `GPL-3.0-or-later`，切换前历史核心版权均归属维护者本人，无第三方 CLA 或外部版权许可冲突。
2. **Git 全历史密钥与签名材料审查**：
   - 对仓库全部分支提交历史检索 `.jks`、`.keystore`、`.p12`、`.key`、`.env`、`signing.properties`、`credential.xml`：**0 命中（Clean）**。签名私钥永久保存在仓库之外，见 [RELEASE.md](RELEASE.md)。
3. **运行期 APK 依赖树实测结果（CycloneDX 1.6）**：
   - 仅扫描进入发布 APK 的 `:app:releaseRuntimeClasspath`，共识别 **240 个组件**：**9 个本仓内部子模块**（`com.webshell` 旗下 `:core:*` 与 `:feature:*`，均受本仓 `GPL-3.0-or-later` 约束）+ **231 个外部第三方组件**。
   - **全部 231 个外部第三方运行期组件许可证均与 `GPL-3.0-or-later` 明确兼容，0 项 SCA 告警、0 项 `BSD-4-Clause` 或不可兼容许可证**：`0.1.68` 检出的 `com.belerweb:pinyin4j:2.5.1` 已在 `0.1.69` 彻底移除并由 Android API 29+ 内置 ICU 拼音转写替代（见 §3）。

---

## 2. 运行期传递依赖许可证分布（CycloneDX 1.6 实测）

| 许可证（SPDX / CycloneDX 识别结果） | 组件数 | 代表组件 / 说明 | 与 `GPL-3.0-or-later` 兼容性 |
| :--- | :---: | :--- | :---: |
| **`Apache-2.0`** | **229** | AndroidX / Jetpack Compose / Navigation 3 / Room / DataStore / WebKit / Work / Hilt / Kotlin Stdlib & Coroutines & Serialization / OkHttp `5.5.1` / Coil 3 / Haze / Multiplatform Markdown Renderer 等全部主体运行期库 | ✅ **完全兼容**（FSF 官方确认 Apache-2.0 与 GPLv3 兼容） |
| **`MIT`** | **1** | `org.jsoup:jsoup:1.23.2`（HTML 元数据与图标解析） | ✅ **完全兼容** |
| **`BSD-3-Clause`** | **1** | `androidx.datastore:datastore-preferences-external-protobuf:1.2.1`（DataStore 传递依赖） | ✅ **完全兼容** |
| **本仓内部子模块（`NO_LICENSE_DECLARED`）** | **9** | `:core:model`、`:core:data`、`:core:designsystem`、`:core:webengine`、`:feature:home`、`:feature:add`、`:feature:browser`、`:feature:me`、`:feature:viewer` | ✅ **同属本仓 `GPL-3.0-or-later`** |
| **合计** | **240** | **9 内部子模块 + 231 外部运行期组件（0 项 SCA 告警）** | **100% 明确合规** |

---

## 3. 重点核查项与历史清理记录

### 3.1 `com.belerweb:pinyin4j:2.5.1` 已移除（`0.1.69` 闭环）

- **历史背景（`0.1.68`）**：`0.1.68` 审计时 `com.belerweb:pinyin4j:2.5.1` 因 Maven Central POM 仅填写 `<name>BSD</name>`，被 CycloneDX 误映射为 `BSD-4-Clause`（实际原版 SourceForge 上游为 `GPL-2.0-or-later`）。
- **`0.1.69` 落地清零**：鉴于应用 `minSdk = 29`（Android 10），Android Framework 原生内置 `android.icu.text.Transliterator`（`Han-Latin; Latin-Ascii`）。`0.1.69` 已在 `feature/home/src/main/kotlin/com/webshell/feature/home/AllAppsIndex.kt` 中改用系统 ICU 转写并彻底删除 `pinyin4j` 依赖。新生成的 `sbom-v0.1.69.cdx.json` 证实运行期组件中已无任何 `pinyin4j` 或 `BSD-4-Clause` 记录。

### 3.2 仅测试期依赖隔离说明（不随 APK 分发）

`gradle/libs.versions.toml` 中声明的测试期依赖严格限定在 `testImplementation` / `androidTestImplementation`，**不会打包进任何发布 APK**：

| 测试依赖 | 版本 | 许可证 | 说明 |
| :--- | :--- | :--- | :--- |
| `junit:junit` | `4.13.2` | `EPL-1.0` | 仅限单元测试与仪器测试编译运行；`EPL-1.0` 若进入运行期会与 GPLv3 冲突，但测试依赖不构成随 APK 分发的衍生作品，且已通过 `releaseRuntimeClasspath` SBOM 证实未混入生产包。 |
| `org.robolectric:robolectric` | `4.16.1` | `MIT` | 仅限本地 JVM 单元测试 |
| `io.mockk:mockk`、`app.cash.turbine:turbine`、`kotlinx-coroutines-test`、`androidx.test.*`、`androidx.test.uiautomator` | 见 toml | `Apache-2.0` | 仅限本地单测与 Android 仪器测试 |

---

## 4. 可复现生成命令

评审或贡献者可随时在本地复现生成与本报告一致的 CycloneDX 1.6 SBOM（产物默认写入 `app/build/reports/cyclonedx/bom.json`）：

```powershell
.\gradlew.bat :app:cyclonedxDirectBom
```

> **边界说明**：本报告覆盖运行期全部直接与传递依赖的**许可证兼容性审计**与 **CycloneDX 1.6 物料清单生成**；自动化 CVE 漏洞库连续扫描仍建议在后续 CI 中结合 OSV-Scanner / Dependency-Track 补齐。
