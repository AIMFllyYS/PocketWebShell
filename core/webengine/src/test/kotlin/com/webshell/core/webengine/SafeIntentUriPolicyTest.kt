package com.webshell.core.webengine

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeIntentUriPolicyTest {
    @Test
    fun `only view or unspecified actions are allowed`() {
        assertTrue(SafeIntentUriPolicy.isAllowedAction(null))
        assertTrue(SafeIntentUriPolicy.isAllowedAction(Intent.ACTION_VIEW))
        assertFalse(SafeIntentUriPolicy.isAllowedAction(Intent.ACTION_SEND))
        assertFalse(SafeIntentUriPolicy.isAllowedAction(Intent.ACTION_SEND_MULTIPLE))
        assertFalse(SafeIntentUriPolicy.isAllowedAction("com.example.CUSTOM"))
    }

    @Test
    fun `internal and local data schemes are blocked`() {
        listOf("file", "FILE", "content", "javascript", "data", "intent", "local", "about").forEach { scheme ->
            assertFalse("Expected $scheme to be blocked", SafeIntentUriPolicy.isAllowedDataScheme(scheme))
        }
        listOf(null, "https", "http", "mailto", "tel", "weixin").forEach { scheme ->
            assertTrue("Expected $scheme to be allowed", SafeIntentUriPolicy.isAllowedDataScheme(scheme))
        }
    }

    @Test
    fun `self-targeting package resolution is rejected`() {
        assertFalse(SafeIntentUriPolicy.hasSafeExternalTarget(emptyList(), "com.webshell.app"))
        assertFalse(SafeIntentUriPolicy.hasSafeExternalTarget(listOf("com.webshell.app"), "com.webshell.app"))
        assertFalse(
            SafeIntentUriPolicy.hasSafeExternalTarget(
                listOf("com.other.app", "com.webshell.app"),
                "com.webshell.app",
            ),
        )
        assertTrue(SafeIntentUriPolicy.hasSafeExternalTarget(listOf("com.other.app"), "com.webshell.app"))
    }
}
