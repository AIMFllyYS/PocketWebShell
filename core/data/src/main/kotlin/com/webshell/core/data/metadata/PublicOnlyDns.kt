package com.webshell.core.data.metadata

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import okhttp3.Dns

/**
 * OkHttp [Dns] wrapper that blocks all non-public IPv4/IPv6 destinations at the
 * exact socket-resolution point, eliminating DNS rebinding (TOCTOU) and closing
 * CIDR gaps missed by JDK's `InetAddress.isSiteLocalAddress()` (such as IPv6
 * ULA `fc00::/7`, CGNAT `100.64.0.0/10`, `0.0.0.0/8`, `198.18.0.0/15`,
 * `240.0.0.0/4`, NAT64 `64:ff9b::/96`, and IPv4-mapped IPv6 addresses).
 */
class PublicOnlyDns(
    private val delegate: Dns = Dns.SYSTEM,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val resolved = delegate.lookup(hostname)
        if (resolved.isEmpty() || resolved.any { !isPublicAddress(it) }) {
            throw UnknownHostException("Blocked non-public address for host")
        }
        return resolved
    }

    companion object {
        fun isPublicAddress(address: InetAddress): Boolean {
            if (address.isAnyLocalAddress ||
                address.isLoopbackAddress ||
                address.isLinkLocalAddress ||
                address.isSiteLocalAddress ||
                address.isMulticastAddress
            ) {
                return false
            }
            val bytes = address.address
            return when (address) {
                is Inet4Address -> isPublicIpv4(bytes)
                is Inet6Address -> isPublicIpv6(bytes)
                else -> false
            }
        }

        private fun isPublicIpv4(b: ByteArray): Boolean {
            if (b.size != 4) return false
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            val b2 = b[2].toInt() and 0xFF
            return when {
                b0 == 0 -> false // 0.0.0.0/8 ("this network")
                b0 == 10 -> false // 10.0.0.0/8 (RFC 1918)
                b0 == 100 && b1 in 64..127 -> false // 100.64.0.0/10 (CGNAT / RFC 6598)
                b0 == 127 -> false // 127.0.0.0/8 (loopback)
                b0 == 169 && b1 == 254 -> false // 169.254.0.0/16 (link-local / cloud metadata)
                b0 == 172 && b1 in 16..31 -> false // 172.16.0.0/12 (RFC 1918)
                b0 == 192 && b1 == 0 && b2 == 0 -> false // 192.0.0.0/24 (IETF protocol assignments)
                b0 == 192 && b1 == 0 && b2 == 2 -> false // 192.0.2.0/24 (TEST-NET-1)
                b0 == 192 && b1 == 168 -> false // 192.168.0.0/16 (RFC 1918)
                b0 == 198 && (b1 == 18 || b1 == 19) -> false // 198.18.0.0/15 (benchmarking)
                b0 == 198 && b1 == 51 && b2 == 100 -> false // 198.51.100.0/24 (TEST-NET-2)
                b0 == 203 && b1 == 0 && b2 == 113 -> false // 203.0.113.0/24 (TEST-NET-3)
                b0 >= 224 -> false // 224.0.0.0/4 multicast + 240.0.0.0/4 reserved + 255.255.255.255
                else -> true
            }
        }

        private fun isPublicIpv6(b: ByteArray): Boolean {
            if (b.size != 16) return false
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            // IPv6 ULA: fc00::/7 (fc00..fdff)
            if ((b0 and 0xFE) == 0xFC) return false
            // Link-local: fe80::/10
            if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return false
            // Multicast: ff00::/8
            if (b0 == 0xFF) return false
            // Unspecified (::) and loopback (::1)
            val first12Zero = (0..11).all { b[it] == 0.toByte() }
            if (first12Zero && b[12] == 0.toByte() && b[13] == 0.toByte() && b[14] == 0.toByte() &&
                (b[15] == 0.toByte() || b[15] == 1.toByte())
            ) {
                return false
            }
            // IPv4-mapped IPv6 (::ffff:a.b.c.d) & IPv4-compatible (::a.b.c.d)
            val isIpv4Mapped = (0..9).all { b[it] == 0.toByte() } &&
                b[10] == 0xFF.toByte() && b[11] == 0xFF.toByte()
            if (isIpv4Mapped || first12Zero) {
                return isPublicIpv4(byteArrayOf(b[12], b[13], b[14], b[15]))
            }
            // NAT64 well-known prefix: 64:ff9b::/96 (and local-use 64:ff9b:1::/48)
            if (b0 == 0x00 && b1 == 0x64 && b[2] == 0xFF.toByte() && b[3] == 0x9B.toByte()) {
                return false
            }
            // Documentation prefix: 2001:db8::/32
            if (b0 == 0x20 && b1 == 0x01 && b[2] == 0x0D.toByte() && b[3] == 0xB8.toByte()) {
                return false
            }
            return true
        }
    }
}
