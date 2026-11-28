package com.webshell.feature.browser

import android.graphics.Bitmap
import com.webshell.core.data.IncomingSourceKey

enum class BrowserTabKind { WEB, INCOMING_HTML, INCOMING_MARKDOWN }

/** Immutable per-tab values; thumbnail snapshots remain memory-only, never persisted. */
data class BrowserTab(
    val tabId: String,
    val title: String,
    val url: String,
    /** Canonical WebViewPool id. Never reconstruct this from [tabId] with a prefix. */
    val sessionId: String = "browser-$tabId",
    /**
     * User-opened tabs may load [url] when the renderer is still blank.
     * Window-adopted renderers must not — that would replace the popup with
     * the opener or a guessed hit-test URL.
     */
    val restoreStartUrlIfBlank: Boolean = true,
    val thumbnail: Bitmap? = null,
    val iconPath: String? = null,
    val progress: Int = 0,
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val loadError: BrowserLoadError? = null,
    val kind: BrowserTabKind = BrowserTabKind.WEB,
    /** Display-only local path for incoming files; never a WebView URL. */
    val displayPath: String? = null,
    val markdownContent: String? = null,
    val localAppId: String? = null,
    /** Normalized incoming identity; never a WebView URL. */
    val sourceKey: String? = null,
) {
    fun isStillOnLocalDocument(): Boolean = when (kind) {
        BrowserTabKind.WEB -> false
        BrowserTabKind.INCOMING_MARKDOWN -> true
        BrowserTabKind.INCOMING_HTML ->
            localAppId != null && (
                com.webshell.core.webengine.LocalWebHost.localAppIdFromHttpsUrl(url) == localAppId ||
                    url.startsWith("${com.webshell.core.webengine.LocalWebHost.LOCAL_SCHEME}://$localAppId/", ignoreCase = true)
                )
    }

    fun addressChrome(): String = if (kind == BrowserTabKind.WEB || !isStillOnLocalDocument()) {
        url.takeUnless { it.isBlank() || it == "about:blank" }.orEmpty()
    } else {
        IncomingSourceKey.addressLabel(displayPath, title, url)
    }

    fun secondaryLabel(): String = if (isStillOnLocalDocument()) {
        displayPath?.takeIf { it.isNotBlank() } ?: url.stripScheme()
    } else {
        url.stripScheme()
    }

    fun canBookmark(): Boolean =
        (kind == BrowserTabKind.WEB || !isStillOnLocalDocument()) &&
            url.isNotBlank() &&
            url != "about:blank" &&
            !isIncomingAssetUrl(url) &&
            !com.webshell.core.webengine.LocalWebHost.isLocalUrl(url)

    fun canMakeApp(): Boolean = when {
        kind == BrowserTabKind.WEB || !isStillOnLocalDocument() -> canBookmark() && runCatching {
            val uri = java.net.URI(url)
            uri.scheme.lowercase() in setOf("http", "https") && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
        else -> localAppId != null
    }

    fun canEditAddress(): Boolean = kind == BrowserTabKind.WEB || !isStillOnLocalDocument()
}

enum class BrowserLoadError { NETWORK, INSECURE_HTTP, RENDERER_RECOVERING }

data class FindState(
    val visible: Boolean = false,
    val query: String = "",
    val active: Int = 0,
    val total: Int = 0,
)

/** Feature views and catalog don't consume Room entities or a ViewModel. */
data class BrowserSavedPage(
    val id: Long,
    val title: String,
    val url: String,
    val iconUrl: String? = null,
    val visitedAt: Long = 0L,
)
