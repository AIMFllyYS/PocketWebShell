package com.webshell.core.webengine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import java.net.URI

/**
 * Pure intent-URI policy checks separated from Android [Intent] parsing so they
 * can be exhaustively unit-tested on the JVM without Robolectric.
 */
object SafeIntentUriPolicy {
    private val BLOCKED_DATA_SCHEMES = setOf(
        "file", "content", "javascript", "data", "intent", "local", "about",
    )

    fun isAllowedAction(action: String?): Boolean =
        action == null || action == Intent.ACTION_VIEW

    fun isAllowedDataScheme(scheme: String?): Boolean {
        val normalized = scheme?.trim()?.lowercase() ?: return true
        return normalized.isNotEmpty() && normalized !in BLOCKED_DATA_SCHEMES
    }

    /**
     * An external web page must never bounce an `intent://` back into
     * PocketWebShell itself (e.g. triggering `MainActivity`'s incoming file
     * viewer). Reject when no external package handles the intent, or when the
     * only resolved targets belong to [selfPackageName].
     */
    fun hasSafeExternalTarget(resolvedPackages: List<String>, selfPackageName: String): Boolean {
        if (resolvedPackages.isEmpty()) return false
        return resolvedPackages.none { it.equals(selfPackageName, ignoreCase = true) }
    }

    fun schemeOfRawUrl(raw: String): String? =
        runCatching { URI(raw.trim()).scheme?.lowercase() }.getOrNull()
}

/**
 * Shared hardened `intent://` and external-URI builder used by both
 * [ShellWebView] and `BrowserScreen` so address-bar and in-page links enforce
 * identical invariants:
 * - No explicit `component`, `selector`, or `package`.
 * - `ACTION_VIEW` (or unspecified) only; forces [Intent.CATEGORY_BROWSABLE].
 * - Rejects internal/local data schemes (`file:`, `content:`, `javascript:`, `data:`, `intent:`, `local:`).
 * - Strips all four `FLAG_GRANT_*_URI_PERMISSION` flags, clears `clipData`, and rejects nested [Intent] extras.
 * - Rejects targets that resolve back to this application's own package.
 */
object SafeIntentUriParser {
    private const val URI_GRANT_FLAGS =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

    fun parseExternalIntentOrNull(context: Context, rawUrl: String): Intent? = runCatching {
        val trimmed = rawUrl.trim()
        val intent = if (trimmed.startsWith("intent:", ignoreCase = true)) {
            Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME)
        } else {
            val scheme = SafeIntentUriPolicy.schemeOfRawUrl(trimmed)
            check(SafeIntentUriPolicy.isAllowedDataScheme(scheme)) { "Blocked external scheme" }
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(trimmed))
        }
        check(intent.component == null && intent.selector == null && intent.`package` == null) {
            "Explicit target blocked"
        }
        check(SafeIntentUriPolicy.isAllowedAction(intent.action)) {
            "Disallowed intent action"
        }
        check(SafeIntentUriPolicy.isAllowedDataScheme(intent.data?.scheme)) {
            "Blocked intent data scheme"
        }
        intent.removeFlags(URI_GRANT_FLAGS)
        intent.clipData = null
        check(!extrasContainNestedIntent(intent)) { "Nested intent blocked" }
        intent.addCategory(Intent.CATEGORY_BROWSABLE)

        val resolvedPackages = queryResolvedPackages(context, intent)
        check(SafeIntentUriPolicy.hasSafeExternalTarget(resolvedPackages, context.packageName)) {
            "No safe external handler"
        }
        intent
    }.getOrNull()

    private fun queryResolvedPackages(context: Context, intent: Intent): List<String> {
        val matches = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return matches.mapNotNull { it.activityInfo?.packageName }.distinct()
    }

    internal fun extrasContainNestedIntent(intent: Intent): Boolean =
        try {
            containsNestedIntent(intent.extras)
        } catch (_: Exception) {
            true
        }

    private fun containsNestedIntent(
        value: Any?,
        depth: Int = 0,
        seen: MutableSet<Int> = mutableSetOf(),
    ): Boolean {
        if (value == null) return false
        if (value is Intent) return true
        if (depth >= 8) {
            return value is Bundle || value is Array<*> || value is Iterable<*> || value is Map<*, *>
        }
        return when (value) {
            is Bundle -> {
                val id = System.identityHashCode(value)
                if (!seen.add(id)) return true
                try {
                    for (key in value.keySet()) {
                        val child = try {
                            @Suppress("DEPRECATION")
                            value.get(key)
                        } catch (_: Exception) {
                            return true
                        }
                        if (containsNestedIntent(child, depth + 1, seen)) return true
                    }
                    false
                } finally {
                    seen.remove(id)
                }
            }
            is Array<*> -> value.any { containsNestedIntent(it, depth + 1, seen) }
            is Iterable<*> -> value.any { containsNestedIntent(it, depth + 1, seen) }
            is Map<*, *> -> value.values.any { containsNestedIntent(it, depth + 1, seen) }
            else -> false
        }
    }
}
