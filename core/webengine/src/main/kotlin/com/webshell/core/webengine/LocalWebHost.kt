package com.webshell.core.webengine

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.net.URLConnection
import java.security.MessageDigest
import java.util.Locale

/**
 * 本地 HTML 宿主：把打包在 assets 以及用户导入到内部存储的 HTML 以真实 https 源提供，
 * 解决 file:// 的 CORS/ServiceWorker 限制，并按应用 ID 分配独立子域 Origin，
 * 避免不可信外部临时 HTML（`tmp-*`）与已保存本地应用（`app-*`）共享 `localStorage`/`IndexedDB`/`CacheStorage`。
 *
 * URL 形如：
 * - `https://appassets.androidplatform.net/assets/<path>`（打包资源）
 * - `https://<originLabel>.local.appassets.androidplatform.net/local/<appId>/<path>`（按应用隔离的本地应用）
 */
object LocalWebHost {

    const val HOST: String = "appassets.androidplatform.net"
    const val LOCAL_HOST_SUFFIX: String = ".local.appassets.androidplatform.net"
    const val ASSET_PREFIX: String = "/assets/"

    /** 导入的本地应用挂载在各自隔离域名的 /local/ 前缀下 */
    const val LOCAL_PREFIX: String = "/local/"

    /** 导入文件在内部存储中的根目录名（filesDir/localapps/<appId>/...） */
    const val LOCAL_APPS_DIR: String = "localapps"

    /** 本地导入应用的虚拟 scheme（持久化层使用，渲染时映射到独立子域的 LOCAL_PREFIX） */
    const val LOCAL_SCHEME: String = "local"

    private val DNS_SAFE_LABEL = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")

    /**
     * Deterministic RFC-1123 subdomain host for [appId], isolating every imported
     * app and temporary `tmp-*` document into its own WebView Origin.
     */
    fun localOriginHost(appId: String): String {
        val candidate = appId.lowercase(Locale.ROOT)
        val label = if (candidate == appId && DNS_SAFE_LABEL.matches(candidate)) {
            candidate
        } else {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(appId.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(32)
            "app-$digest"
        }
        return "$label$LOCAL_HOST_SUFFIX"
    }

    /** True for the packaged assets apex host or any isolated local-app subdomain. */
    fun isLocalHost(host: String?): Boolean {
        val normalized = host?.lowercase(Locale.ROOT) ?: return false
        if (normalized == HOST) return true
        if (!normalized.endsWith(LOCAL_HOST_SUFFIX)) return false
        val label = normalized.removeSuffix(LOCAL_HOST_SUFFIX)
        return label.isNotEmpty() && '.' !in label
    }

    /** True only for isolated per-app local subdomain hosts (`*.local.appassets.androidplatform.net`). */
    fun isIsolatedLocalAppHost(host: String?): Boolean {
        val normalized = host?.lowercase(Locale.ROOT) ?: return false
        if (!normalized.endsWith(LOCAL_HOST_SUFFIX)) return false
        val label = normalized.removeSuffix(LOCAL_HOST_SUFFIX)
        return label.isNotEmpty() && '.' !in label
    }

    /**
     * Build a loader for packaged `/assets/` on [HOST].
     */
    fun createAssetsLoader(context: Context): WebViewAssetLoader =
        WebViewAssetLoader.Builder()
            .setDomain(HOST)
            .addPathHandler(ASSET_PREFIX, WebViewAssetLoader.AssetsPathHandler(context))
            .build()

    /**
     * Build an origin-isolated loader for one imported local app session.
     * Returns null when [allowedLocalAppId] is null or unsafe.
     */
    fun createLocalAppLoader(context: Context, allowedLocalAppId: String?): WebViewAssetLoader? {
        val safeId = allowedLocalAppId?.takeIf { isSafeSegment(it) } ?: return null
        return WebViewAssetLoader.Builder()
            .setDomain(localOriginHost(safeId))
            .addPathHandler(LOCAL_PREFIX, LocalAppPathHandler(context, safeId))
            .build()
    }

    /** Legacy single-loader entry point kept for callers/tests referencing packaged assets. */
    fun createLoader(context: Context, allowedLocalAppId: String? = null): WebViewAssetLoader =
        createLocalAppLoader(context, allowedLocalAppId) ?: createAssetsLoader(context)

    fun isLocalUrl(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme.equals("https", ignoreCase = true) && isLocalHost(uri.host) &&
            uri.userInfo == null && uri.port == -1
    }.getOrDefault(false)

    /**
     * Return the imported app id encoded by an isolated AssetLoader URL, only when:
     * 1. the host strictly matches [localOriginHost] for that [appId], and
     * 2. the encoded relative path passes traversal and control-character checks.
     */
    fun localAppIdFromHttpsUrl(url: String): String? = runCatching {
        val uri = URI(url)
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            uri.userInfo != null || uri.port != -1
        ) return@runCatching null
        val encodedPath = uri.rawPath ?: return@runCatching null
        if (!encodedPath.startsWith(LOCAL_PREFIX)) return@runCatching null
        val clean = encodedPath.removePrefix(LOCAL_PREFIX).trimStart('/')
        val separator = clean.indexOf('/')
        if (separator <= 0 || separator == clean.lastIndex) return@runCatching null
        val appId = clean.substring(0, separator)
        val relative = clean.substring(separator + 1)
        if (!isSafeLocalPath(appId, relative)) return@runCatching null
        if (!uri.host.equals(localOriginHost(appId), ignoreCase = true)) return@runCatching null
        appId
    }.getOrNull()

