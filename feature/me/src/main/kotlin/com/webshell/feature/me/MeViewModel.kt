package com.webshell.feature.me

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webshell.core.data.HomeSettings
import com.webshell.core.data.SettingsRepository
import com.webshell.core.data.update.AppUpdateChecker
import com.webshell.core.data.update.AppUpdateResult
import com.webshell.core.model.AppLog
import com.webshell.core.webengine.KeepAliveRegistry
import com.webshell.core.webengine.WebViewCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data object UpToDate : UpdateCheckState()
    data class Available(val version: String) : UpdateCheckState()
    data object Failed : UpdateCheckState()
}

data class UpdateOffer(
    val installed: String,
    val latest: String,
    val notes: String,
    val downloadUrl: String,
)

sealed class UpdatePrompt {
    data class UpToDate(val version: String) : UpdatePrompt()
    data class Available(val offer: UpdateOffer) : UpdatePrompt()
    data object Failed : UpdatePrompt()
}

data class MeUiState(
    val batteryWhitelisted: Boolean = false,
    val runningSessions: List<KeepAliveRegistry.Entry> = emptyList(),
    val capabilities: WebViewCapabilities.Snapshot = WebViewCapabilities.snapshot(),
    val oemHint: String = oemHintFor(Build.MANUFACTURER),
    val updateCheck: UpdateCheckState = UpdateCheckState.Idle,
    val updatePrompt: UpdatePrompt? = null,
)

private fun oemHintFor(manufacturer: String): String {
    val m = manufacturer.lowercase()
    return when {
        m.contains("xiaomi") || m.contains("redmi") ->
            "小米/红米：请在 系统设置→应用管理→玄览 中开启「自启动」，并在最近任务里下拉锁定本应用。"
        m.contains("huawei") || m.contains("honor") ->
            "华为/荣耀：请在 设置→电池→启动管理 中允许自启动与后台运行。"
        m.contains("oppo") || m.contains("realme") || m.contains("oneplus") ->
            "OPPO/一加：请在 设置→电池→更多设置 中允许完全后台行为，并锁定最近任务。"
        m.contains("vivo") || m.contains("iqoo") ->
            "vivo/iQOO：请在 设置→电池→后台功耗管理 中允许后台高耗电。"
        m.contains("samsung") ->
            "三星：如遇后台受限，请在 设置→电池→后台使用限制 中将本应用移出休眠。"
        else -> "如遇后台被清理，请在系统设置中将本应用加入电池优化豁免/自启动名单。"
    }
}

