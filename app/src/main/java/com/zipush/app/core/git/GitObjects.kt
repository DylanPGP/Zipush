package com.zipush.app.core.git

import java.io.InputStream
import java.security.MessageDigest

object Sha {
    const val ZERO = "0000000000000000000000000000000000000000"

    fun hex(b: ByteArray): String {
        val sb = StringBuilder(b.size * 2)
        for (x in b) { sb.append(HEX[(x.toInt() shr 4) and 15]); sb.append(HEX[x.toInt() and 15]) }
        return sb.toString()
    }

    fun unhex(s: String): ByteArray {
        require(s.length == 40) { "Not a SHA-1: $s" }
        return ByteArray(20) { i -> ((Character.digit(s[2 * i], 16) shl 4) or Character.digit(s[2 * i + 1], 16)).toByte() }
    }

    fun ofObject(type: String, content: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-1")
        md.update("$type ${content.size}\u0000".toByteArray(Charsets.UTF_8))
        md.update(content)
        return md.digest()
    }

    fun ofBlobStream(size: Long, open: () -> InputStream): ByteArray {
        val md = MessageDigest.getInstance("SHA-1")
        md.update("blob $size\u0000".toByteArray(Charsets.UTF_8))
        var total = 0L
        open().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
                total += n
            }
        }
        require(total == size) { "File changed while it was read ($total != $size bytes)" }
        return md.digest()
    }

    private val HEX = "0123456789abcdef".toCharArray()
}

class TreeEntry(val mode: String, val name: String, val id: ByteArray) {
    val isTree get() = mode == MODE_TREE

    companion object {
        const val MODE_FILE = "100644"
        const val MODE_EXEC = "100755"
        const val MODE_LINK = "120000"
        const val MODE_TREE = "40000"
        const val MODE_SUBMODULE = "160000"

        fun normalizeMode(m: String): String = when (m) {
            "040000" -> MODE_TREE
            else -> m
        }
    }
}

class FlatEntry(val path: String, val mode: String, val id: ByteArray)

class BuiltTrees(val rootId: ByteArray, val trees: Map<String, ByteArray>)

object TreeBuilder {
    private fun key(e: TreeEntry): ByteArray = (e.name + if (e.isTree) "/" else "").toByteArray(Charsets.UTF_8)

    private val comparator = Comparator<ByteArray> { a, b ->
        val n = minOf(a.size, b.size)
        for (i in 0 until n) {
            val d = (a[i].toInt() and 0xff) - (b[i].toInt() and 0xff)
            if (d != 0) return@Comparator d
        }
        a.size - b.size
    }

    fun encode(entries: List<TreeEntry>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for (e in entries.sortedWith { x, y -> comparator.compare(key(x), key(y)) }) {
            out.write("${e.mode} ${e.name}\u0000".toByteArray(Charsets.UTF_8))
            out.write(e.id)
        }
        return out.toByteArray()
    }

    private class Node {
        val dirs = LinkedHashMap<String, Node>()
        val files = LinkedHashMap<String, FlatEntry>()
    }

    fun build(files: Collection<FlatEntry>): BuiltTrees {
        val root = Node()
        for (f in files) {
            val parts = f.path.split('/')
            var n = root
            for (i in 0 until parts.size - 1) n = n.dirs.getOrPut(parts[i]) { Node() }
            n.files[parts.last()] = f
        }
        val out = LinkedHashMap<String, ByteArray>()
        fun walk(n: Node): ByteArray {
            val entries = ArrayList<TreeEntry>()
            for ((name, child) in n.dirs) entries += TreeEntry(TreeEntry.MODE_TREE, name, walk(child))
            for ((name, f) in n.files) entries += TreeEntry(f.mode, name, f.id)
            val content = encode(entries)
            val id = Sha.ofObject("tree", content)
            out[Sha.hex(id)] = content
            return id
        }
        val rootId = walk(root)
        return BuiltTrees(rootId, out)
    }
}

class Person(val name: String, val email: String, val epochSeconds: Long, val offsetMinutes: Int = 0) {
    fun encode(): String {
        fun clean(s: String) = s.replace(Regex("[<>\\r\\n\\u0000]"), "").trim()
        val sign = if (offsetMinutes < 0) "-" else "+"
        val abs = Math.abs(offsetMinutes)
        return "${clean(name)} <${clean(email)}> $epochSeconds $sign${"%02d".format(abs / 60)}${"%02d".format(abs % 60)}"
    }
}

object CommitBuilder {
    fun encode(treeHex: String, parents: List<String>, author: Person, committer: Person, message: String): ByteArray {
        val sb = StringBuilder()
        sb.append("tree ").append(treeHex).append('\n')
        for (p in parents) sb.append("parent ").append(p).append('\n')
        sb.append("author ").append(author.encode()).append('\n')
        sb.append("committer ").append(committer.encode()).append('\n')
        sb.append('\n').append(message.trimEnd('\n', '\r', ' ')).append('\n')
        return sb.toString().toByteArray(Charsets.UTF_8)
    }
}
