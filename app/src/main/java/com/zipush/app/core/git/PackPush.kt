package com.zipush.app.core.git

import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream

class RemoteEntry(val path: String, val mode: String, val type: String, val sha: String)

sealed interface Change {
    class Put(val path: String, val size: Long, val executable: Boolean = false, val open: () -> InputStream) : Change
    class Remove(val path: String) : Change
}

class PreparedPush(val commitHex: String, val treeHex: String, val objectCount: Int, val packBytes: Long)

object PackPush {
    fun prepare(
        existing: List<RemoteEntry>,
        rootTreeHex: String?,
        parents: List<String>,
        changes: List<Change>,
        message: String,
        author: Person,
        committer: Person,
        packFile: File,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): PreparedPush {
        val files = LinkedHashMap<String, FlatEntry>()
        val knownObjects = HashSet<String>()
        rootTreeHex?.let { knownObjects += it }
        for (e in existing) {
            knownObjects += e.sha
            if (e.type == "tree") continue
            files[e.path] = FlatEntry(e.path, TreeEntry.normalizeMode(e.mode), Sha.unhex(e.sha))
        }

        class NewBlob(val hex: String, val size: Long, val open: () -> InputStream)
        val blobs = LinkedHashMap<String, NewBlob>()
        for (c in changes) when (c) {
            is Change.Remove -> files.remove(c.path)
            is Change.Put -> {
                val id = Sha.ofBlobStream(c.size, c.open)
                val hex = Sha.hex(id)
                files[c.path] = FlatEntry(c.path, if (c.executable) TreeEntry.MODE_EXEC else TreeEntry.MODE_FILE, id)
                if (hex !in knownObjects) blobs.putIfAbsent(hex, NewBlob(hex, c.size, c.open))
            }
        }

        val built = TreeBuilder.build(files.values)
        val newTrees = built.trees.filterKeys { it !in knownObjects }
        val treeHex = Sha.hex(built.rootId)
        val commit = CommitBuilder.encode(treeHex, parents, author, committer, message)
        val commitHex = Sha.hex(Sha.ofObject("commit", commit))

        val total = blobs.size + newTrees.size + 1
        packFile.parentFile?.mkdirs()
        BufferedOutputStream(packFile.outputStream(), 64 * 1024).use { out ->
            val pack = PackWriter(out, total)
            var done = 0
            for (b in blobs.values) { pack.addStream(ObjType.BLOB, b.size, b.open); onProgress(++done, total) }
            for (t in newTrees.values) { pack.add(ObjType.TREE, t); onProgress(++done, total) }
            pack.add(ObjType.COMMIT, commit)
            onProgress(++done, total)
            pack.finish()
        }
        return PreparedPush(commitHex, treeHex, total, packFile.length())
    }
}