    /**
     * Check both the isolated host/path shape and the session's directory capability.
     * `/assets/…` on [HOST] is a packaged resource and is not tied to an imported app;
     * `/local/…` requires an exact isolated subdomain + app-id match, and subresources
     * require the current top document to belong to the very same imported app.
     */
    fun isAllowedLocalUrl(
        url: String,
        allowedLocalAppId: String?,
        isMainFrame: Boolean = true,
        documentUrl: String? = null,
    ): Boolean {
        if (!isLocalUrl(url)) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val path = uri.rawPath.orEmpty()
        if (uri.host.equals(HOST, ignoreCase = true)) {
            return path.startsWith(ASSET_PREFIX)
        }
        val requestedAppId = localAppIdFromHttpsUrl(url) ?: return false
        if (allowedLocalAppId == null || requestedAppId != allowedLocalAppId) return false
        if (isMainFrame) return true
        return documentUrl != null && localAppIdFromHttpsUrl(documentUrl) == allowedLocalAppId
    }

    /**
     * 持久化层的本地应用 URL：local://<appId>/index.html
     * 渲染层（M4/M5）需先经 [toHttpsUrl] 映射为按应用隔离的 AssetLoader https 地址。
     */
    fun buildLocalAppUrl(appId: String, fileName: String = "index.html"): String {
        require(isSafeLocalPath(appId, fileName)) { "Unsafe local app path" }
        val encodedPath = fileName.trimStart('/').split('/').joinToString("/") { encodePathSegment(it) }
        return "$LOCAL_SCHEME://${encodePathSegment(appId)}/$encodedPath"
    }

    fun isLocalAppUrl(url: String): Boolean =
        url.regionMatches(0, "$LOCAL_SCHEME://", 0, "$LOCAL_SCHEME://".length, ignoreCase = true)

    /** local://<appId>/<file> → https://<originLabel>.local.appassets.androidplatform.net/local/<appId>/<file> */
    fun toHttpsUrl(url: String): String {
        if (!isLocalAppUrl(url)) return url
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val appId = uri.host ?: return url
        val rawPath = uri.rawPath ?: return url
        val relative = rawPath.trimStart('/')
        if (!isSafeLocalPath(appId, relative) || relative.isBlank()) return url
        return buildString {
            append("https://${localOriginHost(appId)}$LOCAL_PREFIX$appId/")
            append(relative)
            uri.rawQuery?.let { append('?').append(it) }
            uri.rawFragment?.let { append('#').append(it) }
        }
    }

