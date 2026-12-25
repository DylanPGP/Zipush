package com.zipush.app.core.git

import java.io.File
import java.io.InputStream
import java.io.OutputStream

class Advertisement(val refs: Map<String, String>, val capabilities: Set<String>)

class PushReport(val unpackOk: Boolean, val unpackMessage: String, val refStatus: Map<String, String?>, val remoteMessages: List<String>) {
    val ok: Boolean get() = unpackOk && refStatus.isNotEmpty() && refStatus.values.all { it == null }
    fun failureText(): String = when {
        !unpackOk -> "unpack failed: $unpackMessage"
        else -> refStatus.entries.firstOrNull { it.value != null }?.let { "${it.key}: ${it.value}" }
            ?: remoteMessages.lastOrNull().orEmpty()
    }
}

interface GitTransport {
    fun advertise(): ByteArray
    fun receivePack(length: Long, body: (OutputStream) -> Unit): ByteArray
}

object ReceivePack {
    fun parseAdvertisement(data: ByteArray): Advertisement {
        val pkts = PktLine.parse(data)
        val refs = LinkedHashMap<String, String>()
        var caps = emptySet<String>()
        var first = true
        for (p in pkts) {
            if (p == null) continue
            val line = String(p, Charsets.UTF_8)
            if (line.startsWith("# service=")) continue
            val nul = line.indexOf('\u0000')
            val refPart = (if (nul >= 0) line.substring(0, nul) else line).trimEnd('\n')
            if (first && nul >= 0) caps = line.substring(nul + 1).trim().split(' ').filter { it.isNotEmpty() }.toSet()
            first = false
            val sp = refPart.indexOf(' ')
            if (sp != 40) continue
            val name = refPart.substring(41)
            if (name == "capabilities^{}") continue
            refs[name] = refPart.substring(0, 40)
        }
        return Advertisement(refs, caps)
    }

    fun commandRequest(oldHex: String, newHex: String, ref: String, advertised: Set<String>): ByteArray {
        val caps = ArrayList<String>()
        caps += "report-status"
        if ("side-band-64k" in advertised) caps += "side-band-64k"
        if ("object-format=sha1" in advertised) caps += "object-format=sha1"
        caps += "agent=zipush"
        val cmd = "$oldHex $newHex $ref\u0000 ${caps.joinToString(" ")}"
        return PktLine.encode(cmd) + PktLine.FLUSH
    }

    fun parseReport(data: ByteArray, sideBand: Boolean): PushReport {
        val messages = ArrayList<String>()
        val inner: ByteArray
        if (sideBand) {
            val buf = java.io.ByteArrayOutputStream()
            for (p in PktLine.parse(data)) {
                if (p == null || p.isEmpty()) continue
                when (p[0].toInt()) {
                    1 -> buf.write(p, 1, p.size - 1)
                    2 -> messages += String(p, 1, p.size - 1, Charsets.UTF_8).trim()
                    3 -> messages += "remote: " + String(p, 1, p.size - 1, Charsets.UTF_8).trim()
                }
            }
            inner = buf.toByteArray()
        } else inner = data
        var unpackOk = false
        var unpackMsg = "no report"
        val refs = LinkedHashMap<String, String?>()
        for (p in PktLine.parse(inner)) {
            if (p == null) continue
            val line = PktLine.text(p)
            when {
                line.startsWith("unpack ") -> { unpackMsg = line.removePrefix("unpack "); unpackOk = unpackMsg == "ok" }
                line.startsWith("ok ") -> refs[line.removePrefix("ok ")] = null
                line.startsWith("ng ") -> {
                    val rest = line.removePrefix("ng ")
                    refs[rest.substringBefore(' ')] = rest.substringAfter(' ', "rejected")
                }
            }
        }
        return PushReport(unpackOk, unpackMsg, refs, messages.filter { it.isNotEmpty() })
    }

    fun push(transport: GitTransport, ref: String, oldHex: String, newHex: String, packFile: File): PushReport {
        val adv = parseAdvertisement(transport.advertise())
        val current = adv.refs[ref] ?: Sha.ZERO
        if (current != oldHex) throw IllegalStateException("Branch moved on the server ($current)")
        val cmd = commandRequest(oldHex, newHex, ref, adv.capabilities)
        val response = transport.receivePack(cmd.size + packFile.length()) { out ->
            out.write(cmd)
            packFile.inputStream().use { copy(it, out) }
        }
        return parseReport(response, "side-band-64k" in adv.capabilities)
    }

    private fun copy(i: InputStream, o: OutputStream) {
        val buf = ByteArray(64 * 1024)
        while (true) { val n = i.read(buf); if (n < 0) break; o.write(buf, 0, n) }
    }
}
