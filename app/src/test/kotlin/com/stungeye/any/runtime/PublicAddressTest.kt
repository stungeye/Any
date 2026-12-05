package com.stungeye.any.runtime

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PublicAddressTest {

    @Test
    fun isPublicAddress_privateAndLoopbackAddresses_areNot() {
        val notPublic =
            listOf(
                "10.0.0.0",
                "10.255.255.255",
                "172.16.0.0",
                "172.31.255.255",
                "192.168.0.0",
                "192.168.1.230",
                "100.64.0.0",
                "100.127.255.255",
                "169.254.0.0",
                "169.254.255.255",
                "127.0.0.1",
                "127.255.255.255",
                "0.0.0.0",
                "0.1.2.3",
                "::1",
                "::",
                "fc00::",
                "fd12:3456::1",
                "fdff:ffff:ffff:ffff:ffff:ffff:ffff:ffff",
                "fe80::",
                "febf:ffff:ffff:ffff:ffff:ffff:ffff:ffff",
            )

        for (address in notPublic) {
            assertFalse(address, isPublicAddress(InetAddress.getByName(address)))
        }
    }

    @Test
    fun isPublicAddress_ipv4MappedForms_areCheckedAsIpv4() {
        for (ipv4 in listOf("10.0.0.1", "192.168.1.230", "127.0.0.1", "0.0.0.0")) {
            assertFalse(ipv4, isPublicAddress(mapped(ipv4)))
        }
        assertTrue(isPublicAddress(mapped("8.8.8.8")))
    }

    @Test
    fun isPublicAddress_ipv4InsideOtherIpv6Forms_isCheckedAsIpv4() {
        val notPublic =
            listOf(
                "::7f00:1", // IPv4-compatible 127.0.0.1
                "::a00:1", // IPv4-compatible 10.0.0.1
                "::2", // IPv4-compatible 0.0.0.2
                "64:ff9b::a00:1", // NAT64 10.0.0.1
                "64:ff9b::7f00:1", // NAT64 127.0.0.1
                "2002:7f00:1::", // 6to4 127.0.0.1
                "2002:c0a8:1e6::", // 6to4 192.168.1.230
            )

        for (address in notPublic) {
            assertFalse(address, isPublicAddress(InetAddress.getByName(address)))
        }
    }

    @Test
    fun isPublicAddress_localNat64AndOldSiteLocal_areNot() {
        for (address in listOf("64:ff9b:1::808:808", "fec0::", "feff::1")) {
            assertFalse(address, isPublicAddress(InetAddress.getByName(address)))
        }
    }

    @Test
    fun isPublicAddress_addressesJustOutsideTheRanges_are() {
        val public =
            listOf(
                "1.0.0.0",
                "9.255.255.255",
                "11.0.0.0",
                "172.15.255.255",
                "172.32.0.0",
                "192.167.255.255",
                "192.169.0.0",
                "100.63.255.255",
                "100.128.0.0",
                "169.253.255.255",
                "169.255.0.0",
                "126.255.255.255",
                "128.0.0.0",
                "8.8.8.8",
                "2001:4860:4860::8888",
                "fbff:ffff:ffff:ffff:ffff:ffff:ffff:ffff",
                "64:ff9b::808:808",
                "2002:808:808::",
            )

        for (address in public) {
            assertTrue(address, isPublicAddress(InetAddress.getByName(address)))
        }
    }

    @Test
    fun isNotThisDevice_privateAndPublicAddresses_are() {
        val offDevice =
            listOf(
                "192.168.1.230",
                "10.0.0.1",
                "172.16.0.1",
                "100.64.0.1",
                "169.254.0.1",
                "fd12:3456::1",
                "fe80::1",
                "8.8.8.8",
                "2001:4860:4860::8888",
                "2002:c0a8:1e6::", // 6to4 192.168.1.230
            )

        for (address in offDevice) {
            assertTrue(address, isNotThisDevice(InetAddress.getByName(address)))
        }
        assertTrue(isNotThisDevice(mapped("192.168.1.230")))
    }

    @Test
    fun isNotThisDevice_loopbackInAnyForm_isNot() {
        val thisDevice =
            listOf(
                "127.0.0.1",
                "127.255.255.255",
                "0.0.0.0",
                "0.1.2.3",
                "::1",
                "::",
                "::7f00:1", // IPv4-compatible 127.0.0.1
                "64:ff9b::7f00:1", // NAT64 127.0.0.1
                "2002:7f00:1::", // 6to4 127.0.0.1
            )

        for (address in thisDevice) {
            assertFalse(address, isNotThisDevice(InetAddress.getByName(address)))
        }
        assertFalse(isNotThisDevice(mapped("127.0.0.1")))
        assertFalse(isNotThisDevice(mapped("0.0.0.0")))
    }

    @Test
    fun anAddressOfThisDevice_isNotThisDevice_andIsNotPublic() {
        val own = ownAddress()
        assumeTrue("This machine has no address but loopback.", own != null)

        assertFalse(isNotThisDevice(own!!))
        assertFalse(isPublicAddress(own))
    }

    /** Java reads `::ffff:a.b.c.d` as IPv4, so build the IPv6 form by its bytes. */
    private fun mapped(ipv4: String): InetAddress {
        val bytes = ByteArray(10) + byteArrayOf(-1, -1) + InetAddress.getByName(ipv4).address
        return Inet6Address.getByAddress(null, bytes, -1)
    }
}

/** One of this machine's own IPv4 addresses, other than loopback, if it has one. */
internal fun ownAddress(): InetAddress? =
    NetworkInterface.getNetworkInterfaces()
        .asSequence()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { it.inetAddresses.asSequence() }
        .firstOrNull { it is Inet4Address }
