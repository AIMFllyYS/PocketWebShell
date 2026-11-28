package com.webshell.feature.viewer

import java.io.File

/**
 * Pure boundary checks preventing an untrusted external `ACTION_VIEW` / `ACTION_SEND`
 * intent from tricking this app into reading its own private sandbox files or
 * non-exported `FileProvider` URIs (confused-deputy private file disclosure).
 */
object IncomingUriGuard {
    private val SYSTEM_SENSITIVE_PREFIXES = listOf(
        "/proc",
        "/sys",
        "/dev",
        "/data/data",
        "/data/user",
        "/data/user_de",
    )

    fun isOwnFileProviderAuthority(authority: String?, packageName: String): Boolean {
        val raw = authority?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return false
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return false
        return raw == "$pkg.fileprovider" || raw == pkg || raw.startsWith("$pkg.")
    }

    /**
     * Returns true only when [canonicalFile] does not lie inside any of the app's
     * private storage roots or protected Linux/Android system paths.
     */
    fun isAllowedExternalFile(
        canonicalFile: File,
        privateRoots: List<File>,
    ): Boolean {
        val normalizedPath = canonicalFile.path.replace('\\', '/')
        if (SYSTEM_SENSITIVE_PREFIXES.any { prefix ->
                normalizedPath == prefix || normalizedPath.startsWith("$prefix/")
            }
        ) {
            return false
        }
        val canonicalPath = canonicalFile.toPath().normalize()
        return privateRoots.none { root ->
            val rootPath = runCatching { root.canonicalFile.toPath().normalize() }.getOrNull()
                ?: return@none true
            canonicalPath.startsWith(rootPath)
        }
    }
}
