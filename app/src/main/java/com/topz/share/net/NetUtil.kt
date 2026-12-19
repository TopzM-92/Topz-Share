package com.topz.share.net

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections
import java.util.Locale

object NetUtil {
    private val SKIP_PREFIXES = listOf("rmnet", "ccmni", "v4-", "tun", "dummy", "ppp", "lo")

    /**
     * Hinahanap ang LAN IPv4 ng phone: Wi-Fi na nakakonekta, o ang sariling hotspot (ap0/swlan0).
     * Bumabalik ang null kapag walang ganoon.
     */
    fun localIpv4(): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        val interfaces = NetworkInterface.getNetworkInterfaces()?.let { Collections.list(it) }.orEmpty()
        for (nif in interfaces) {
            if (!nif.isUp || nif.isLoopback) continue
            val name = nif.name.lowercase(Locale.ROOT)
            if (SKIP_PREFIXES.any { name.startsWith(it) }) continue
            for (addr in Collections.list(nif.inetAddresses)) {
                if (addr is Inet4Address && addr.isSiteLocalAddress) {
                    val host = addr.hostAddress ?: continue
                    val score = when {
                        name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") -> 0
                        name.startsWith("rndis") || name.startsWith("eth") -> 1
                        else -> 2
                    }
                    candidates += score to host
                }
            }
        }
        return candidates.minByOrNull { it.first }?.second
    }
}
