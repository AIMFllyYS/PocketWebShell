package com.webshell.core.webengine

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader

/** 每个引擎实例持有打包资源与按应用隔离的本地 AssetLoader（轻对象，可复用） */
class WebViewAssetLoaderHolder(context: Context, allowedLocalAppId: String?) {
    val assetsLoader: WebViewAssetLoader = LocalWebHost.createAssetsLoader(context)
    val localAppLoader: WebViewAssetLoader? = LocalWebHost.createLocalAppLoader(context, allowedLocalAppId)

    /** Kept for backward compatibility; prefer [shouldInterceptRequest]. */
    val loader: WebViewAssetLoader get() = localAppLoader ?: assetsLoader

    fun shouldInterceptRequest(uri: Uri): WebResourceResponse? {
        val host = uri.host ?: return null
        return if (host.equals(LocalWebHost.HOST, ignoreCase = true)) {
            assetsLoader.shouldInterceptRequest(uri)
        } else {
            localAppLoader?.shouldInterceptRequest(uri)
        }
    }
}
