package com.zipush.app.core

import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress

class Ipv4First(private val base: Dns = Dns.SYSTEM) : Dns {
    override fun lookup(hostname: String): List<InetAddress> = base.lookup(hostname).sortedBy { it !is Inet4Address }
}
