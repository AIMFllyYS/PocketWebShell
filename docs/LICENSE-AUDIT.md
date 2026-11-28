# 第三方依赖许可证兼容审计与供应链 SBOM 报告

> **审计版本**：`0.1.68`（`versionCode = 69`）  
> **目标组合许可证**：`GNU General Public License v3.0 or later`（SPDX：`GPL-3.0-or-later`）  
> **SBOM 实测制品**：[docs/security/sbom-v0.1.68.cdx.json](security/sbom-v0.1.68.cdx.json)（CycloneDX `1.6`，由 `org.cyclonedx.bom:3.6.1` 对 `:app:releaseRuntimeClasspath` 实测生成）

---

## 1. 审计结论摘要

1. **本项目版权清白性**：
   - `0.1.63` 及更早正式版曾以 `Apache-2.0` 发布；自 `0.1.64` 起切换为 `GPL-3.0-or-later`，切换前历史核心版权均归属维护者本人，无第三方 CLA 或外部版权许可冲突。
2. **Git 全历史密钥与签名材料审查**：
   - 对仓库全部分支提交历史检索 `.jks`、`.keystore`、`.p12`、`.key`、`.env`、`signing.properties`、`credential.xml`：**0 命中（Clean）**。签名私钥永久保存在仓库之外，见 [RELEASE.md](RELEASE.md)。
3. **运行期 APK 依赖树实测结果（CycloneDX 1.6）**：
   - 仅扫描进入发布 APK 的 `:app:releaseRuntimeClasspath`，共识别 **241 个组件**：**9 个本仓内部子模块**（`com.webshell` 旗下 `:core:*` 与 `:feature:*`，均受本仓 `GPL-3.0-or-later` 约束）+ **232 个外部第三方组件**。
   - **全部外部第三方运行期组件中，无实际不可兼容的闭源库或 GPLv2-only 库**；检出 **1 项 Maven 元数据误报**（`com.belerweb:pinyin4j:2.5.1`），已完成上游法理溯源并给出下一阶段零依赖替代路线（见 §3）。

---

## 2. 运行期传递依赖许可证分布（CycloneDX 1.6 实测）

| 许可证（SPDX / CycloneDX 识别结果） | 组件数 | 代表组件 / 说明 | 与 `GPL-3.0-or-later` 兼容性 |
| :--- | :---: | :--- | :---: |
| **`Apache-2.0`** | **229** | AndroidX / Jetpack Compose / Navigation 3 / Room / DataStore / WebKit / Work / Hilt / Kotlin Stdlib & Coroutines & Serialization / OkHttp 5 / Coil 3 / Haze / Multiplatform Markdown Renderer 等全部主体运行期库 | ✅ **完全兼容**（FSF 官方确认 Apache-2.0 与 GPLv3 兼容） |
| **`MIT`** | **1** | `org.jsoup:jsoup:1.23.2`（HTML 元数据与图标解析） | ✅ **完全兼容** |
| **`BSD-3-Clause`** | **1** | `androidx.datastore:datastore-preferences-external-protobuf:1.2.1`（DataStore 传递依赖） | ✅ **完全兼容** |
| **`BSD-4-Clause`（POM 元数据异常）** | **1** | `com.belerweb:pinyin4j:2.5.1`（汉字转拼音首字母索引） | ⚠️ **实为元数据误报，上游实际为 `GPL-2.0-or-later`（兼容），详见 §3** |
| **本仓内部子模块（`NO_LICENSE_DECLARED`）** | **9** | `:core:model`、`:core:data`、`:core:designsystem`、`:core:webengine`、`:feature:home`、`:feature:add`、`:feature:browser`、`:feature:me`、`:feature:viewer` | ✅ **同属本仓 `GPL-3.0-or-later`** |
| **合计** | **241** | **9 内部子模块 + 232 外部运行期组件** | **整体合规** |

---

## 3. 重点核查项与后续清理路线

### 3.1 `com.belerweb:pinyin4j:2.5.1` 的许可证元数据差异溯源

- **SCA 告警现象**：CycloneDX 读取 `com.belerweb:pinyin4j:2.5.1` 在 Maven Central 上发布的 `pom.xml` 时，由于其 `<license>` 标签仅笼统填写了 `<name>BSD</name>` 与旧链接 `bsd-license.html`，SCA 工具自动将其映射为 **`BSD-4-Clause`**（含原始广告条款，表面上看与 GPLv3 不兼容）。
- **上游法理溯源**：`com.belerweb:pinyin4j` 为第三方开发者将 SourceForge 原版 `pinyin4j` 打包上架 Maven Central 的社区分发制品；其原始上游 SourceForge 源码实际发布于 **GNU General Public License（`GPL-2.0-or-later`）**。
- **兼容性结论**：依据 FSF 许可兼容矩阵，`GPL-2.0-or-later` 允许向上按 GPLv3 条款组合分发，因此**与 PocketWebShell 自 `0.1.64` 起采用的 `GPL-3.0-or-later` 完全兼容**（反之，若停留在 `Apache-2.0` 反而会面临上游 GPL Copyleft 风险，此次核查亦从侧面印证了 `0.1.64` 升级 GPLv3 的合规价值）。
- **零依赖替代路线（已登记待办）**：全仓仅在 `feature/home/src/main/kotlin/com/webshell/feature/home/AllAppsIndex.kt` 第 115 行调用 `PinyinHelper.toHanyuPinyinStringArray(c)`。鉴于应用 `minSdk = 29`（Android 10），Android Framework 自 API 29 起原生内置 `android.icu.text.Transliterator`（`Han-Latin`），后续迭代可将拼音转换抽象为轻量适配器以彻底移除 `pinyin4j`，实现零 SCA 歧义并进一步缩小 APK 体积。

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
