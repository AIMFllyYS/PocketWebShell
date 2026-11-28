package com.webshell.core.webengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalWebHostBoundaryTest {
    @Test fun `local path accepts only an app relative safe path`() {
        assertTrue(LocalWebHost.isSafeLocalPath("app-a", "index.html"))
        assertTrue(LocalWebHost.isSafeLocalPath("tmp-550e8400-e29b-41d4-a716-446655440000", "index.html"))
        assertTrue(LocalWebHost.isSafeLocalPath("app-a", "assets/icon.svg"))
        assertFalse(LocalWebHost.isSafeLocalPath("app-a", "../app-b/index.html"))
        assertFalse(LocalWebHost.isSafeLocalPath("app-a", "assets/../../app-b/index.html"))
        assertFalse(LocalWebHost.isSafeLocalPath("app/a", "index.html"))
    }

    @Test fun `https local resource requires the owning session app id and isolated subdomain`() {
        val own = "https://${LocalWebHost.localOriginHost("app-a")}/local/app-a/index.html"
        val foreign = "https://${LocalWebHost.localOriginHost("app-b")}/local/app-b/index.html"
        val apexShared = "https://${LocalWebHost.HOST}/local/app-a/index.html"
        val mismatchedHost = "https://${LocalWebHost.localOriginHost("app-b")}/local/app-a/index.html"
        assertTrue(LocalWebHost.isAllowedLocalUrl(own, "app-a"))
        assertFalse(LocalWebHost.isAllowedLocalUrl(own, "app-b"))
        assertFalse(LocalWebHost.isAllowedLocalUrl(foreign, "app-a"))
        assertFalse(LocalWebHost.isAllowedLocalUrl(own, null))
        assertFalse(LocalWebHost.isAllowedLocalUrl(apexShared, "app-a"))
        assertFalse(LocalWebHost.isAllowedLocalUrl(mismatchedHost, "app-a"))
        assertFalse(LocalWebHost.isAllowedLocalUrl("https://${LocalWebHost.HOST}/unknown", null))
        assertFalse(LocalWebHost.localOriginHost("app-a") == LocalWebHost.localOriginHost("tmp-1234"))
    }

    @Test fun `encoded traversal and encoded separators cannot cross the boundary`() {
        val ownHost = LocalWebHost.localOriginHost("app-a")
        assertFalse(
            LocalWebHost.isAllowedLocalUrl(
                "https://$ownHost/local/app-a/%2e%2e/app-b/index.html",
                "app-a",
            ),
        )
        assertFalse(
            LocalWebHost.isAllowedLocalUrl(
                "https://$ownHost/local/app-a/assets%2fsecret.html",
                "app-a",
            ),
        )
    }

    @Test fun `packaged assets are not tied to an imported app`() {
        assertTrue(
            LocalWebHost.isAllowedLocalUrl(
                "https://${LocalWebHost.HOST}/assets/icons/xuanlan.svg",
                null,
            ),
        )
    }

    @Test fun `session capability alone does not authorize a subresource once the document left the local host`() {
        val ownHost = LocalWebHost.localOriginHost("app-a")
        val own = "https://$ownHost/local/app-a/index.html"
        val subresource = "https://$ownHost/local/app-a/style.css"
        assertTrue(LocalWebHost.isAllowedLocalUrl(own, "app-a", isMainFrame = true, documentUrl = null))
        assertTrue(LocalWebHost.isAllowedLocalUrl(subresource, "app-a", isMainFrame = false, documentUrl = own))
        assertFalse(
            LocalWebHost.isAllowedLocalUrl(
                subresource, "app-a", isMainFrame = false, documentUrl = "https://example.org/",
            ),
        )
        assertFalse(LocalWebHost.isAllowedLocalUrl(subresource, "app-a", isMainFrame = false, documentUrl = null))
    }

    @Test fun `local URL conversion uses isolated per-app origin and preserves encoded filenames and query`() {
        val persisted = LocalWebHost.buildLocalAppUrl("app-a", "hello world.html") + "?v=1#top"
        assertEquals(
            "https://app-a.local.appassets.androidplatform.net/local/app-a/hello%20world.html?v=1#top",
            LocalWebHost.toHttpsUrl(persisted),
        )
    }

    @Test fun `local app file is streamed with content length and not read into a byte array`() {
        val dir = kotlin.io.path.createTempDirectory("local-app-serve").toFile()
        try {
            val file = java.io.File(dir, "index.html")
            val payload = ByteArray(2 * 1024 * 1024) { 0x61 }
            file.writeBytes(payload)
            val serve = requireNotNull(LocalWebHost.serveLocalAppFile(file))
            try {
                assertEquals(200, serve.statusCode)
                assertEquals("OK", serve.reasonPhrase)
                assertEquals(file.length().toString(), serve.headers["Content-Length"])
                assertEquals("same-origin", serve.headers["Cross-Origin-Resource-Policy"])
                assertEquals("SAMEORIGIN", serve.headers["X-Frame-Options"])
                assertEquals("nosniff", serve.headers["X-Content-Type-Options"])
                val contentType = requireNotNull(serve.headers["Content-Type"])
                assertTrue(contentType.startsWith("text/html"))
                assertTrue(contentType.contains("charset"))
                assertTrue(serve.data is java.io.FileInputStream)
                assertFalse(serve.data is java.io.ByteArrayInputStream)
                val first = ByteArray(16)
                assertEquals(16, serve.data.read(first))
                assertEquals(file.length() - 16, serve.data.available().toLong())
            } finally {
                serve.data.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
