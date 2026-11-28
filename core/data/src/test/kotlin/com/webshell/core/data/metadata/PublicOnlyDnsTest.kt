package com.webshell.core.data.metadata

import java.net.InetAddress
import java.net.UnknownHostException
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicOnlyDnsTest {
    @Test
    fun `blocks private loopback cgnat ula nat64 and ipv4-mapped addresses`() {
        val blocked = listOf(
            "0.0.0.1",
            "10.0.0.1",
            "100.64.0.1",
            "100.127.255.254",
            "127.0.0.1",
            "169.254.169.254",
            "172.16.0.1",
            "192.0.0.1",
            "192.168.1.1",
            "198.18.0.1",
            "240.0.0.1",
            "::1",
            "fc00::1",
            "fd12:3456:789a::1",
            "fe80::1",
            "64:ff9b::127.0.0.1",
            "::ffff:127.0.0.1",
            "::ffff:100.64.0.1",
            "2001:db8::1",
        )
        blocked.forEach { literal ->
            val addr = InetAddress.getByName(literal)
            assertFalse("Expected $literal to be blocked", PublicOnlyDns.isPublicAddress(addr))
        }
    }

    @Test
    fun `allows public ipv4 and ipv6 addresses`() {
        val allowed = listOf(
            "1.1.1.1",
            "8.8.8.8",
            "93.184.216.34",
            "2606:4700:4700::1111",
        )
        allowed.forEach { literal ->
            val addr = InetAddress.getByName(literal)
            assertTrue("Expected $literal to be allowed", PublicOnlyDns.isPublicAddress(addr))
        }
    }

    @Test
    fun `dns lookup rejects mixed public and private results`() {
        val mixedDelegate = Dns {
            listOf(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("100.64.0.1"),
            )
        }
        assertThrows(UnknownHostException::class.java) {
            PublicOnlyDns(mixedDelegate).lookup("rebind.example")
        }

        val publicDelegate = Dns { listOf(InetAddress.getByName("1.1.1.1")) }
        assertEquals(1, PublicOnlyDns(publicDelegate).lookup("public.example").size)
    }
}
