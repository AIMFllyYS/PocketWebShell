package com.webshell.feature.viewer

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingUriGuardTest {
    @Test
    fun `blocks own fileprovider and package authorities`() {
        assertTrue(IncomingUriGuard.isOwnFileProviderAuthority("com.webshell.app.fileprovider", "com.webshell.app"))
        assertTrue(IncomingUriGuard.isOwnFileProviderAuthority("COM.WEBSHELL.APP.FILEPROVIDER", "com.webshell.app"))
        assertTrue(IncomingUriGuard.isOwnFileProviderAuthority("com.webshell.app.internal", "com.webshell.app"))
        assertFalse(IncomingUriGuard.isOwnFileProviderAuthority("com.tencent.mm.external.fileprovider", "com.webshell.app"))
        assertFalse(IncomingUriGuard.isOwnFileProviderAuthority(null, "com.webshell.app"))
    }

    @Test
    fun `blocks files inside private roots and system directories`() {
        val sandbox = kotlin.io.path.createTempDirectory("incoming-guard-test").toFile()
        try {
            val privateRoot = File(sandbox, "app-private").apply { mkdirs() }
            val privateFile = File(privateRoot, "databases/webshell.db").apply {
                parentFile?.mkdirs()
                writeText("secret")
            }
            val externalDir = File(sandbox, "public-downloads").apply { mkdirs() }
            val publicFile = File(externalDir, "report.md").apply { writeText("# OK") }

            assertFalse(IncomingUriGuard.isAllowedExternalFile(privateFile.canonicalFile, listOf(privateRoot)))
            assertFalse(IncomingUriGuard.isAllowedExternalFile(File("/data/user/0/com.webshell.app/databases/webshell.db"), listOf(privateRoot)))
            assertFalse(IncomingUriGuard.isAllowedExternalFile(File("/proc/self/environ"), listOf(privateRoot)))
            assertTrue(IncomingUriGuard.isAllowedExternalFile(publicFile.canonicalFile, listOf(privateRoot)))
        } finally {
            sandbox.deleteRecursively()
        }
    }

    @Test
    fun `blocks sqlite headers and binary nul payloads while keeping utf16 text`() {
        val sqlite = "SQLite format 3\u0000rest".toByteArray(Charsets.US_ASCII)
        val binaryNul = byteArrayOf(0x3C, 0x68, 0x00, 0x74)
        val utf16LeBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x3C, 0x00)
        assertTrue(IncomingFilePolicy.looksLikeDeniedBinary(sqlite))
        assertTrue(IncomingFilePolicy.looksLikeDeniedBinary(binaryNul))
        assertFalse(IncomingFilePolicy.looksLikeDeniedBinary(utf16LeBom))
        assertFalse(IncomingFilePolicy.looksLikeDeniedBinary("# Hello\nWorld".toByteArray(Charsets.UTF_8)))
    }
}
