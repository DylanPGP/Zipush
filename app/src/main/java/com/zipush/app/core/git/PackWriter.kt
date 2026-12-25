package com.zipush.app.core.git

import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

object ObjType { const val COMMIT = 1; const val TREE = 2; const val BLOB = 3 }

class PackWriter(private val raw: OutputStream, private val count: Int) {
    private val md = MessageDigest.getInstance("SHA-1")
    private val sink = object : FilterOutputStream(raw) {
        override fun write(b: Int) { md.update(b.toByte()); raw.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { md.update(b, off, len); raw.write(b, off, len) }
        override fun close() {  }
    }
    private var written = 0

    init {
        sink.write(byteArrayOf('P'.code.toByte(), 'A'.code.toByte(), 'C'.code.toByte(), 'K'.code.toByte()))
        sink.write(int32(2))
        sink.write(int32(count))
    }

    private fun int32(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

    private fun header(type: Int, size: Long) {
        var s = size
        var first = (type shl 4) or (s and 0x0f).toInt()
        s = s ushr 4
        if (s != 0L) first = first or 0x80
        sink.write(first)
        while (s != 0L) {
            var b = (s and 0x7f).toInt()
            s = s ushr 7
            if (s != 0L) b = b or 0x80
            sink.write(b)
        }
    }

    fun add(type: Int, content: ByteArray) {
        header(type, content.size.toLong())
        val d = Deflater(Deflater.BEST_SPEED)
        DeflaterOutputStream(sink, d, 32 * 1024).use { it.write(content) }
        d.end()
        written++
    }

    fun addStream(type: Int, size: Long, open: () -> InputStream) {
        header(type, size)
        val d = Deflater(Deflater.BEST_SPEED)
        var total = 0L
        DeflaterOutputStream(sink, d, 32 * 1024).use { z ->
            open().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    z.write(buf, 0, n)
                    total += n
                }
            }
        }
        d.end()
        require(total == size) { "File changed while it was read" }
        written++
    }

    fun finish() {
        check(written == count) { "Pack header announced $count objects but $written were written" }
        sink.flush()
        val trailer = md.digest()
        raw.write(trailer)
        raw.flush()
    }
}
