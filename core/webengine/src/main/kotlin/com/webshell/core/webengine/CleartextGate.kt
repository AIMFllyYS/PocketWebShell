package com.webshell.core.webengine

import java.net.IDN
import java.net.URI
import java.util.Locale

/**
 * Session-scoped consent for main-frame `http://` navigations.
 * Process memory only: a new process asks again. Never logs the raw URL.
 *
 * Fail-closed: any `http:` URL whose host cannot be extracted cleanly still
 * requires confirmation (and is blocked rather than silently loaded).
 */
object CleartextGate {
    private val allowed = HashMap<String, MutableSet<String>>()
    private val HTTP_AUTHORITY = Regex("^http://([^/?#]+)", RegexOption.IGNORE_CASE)

    fun isCleartextHttp(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.regionMatches(0, "http:", 0, 5, ignoreCase = true)
    }

    fun hostOf(url: String): String? {
        val trimmed = url.trim()
        val parsed = runCatching { URI(trimmed).host }.getOrNull()?.takeIf { it.isNotBlank() }
        val rawHost = parsed ?: extractFallbackHost(trimmed) ?: return null
        val normalized = runCatching { IDN.toASCII(rawHost) }.getOrDefault(rawHost)
            .lowercase(Locale.ROOT)
            .trim()
        if (normalized.isEmpty() || normalized.any { it.isISOControl() || it.isWhitespace() }) return null
        return normalized
    }

    private fun extractFallbackHost(trimmed: String): String? {
        val authority = HTTP_AUTHORITY.find(trimmed)?.groupValues?.getOrNull(1) ?: return null
        val hostPort = authority.substringAfterLast('@')
        if (hostPort.isEmpty()) return null
        return if (hostPort.startsWith("[")) {
            val end = hostPort.indexOf(']')
            if (end > 1) hostPort.substring(0, end + 1) else null
        } else {
            hostPort.substringBefore(':').takeIf { it.isNotBlank() }
        }
    }

    fun isAllowed(sessionId: String, host: String): Boolean =
        synchronized(allowed) { allowed[sessionId]?.contains(host.lowercase(Locale.ROOT)) == true }

    fun allow(sessionId: String, host: String) {
        val key = host.lowercase(Locale.ROOT)
        if (key.isBlank()) return
        synchronized(allowed) {
            allowed.getOrPut(sessionId) { mutableSetOf() }.add(key)
        }
    }

    fun forgetSession(sessionId: String) {
        synchronized(allowed) { allowed.remove(sessionId) }
    }

    fun requiresPrompt(sessionId: String, url: String): Boolean {
        if (!isCleartextHttp(url)) return false
        val host = hostOf(url) ?: return true
        return !isAllowed(sessionId, host)
    }
}
