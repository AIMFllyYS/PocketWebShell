# PocketWebShell

> 把常用网站变成一个可整理、可拖动、可多会话运行的 Android 口袋桌面。

[![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.10-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4)](https://developer.android.com/compose)
[![License](https://img.shields.io/badge/License-GPL--3.0--or--later-blue.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/AIMFllyYS/PocketWebShell)](https://github.com/AIMFllyYS/PocketWebShell/releases/latest)
[![Website](https://img.shields.io/badge/Website-xuanlan.1037solo.com-0066CC)](https://xuanlan.1037solo.com)

PocketWebShell（应用内名称为 **WebShell**，官网：[xuanlan.1037solo.com](https://xuanlan.1037solo.com)）是一款面向手机的多站点 Web Shell。输入网址后，它会解析站点标题和图标，生成类似桌面 App 的入口；入口可以固定容量分页、重排或组成文件夹，并以独立 WebView 会话运行。项目同时提供多标签浏览、站点显示策略、通知、电池优化和后台服务设置。

English summary: PocketWebShell turns websites into organized, launcher-style Android entries with metadata discovery, fixed-grid pages, folders, multi-tab browsing, and isolated WebView sessions.

## 为什么做这个项目

普通浏览器书签适合“收藏”，但不擅长高频站点的手机化组织。PocketWebShell 关注的是更接近 Launcher 的使用方式：

- 添加后直接出现在桌面网格；
- 图标尺寸和页容量稳定，不因远程图片改变布局；
- 长按后由独立 DragLayer 跟随手指，原位置保留占位；
- 普通区域松手重排，中心悬停合并文件夹，边缘悬停跨页；
- 每个站点保留自己的显示和运行策略。

## 功能

- **网站添加**：URL 规范化、HTML 元数据解析、多来源图标候选与保存前编辑。
- **本地 HTML**：自绘选择页，可从下载、文档和常见聊天目录导入离线网页。
- **外部打开**：微信或文件管理器可用玄览打开 HTML / Markdown；同一路径会回到已有标签或主屏应用。Markdown 全屏站点壳加悬浮球，使用文档图标；本地 HTML 使用代码块图标。
- **手机桌面**：可配置行列、图标大小、圆角、标题和页码。
- **稳定分页**：按 `rows × columns` 固定容量分页；满页时“添加”入口自动进入新页。
- **Launcher 式拖动**：独立浮层、触点 registration point、触觉反馈、重排、文件夹热点和边缘翻页。
- **多标签浏览**：地址栏、返回、前进、刷新、新建标签和标签切换器；杀进程后标签条仍在。历史按时间分组、可搜索。
- **站点壳**：从主屏打开的网站带可拖动辅助球；新窗口可跳到浏览页或覆盖当前应用。
- **多会话 WebView**：站点配置、WebView 池、Profile 兼容和本地资源加载。
- **系统状态联动**：通知运行时权限、电池优化白名单状态和前台服务开关。
- **检查更新**：设置页对照 GitHub 最新正式 Release 判断版本；有更新时确认后再打开 APK 下载链接。不自建更新服务器。

## 网页顶部避让

在「我的 → 浏览体验 → 网页顶部避让」选择：

- **自动（默认）**：按实际系统安全区补足剩余距离，系统或父容器已经避让时不再多加一份。
- **强制避让**：始终为状态栏与顶部挖孔保留位置。
- **强制不避让**：取消应用额外的网页顶部边距。页面内容可能靠近状态栏或挖孔，网站自身设计的留白仍会保留。

设置立即应用到网页会话，无需主动刷新，关闭应用后仍会记住选择。它作用于站点壳和浏览标签的网页内容；浏览地址栏、原生页面与悬浮控件继续使用正常安全区。自动模式依据窗口布局，不按手机品牌硬编码规则，也不承诺识别任意网站的固定留白。

## 界面

| 主屏 | 设置 |
|---|---|
| ![主屏](docs/verification/0.1.47/home-light.png) | ![设置页](docs/verification/0.1.47/settings.png) |

桌面、玻璃 Dock、文件夹、菜单和功能页为 iOS 风格的原生 Compose 呈现。上图为 0.1.47 在 Android 15 模拟器中添加 GitHub、Wikipedia、YouTube 后的真实界面。设计边界见 [docs/DESIGN.md](docs/DESIGN.md)。

下方为桌面拖拽机制与文件夹合并的真实交互界面（独立 DragLayer 浮层跟随手指，原位置保留占位，底部为 iOS 风格悬浮毛玻璃 Dock）：

| 独立拖动浮层 | 文件夹合并结果 |
|---|---|
| ![拖动中网格保持不变](docs/verification/webshell-drag-armed.png) | ![松手后创建文件夹](docs/verification/webshell-drag-fixed-result.png) |

## 架构

```text
app/                 应用壳、Navigation 3、底部导航、会话与前台服务控制
core/model/          跨模块领域模型
core/data/           Room、DataStore、Repository 与持久化设置
core/designsystem/   iOS 风格 token、Haze 材质、菜单与原生组件
core/webengine/      ShellWebView、池化、站点配置、Profile 与资源加载
feature/home/        固定桌面、分页、文件夹与 DragLayer
feature/add/         URL、元数据、图标候选、本地 HTML 选择
feature/browser/     多标签浏览器与标签切换器
feature/viewer/      外部 VIEW/SEND 的 HTML/Markdown 解析与策略
feature/me/          桌面、通知、电池、后台运行、会话设置和检查更新
```

状态和持久化遵循单向数据流：Composable 负责呈现与事件，ViewModel 暴露 `StateFlow`，Repository 负责 Room/DataStore，平台对象和 WebView 生命周期留在专用宿主与控制器中。

## 环境要求

- JDK 17
- Android SDK 37
- Android 10 / API 29 或更高
- Windows、macOS 或 Linux；仓库自带 Gradle Wrapper

主要版本：AGP 9.3.2、Kotlin 2.4.10、Jetpack Compose、Room 2.8.4、DataStore 1.2.1、Hilt 2.60.1、AndroidX WebKit 1.17.0。

## 快速开始

```powershell
git clone https://github.com/AIMFllyYS/PocketWebShell.git
cd PocketWebShell
.\gradlew.bat :app:assembleDebug
```

macOS / Linux：

```bash
./gradlew :app:assembleDebug
```

Gradle 先把 Debug APK 写到 `app/build/outputs/apk/debug/app-debug.apk`。凡交付给用户试装的 debug 包，**必须**再归档到本地 `dist/`（该目录已被 gitignore，不进源码库）：

```text
dist/PocketWebShell-<versionName>-debug.apk
dist/PocketWebShell-<versionName>-debug.apk.sha256
```

例如 `0.1.64` → `dist/PocketWebShell-0.1.64-debug.apk`。正式签名包仍是 `dist/PocketWebShell-v<versionName>.apk`（带 `v`、无 `-debug`），二者不要混名。debug 包禁止作为 GitHub Release 资产。

## 测试

提交前的最小验证：

```powershell
.\gradlew.bat :feature:home:testDebugUnitTest :feature:add:testDebugUnitTest :app:assembleDebug
```

修改 WebView、会话、设置或应用壳时，执行完整单元测试和构建：

```powershell
.\gradlew.bat testDebugUnitTest :app:assembleDebug
```

更详细的按模块验证矩阵见 [AGENTS.md](AGENTS.md)。

## 安装 Release

从 [GitHub Releases](https://github.com/AIMFllyYS/PocketWebShell/releases) 下载：

- `PocketWebShell-vX.Y.Z.apk`：使用项目长期发布证书签名的安装包；
- `PocketWebShell-vX.Y.Z.apk.sha256`：SHA-256 摘要；
- `PocketWebShell-release-cert.pem`：用于核对签名者的公开证书，不包含私钥。

维护者签名流程见 [docs/RELEASE.md](docs/RELEASE.md)。密钥和密码永远不进入仓库。

## 分支与贡献

- `main`：稳定、可发布分支；Release 标签只从这里创建。
- `dev`：日常集成分支。
- 功能分支：从 `dev` 创建，命名为 `feat/<topic>`、`fix/<topic>`、`refactor/<topic>`、`test/<topic>` 或 `docs/<topic>`。
- 提交采用 [Conventional Commits](https://www.conventionalcommits.org/)。

贡献流程、变更范围和 PR 检查清单见 [CONTRIBUTING.md](CONTRIBUTING.md)。编码代理和自动化工具必须同时遵守 [AGENTS.md](AGENTS.md)。

## 后台运行的边界

“后台保活”表示在站点开关和全局开关同时开启时使用 Android 前台服务，尽可能维持进程。它不能绕过 Doze、厂商省电策略、低内存回收或网页自身的后台节流。通知权限、前台服务通知和电池优化白名单仍由系统及用户控制。

## 项目记录

- [CHANGELOG.md](CHANGELOG.md)：版本变更。
- [PROJECT_ANALYSIS.md](PROJECT_ANALYSIS.md)：四个早期实现的系统比较、布局根因和整合决策。
- [SECURITY.md](SECURITY.md)：漏洞报告与 WebView 安全边界。
- [docs/RELEASE.md](docs/RELEASE.md)：签名、验签和 GitHub Release 流程。
- [docs/WEBSITE.md](docs/WEBSITE.md)：官网内容同步清单。
- [docs/OPS.md](docs/OPS.md)：正式发布后的打包、GitHub Release、官网 zip 上传与冒烟。
- [docs/README.md](docs/README.md)：文档索引，区分规范、运行手册和历史记录。
- [docs/CODING-STANDARDS.md](docs/CODING-STANDARDS.md)：模块方向、文件拆分和死代码。
- [docs/VERSIONING.md](docs/VERSIONING.md)：版本号与 debug 先行。
- [docs/PERFORMANCE.md](docs/PERFORMANCE.md)：模糊、手势和图片预算。
- [docs/WEB-TOP-INSETS.md](docs/WEB-TOP-INSETS.md)：网页顶部避让的三种模式。
- [docs/OPEN-SOURCE.md](docs/OPEN-SOURCE.md)：校园开源说明、copyleft 含义与贡献入口。
- [docs/LICENSE-AUDIT.md](docs/LICENSE-AUDIT.md)：第三方依赖许可证兼容审计与 CycloneDX SBOM 说明。
- [docs/EVALUATION.md](docs/EVALUATION.md)：评审核验与 5 分钟复现指南（构建、验签与核心源码索引）。
- [docs/legal/PRIVACY.md](docs/legal/PRIVACY.md) / [docs/legal/TERMS.md](docs/legal/TERMS.md)：个人信息处理规则与使用说明。

## License

自 0.1.64 起为 [GNU GPL 3.0 或后续版本](LICENSE)（SPDX：`GPL-3.0-or-later`）。分发修改版时必须按同样条件提供对应源码。0.1.63 及更早的正式版曾以 Apache-2.0 发布。
