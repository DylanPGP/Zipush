package com.zipush.app.core

object HostPolicy {
    val tokenHosts = setOf("api.github.com", "uploads.github.com", "github.com")

    fun mayReceiveToken(host: String) = host.lowercase() in tokenHosts

    fun mayConnect(host: String): Boolean {
        val h = host.lowercase()
        return h == "github.com" || h.endsWith(".github.com") ||
            h == "githubusercontent.com" || h.endsWith(".githubusercontent.com") ||
            h.endsWith(".blob.core.windows.net")
    }
}