@HiltViewModel
class MeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val updateChecker: AppUpdateChecker,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val settings: StateFlow<HomeSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeSettings())

    private val _uiState = MutableStateFlow(MeUiState())
    val uiState: StateFlow<MeUiState> = _uiState.asStateFlow()

    private val _fontSaveState = MutableStateFlow(FontSaveState.Idle)
    val fontSaveState: StateFlow<FontSaveState> = _fontSaveState.asStateFlow()

    private val installedVersion: String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            .orEmpty()

    private var lastOffer: UpdateOffer? = null

    fun resetFontSaveState() { _fontSaveState.value = FontSaveState.Idle }

    fun previewUpdatePrompt(offer: UpdateOffer? = null) {
        val sampleOffer = offer ?: UpdateOffer(
            installed = installedVersion.ifBlank { "0.1.56" },
            latest = "0.1.57",
            notes = """
                # 玄览 PocketWebShell 0.1.57

                本次更新针对版本更新弹窗体验进行了系统性重构，全面支持 Markdown 富文本原生排版与卡片内自适应安全平滑滚动。

                ### 核心改进

                - **Markdown 富文本原生渲染**：多级标题、粗体强调、行内代码与项目清单层级分明，视觉表现精美。
                - **卡片自适应上下安全滚动**：顶部标头与底部双按钮固定，中间内容区随屏幕自适应约束宽度，支持流畅上下滚动不越界。
                - **完整 Release 说明提取**：解除 400 字符限制，完整呈现版本更新公告。

                ### 渲染与性能

                - 开屏零重组绘制管线（`drawWithCache`）与 GPU 硬件加速；
                - 120fps 全程丝滑无感淡入主界面。

                欢迎在 GitHub Releases 下载体验！
            """.trimIndent(),
            downloadUrl = "https://github.com/AIMFllyYS/PocketWebShell/releases/tag/v0.1.57",
        )
        _uiState.value = _uiState.value.copy(
            updatePrompt = UpdatePrompt.Available(sampleOffer),
        )
    }

    fun checkForUpdate() {
        val current = _uiState.value
        if (current.updateCheck == UpdateCheckState.Checking) return
        val offer = lastOffer
        if (current.updateCheck is UpdateCheckState.Available && offer != null) {
            _uiState.value = current.copy(updatePrompt = UpdatePrompt.Available(offer))
            return
        }
        _uiState.value = current.copy(updateCheck = UpdateCheckState.Checking, updatePrompt = null)
        viewModelScope.launch {
            when (val result = updateChecker.check(installedVersion)) {
                is AppUpdateResult.UpToDate -> {
                    lastOffer = null
                    _uiState.value = _uiState.value.copy(
                        updateCheck = UpdateCheckState.UpToDate,
                        updatePrompt = UpdatePrompt.UpToDate(result.installed),
                    )
                    AppLog.log("me", "检查更新：已是最新版本")
                }
                is AppUpdateResult.Available -> {
                    val offer = UpdateOffer(
                        installed = result.installed,
                        latest = result.release.versionName,
                        notes = result.release.notesMarkdown.ifBlank { result.release.notesExcerpt },
                        downloadUrl = result.release.downloadUrl,
                    )
                    lastOffer = offer
                    _uiState.value = _uiState.value.copy(
                        updateCheck = UpdateCheckState.Available(offer.latest),
                        updatePrompt = UpdatePrompt.Available(offer),
                    )
                    AppLog.log("me", "检查更新：发现新版本")
                }
                AppUpdateResult.Failed -> {
                    lastOffer = null
                    _uiState.value = _uiState.value.copy(
                        updateCheck = UpdateCheckState.Failed,
                        updatePrompt = UpdatePrompt.Failed,
                    )
                    AppLog.warn("me", "检查更新失败")
                }
            }
        }
    }

    fun dismissUpdatePrompt() {
        _uiState.value = _uiState.value.copy(updatePrompt = null)
    }

    fun setAppTypography(fontFamily: String, scalePercent: Int) {
        if (_fontSaveState.value == FontSaveState.Saving) return
        _fontSaveState.value = FontSaveState.Saving
        viewModelScope.launch {
            try {
                settingsRepository.setAppTypography(fontFamily, scalePercent)
                _fontSaveState.value = FontSaveState.Saved
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _fontSaveState.value = FontSaveState.Failed
            }
        }
    }

    fun setBrowserAutoCollapse(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setBrowserAutoCollapse(enabled)
    }

    internal fun onLayoutAction(action: LayoutSettingAction) {
        when (action) {
            is LayoutSettingAction.Columns -> setColumns(action.value)
            is LayoutSettingAction.Rows -> setRows(action.value)
            is LayoutSettingAction.ScrollMode -> setHomeScrollMode(action.value)
            is LayoutSettingAction.AutoArrange -> setAutoArrangeHome(action.value)
            is LayoutSettingAction.AllAppsEntry -> setAllAppsEntryVisible(action.value)
            is LayoutSettingAction.IconSize -> setIconSize(action.value)
            is LayoutSettingAction.IconCorner -> setIconCorner(action.value)
            is LayoutSettingAction.Labels -> setShowLabels(action.value)
            is LayoutSettingAction.PageIndicator -> setShowPageIndicator(action.value)
        }
    }

    fun setColumns(value: Int) = viewModelScope.launch { settingsRepository.setGridColumns(value) }

    fun setRows(value: Int) = viewModelScope.launch { settingsRepository.setGridRows(value) }

    fun setIconSize(value: Int) = viewModelScope.launch { settingsRepository.setIconSizeDp(value) }

    fun setIconCorner(value: Int) = viewModelScope.launch {
        settingsRepository.setIconCornerRadiusPercent(value)
    }

    fun setShowLabels(value: Boolean) = viewModelScope.launch {
        settingsRepository.setShowLabels(value)
    }

    fun setShowPageIndicator(value: Boolean) = viewModelScope.launch {
        settingsRepository.setShowPageIndicator(value)
    }

    fun setAutoArrangeHome(value: Boolean) = viewModelScope.launch {
        settingsRepository.setAutoArrangeHome(value)
    }

    fun setHomeScrollMode(mode: String) = viewModelScope.launch {
        settingsRepository.setHomeScrollMode(mode)
    }

    fun setAllAppsEntryVisible(value: Boolean) = viewModelScope.launch {
        settingsRepository.setAllAppsEntryVisible(value)
    }

    fun setKeepAliveServiceEnabled(value: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepAliveServiceEnabled(value) }
        AppLog.log("me", "增强保活${if (value) "开启" else "关闭"}")
    }

    fun refreshBatteryState(whitelisted: Boolean) {
        _uiState.value = _uiState.value.copy(batteryWhitelisted = whitelisted)
    }

    fun stopSession(sessionId: String) = stopSessions(listOf(sessionId))

    fun stopSessions(sessionIds: List<String>) {
        if (sessionIds.isEmpty()) return
        sessionIds.forEach(KeepAliveRegistry::unregister)
        _uiState.value = _uiState.value.copy(runningSessions = KeepAliveRegistry.entries)
        AppLog.log("me", "结束后台会话 ${sessionIds.size} 个")
    }

    fun setPullToRefreshEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setPullToRefreshEnabled(enabled)
    }

    fun setWebTopInsetMode(mode: com.webshell.core.model.WebTopInsetMode) = viewModelScope.launch {
        settingsRepository.setWebTopInsetMode(mode)
    }

    fun setForceEnableZoomEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setForceEnableZoomEnabled(enabled)
    }

    fun setSiteShellOrbEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setSiteShellOrbEnabled(enabled)
    }

    fun setDownloadCapsuleEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setDownloadCapsuleEnabled(enabled)
    }

    fun setSiteShellNewWindowAdopt(adopt: Boolean) = viewModelScope.launch {
        settingsRepository.setSiteShellNewWindowPolicy(
            if (adopt) {
                com.webshell.core.data.SITE_SHELL_NEW_WINDOW_ADOPT
            } else {
                com.webshell.core.data.SITE_SHELL_NEW_WINDOW_REPLACE
            },
        )
    }

    fun refreshSessions() {
        _uiState.value = _uiState.value.copy(runningSessions = KeepAliveRegistry.entries)
    }

    fun setThemeMode(mode: String) = viewModelScope.launch {
        settingsRepository.setThemeMode(mode)
        AppLog.log("me", "主题切换：$mode")
    }

    fun setTransitionStyle(style: String) = viewModelScope.launch {
        settingsRepository.setTransitionStyle(style)
        AppLog.log("me", "页面切换动效：$style")
    }

    /** 把用户挑选的照片有界复制到应用私有目录，校验为有效光栅图后持久化路径（IO 在后台线程）。 */
    fun setPhotoWallpaper(uri: Uri) = viewModelScope.launch {
        val path = withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "wallpaper").apply { mkdirs() }
            val target = File(dir, "wallpaper_${System.currentTimeMillis()}.jpg")
            try {
                val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
                var copied = 0L
                val maxBytes = 20L * 1024L * 1024L
                input.use { source ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val n = source.read(buffer)
                            if (n < 0) break
                            copied += n
                            if (copied > maxBytes) {
                                target.delete()
                                return@withContext null
                            }
                            output.write(buffer, 0, n)
                        }
                    }
                }
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(target.absolutePath, bounds)
                val pixels = bounds.outWidth.toLong() * bounds.outHeight.toLong()
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || pixels > 100_000_000L) {
                    target.delete()
                    return@withContext null
                }
                // 只保留当前壁纸，避免私有目录无限增长
                dir.listFiles()?.forEach { if (it.absolutePath != target.absolutePath) it.delete() }
                target.absolutePath
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                target.delete()
                throw cancelled
            } catch (_: Exception) {
                target.delete()
                null
            }
        } ?: return@launch
        settingsRepository.setPhotoWallpaperPath(path)
        settingsRepository.setThemeMode(com.webshell.core.data.THEME_MODE_PHOTO)
    }
}
