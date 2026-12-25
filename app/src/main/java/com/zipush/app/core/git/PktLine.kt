package com.zipush.app.core.git

import java.io.ByteArrayOutputStream

object PktLine {
    val FLUSH = "0000".toByteArray(Charsets.US_ASCII)

    fun encode(payload: ByteArray): ByteArray {
        require(payload.size + 4 <= 65520) { "pkt-line too long" }
        return "%04x".format(payload.size + 4).toByteArray(Charsets.US_ASCII) + payload
    }

    fun encode(text: String): ByteArray = encode(text.toByteArray(Charsets.UTF_8))

    fun parse(data: ByteArray, start: Int = 0): List<ByteArray?> {
        val out = ArrayList<ByteArray?>()
        var i = start
        while (i + 4 <= data.size) {
            val len = String(data, i, 4, Charsets.US_ASCII).toIntOrNull(16) ?: break
            if (len < 4) { out += null; i += 4; continue }
            if (i + len > data.size) break
            out += data.copyOfRange(i + 4, i + len)
            i += len
        }
        return out
    }

    fun text(p: ByteArray): String = String(p, Charsets.UTF_8).trimEnd('\n')
}

internal fun concat(vararg parts: ByteArray): ByteArray {
    val o = ByteArrayOutputStream()
    parts.forEach { o.write(it) }
    return o.toByteArray()
}