    /** 导入应用在内部存储中的目录 */
    fun localAppDir(context: Context, appId: String): File =
        File(File(context.filesDir, LOCAL_APPS_DIR), appId)

    /** Pure boundary check shared by tests and the path handler. */
    fun isSafeLocalPath(appId: String, path: String): Boolean {
        if (appId.isBlank() || !isSafeSegment(appId)) return false
        val clean = path.trimStart('/')
        val parts = clean.split('/')
        return parts.isNotEmpty() && parts.none { !isSafeSegment(it) }
    }

    private fun isSafeSegment(segment: String): Boolean {
        if (segment.isEmpty()) return false
        val decoded = runCatching {
            java.net.URLDecoder.decode(segment, Charsets.UTF_8.name())
        }.getOrDefault(segment)
        return decoded != "." && decoded != ".." &&
            decoded.none { it == '/' || it == '\\' || it.isISOControl() }
    }

    private fun encodePathSegment(segment: String): String =
        java.net.URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")

    /**
     * Stream a local file without buffering it into a [ByteArray].
     * Adds defensive response headers so cross-origin embeds cannot read or frame
     * local app files.
     */
    internal fun serveLocalAppFile(file: File): LocalAppFileServe? {
        if (!file.isFile) return null
        val mime = URLConnection.guessContentTypeFromName(file.name) ?: "application/octet-stream"
        val encoding = if (
            mime.startsWith("text/") || mime == "application/javascript" || mime == "application/json"
        ) "UTF-8" else null
        val contentType = if (encoding != null) "$mime; charset=$encoding" else mime
        val headers = mapOf(
            "Content-Length" to file.length().toString(),
            "Content-Type" to contentType,
            "Cross-Origin-Resource-Policy" to "same-origin",
            "X-Frame-Options" to "SAMEORIGIN",
            "X-Content-Type-Options" to "nosniff",
        )
        return runCatching {
            LocalAppFileServe(
                mimeType = mime,
                encoding = encoding,
                statusCode = 200,
                reasonPhrase = "OK",
                headers = headers,
                data = FileInputStream(file),
            )
        }.getOrNull()
    }

    internal data class LocalAppFileServe(
        val mimeType: String,
        val encoding: String?,
        val statusCode: Int,
        val reasonPhrase: String,
        val headers: Map<String, String>,
        val data: java.io.InputStream,
    )

    private class LocalAppPathHandler(
        context: Context,
        allowedLocalAppId: String?,
    ) : WebViewAssetLoader.PathHandler {
        private val root = File(context.filesDir, LOCAL_APPS_DIR).canonicalFile
        private val allowedAppId = allowedLocalAppId?.takeIf { isSafeSegment(it) }

        override fun handle(path: String): WebResourceResponse? {
            val clean = path.trimStart('/')
            val appId = clean.substringBefore('/', missingDelimiterValue = "")
            val relative = clean.substringAfter('/', missingDelimiterValue = "")
            if (allowedAppId == null || appId != allowedAppId) return null
            if (!isSafeLocalPath(appId, relative) || relative.isBlank()) return null
            val appRoot = File(root, appId).canonicalFile
            if (!isWithin(appRoot, root)) return null
            val target = File(appRoot, relative).canonicalFile
            if (!isWithin(target, appRoot) || !target.isFile) return null
            val serve = serveLocalAppFile(target) ?: return null
            return runCatching {
                WebResourceResponse(
                    serve.mimeType,
                    serve.encoding,
                    serve.statusCode,
                    serve.reasonPhrase,
                    serve.headers,
                    serve.data,
                )
            }.getOrElse {
                runCatching { serve.data.close() }
                null
            }
        }

        private fun isWithin(child: File, parent: File): Boolean {
            val prefix = parent.path + File.separator
            return child.path == parent.path || child.path.startsWith(prefix)
        }
    }
}
