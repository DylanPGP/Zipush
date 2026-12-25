package com.zipush.app.jvm

import com.zipush.app.core.git.*
import org.junit.Assume.assumeTrue
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.file.Files

class GitPackTest {
    private lateinit var tmp: File

    private fun git(dir: File, vararg args: String, stdin: ByteArray? = null): Pair<Int, ByteArray> {
        val pb = ProcessBuilder(listOf("git") + args).directory(dir).redirectErrorStream(false)
        pb.environment()["GIT_CONFIG_NOSYSTEM"] = "1"
        val p = pb.start()
        val err = Thread { p.errorStream.readBytes() }.also { it.start() }
        if (stdin != null) p.outputStream.use { it.write(stdin) } else p.outputStream.close()
        val out = p.inputStream.readBytes()
        err.join()
        return p.waitFor() to out
    }

    private fun gitOk(dir: File, vararg args: String): String {
        val (c, o) = git(dir, *args)
        assertEquals("git ${args.toList()} failed", 0, c)
        return String(o, Charsets.UTF_8).trim()
    }

    @Before fun setUp() {
        assumeTrue("git is not installed", runCatching { git(File("."), "--version").first == 0 }.getOrDefault(false))
        tmp = Files.createTempDirectory("zipush-pack").toFile()
    }

    private fun transport(bare: File) = object : GitTransport {
        override fun advertise(): ByteArray {
            val (c, o) = git(bare, "receive-pack", "--stateless-rpc", "--advertise-refs", ".")
            assertEquals(0, c)
            return PktLine.encode("# service=git-receive-pack\n") + PktLine.FLUSH + o
        }
        override fun receivePack(length: Long, body: (OutputStream) -> Unit): ByteArray {
            val bos = ByteArrayOutputStream().also(body)
            assertEquals(length, bos.size().toLong())
            val (c, o) = git(bare, "receive-pack", "--stateless-rpc", ".", stdin = bos.toByteArray())
            assertEquals(0, c)
            return o
        }
    }

    private fun person() = Person("Zip Ush", "zip@example.com", 1_700_000_000L, 120)

    private fun put(path: String, text: String, exec: Boolean = false): Change {
        val b = text.toByteArray()
        return Change.Put(path, b.size.toLong(), exec) { b.inputStream() }
    }

    private fun newBare(): File {
        val bare = File(tmp, "remote.git"); bare.mkdirs()
        gitOk(bare, "init", "--bare", "-b", "main", ".")
        gitOk(bare, "config", "receive.denyCurrentBranch", "ignore")
        return bare
    }

    @Test fun blobAndTreeIdsMatchGit() {
        val repo = File(tmp, "w"); repo.mkdirs(); gitOk(repo, "init", "-b", "main", ".")
        File(repo, "a.txt").writeText("hello\n")
        File(repo, "dir").mkdirs(); File(repo, "dir/b.txt").writeText("bee\n"); File(repo, "dir-x").writeText("x")
        File(repo, "dir/run.sh").writeText("#!/bin/sh\n"); File(repo, "dir/run.sh").setExecutable(true)
        gitOk(repo, "add", "-A")
        val treeHex = gitOk(repo, "write-tree")
        val files = listOf(
            FlatEntry("a.txt", "100644", Sha.ofObject("blob", "hello\n".toByteArray())),
            FlatEntry("dir/b.txt", "100644", Sha.ofObject("blob", "bee\n".toByteArray())),
            FlatEntry("dir-x", "100644", Sha.ofObject("blob", "x".toByteArray())),
            FlatEntry("dir/run.sh", "100755", Sha.ofObject("blob", "#!/bin/sh\n".toByteArray()))
        )
        assertEquals(treeHex, Sha.hex(TreeBuilder.build(files).rootId))
    }

    @Test fun firstPushToEmptyRepositoryThenIncrementalPush() {
        val bare = newBare()
        val t = transport(bare)

        val pack1 = File(tmp, "p1.pack")
        val p1 = PackPush.prepare(
            emptyList(), null, emptyList(),
            listOf(put("README.md", "# hi\n"), put("src/main.kt", "fun main() {}\n"), put("bin/run.sh", "echo\n", exec = true), put("ünï/čode.txt", "utf8 ✓\n")),
            "first", person(), person(), pack1
        )
        val r1 = ReceivePack.push(t, "refs/heads/main", Sha.ZERO, p1.commitHex, pack1)
        assertTrue("report: ${r1.failureText()}", r1.ok)
        assertEquals(p1.commitHex, gitOk(bare, "rev-parse", "refs/heads/main"))
        gitOk(bare, "fsck", "--strict")
        assertEquals("first", gitOk(bare, "log", "-1", "--format=%s", "main"))
        assertEquals("Zip Ush <zip@example.com>", gitOk(bare, "log", "-1", "--format=%an <%ae>", "main"))
        assertTrue(gitOk(bare, "ls-tree", "-r", "main").contains("100755 blob"))

        val listing = gitOk(bare, "ls-tree", "-r", "-t", "main").lines().map {
            val (meta, path) = it.split('\t'); val (mode, type, sha) = meta.split(' ')
            RemoteEntry(path, mode, type, sha)
        }
        val root = gitOk(bare, "rev-parse", "main^{tree}")
        val pack2 = File(tmp, "p2.pack")
        val p2 = PackPush.prepare(
            listing, root, listOf(p1.commitHex),
            listOf(put("README.md", "# changed\n"), Change.Remove("src/main.kt"), put("docs/new.md", "new\n"), put("bin/same.sh", "echo\n")),
            "second", person(), person(), pack2
        )
        val r2 = ReceivePack.push(t, "refs/heads/main", p1.commitHex, p2.commitHex, pack2)
        assertTrue("report: ${r2.failureText()}", r2.ok)
        gitOk(bare, "fsck", "--strict")
        val tree = gitOk(bare, "ls-tree", "-r", "--name-only", "main").lines().toSet()

        assertEquals(5, tree.size)
        assertTrue(tree.containsAll(setOf("README.md", "bin/run.sh", "bin/same.sh", "docs/new.md")))
        assertEquals("# changed", gitOk(bare, "show", "main:README.md"))
        assertEquals(2, gitOk(bare, "rev-list", "--count", "main").toInt())
    }

    @Test fun newBranchFromExistingCommit() {
        val bare = newBare()
        val t = transport(bare)
        val pack1 = File(tmp, "p1.pack")
        val p1 = PackPush.prepare(emptyList(), null, emptyList(), listOf(put("a", "1\n")), "c1", person(), person(), pack1)
        assertTrue(ReceivePack.push(t, "refs/heads/main", Sha.ZERO, p1.commitHex, pack1).ok)
        val listing = gitOk(bare, "ls-tree", "-r", "-t", "main").lines().map {
            val (meta, path) = it.split('\t'); val (mode, type, sha) = meta.split(' '); RemoteEntry(path, mode, type, sha)
        }
        val pack2 = File(tmp, "p2.pack")
        val p2 = PackPush.prepare(listing, gitOk(bare, "rev-parse", "main^{tree}"), listOf(p1.commitHex), listOf(put("b", "2\n")), "on feature", person(), person(), pack2)
        val r = ReceivePack.push(t, "refs/heads/feature/x", Sha.ZERO, p2.commitHex, pack2)
        assertTrue(r.failureText(), r.ok)
        assertEquals(p2.commitHex, gitOk(bare, "rev-parse", "refs/heads/feature/x"))
        assertEquals(p1.commitHex, gitOk(bare, "rev-parse", "refs/heads/main"))
        gitOk(bare, "fsck", "--strict")
    }

    @Test fun largeBlobIsStreamedAndMatches() {
        val bare = newBare()
        val big = ByteArray(6 * 1024 * 1024) { (it * 31 % 251).toByte() }
        val f = File(tmp, "big.bin").also { it.writeBytes(big) }
        val pack = File(tmp, "big.pack")
        val p = PackPush.prepare(emptyList(), null, emptyList(),
            listOf(Change.Put("big.bin", f.length()) { f.inputStream() }), "big", person(), person(), pack)
        assertTrue(ReceivePack.push(transport(bare), "refs/heads/main", Sha.ZERO, p.commitHex, pack).ok)
        assertEquals(Sha.hex(Sha.ofObject("blob", big)), gitOk(bare, "rev-parse", "main:big.bin"))
    }

    @Test fun staleOldValueIsRefusedBeforeSending() {
        val bare = newBare()
        val pack = File(tmp, "x.pack")
        val p = PackPush.prepare(emptyList(), null, emptyList(), listOf(put("a", "1\n")), "c", person(), person(), pack)
        assertTrue(ReceivePack.push(transport(bare), "refs/heads/main", Sha.ZERO, p.commitHex, pack).ok)
        try {
            ReceivePack.push(transport(bare), "refs/heads/main", Sha.ZERO, p.commitHex, pack)
            fail("expected a stale-ref error")
        } catch (e: IllegalStateException) {  }
    }

    @Test fun serverRejectsNonFastForward() {
        val bare = newBare()
        val t = transport(bare)
        val pa = File(tmp, "a.pack"); val a = PackPush.prepare(emptyList(), null, emptyList(), listOf(put("a", "1\n")), "A", person(), person(), pa)
        assertTrue(ReceivePack.push(t, "refs/heads/main", Sha.ZERO, a.commitHex, pa).ok)

        gitOk(bare, "config", "receive.denyNonFastForwards", "true")
        val pb = File(tmp, "b.pack"); val b = PackPush.prepare(emptyList(), null, emptyList(), listOf(put("b", "2\n")), "B", person(), person(), pb)
        val r = ReceivePack.push(t, "refs/heads/main", a.commitHex, b.commitHex, pb)
        assertFalse(r.ok)
        assertEquals(a.commitHex, gitOk(bare, "rev-parse", "main"))
    }

    @Test fun pktLineRoundTrip() {
        val e = PktLine.encode("hello\n")
        assertEquals("000ahello\n", String(e))
        val parsed = PktLine.parse(e + PktLine.FLUSH + PktLine.encode("x"))
        assertEquals(3, parsed.size); assertNull(parsed[1])
    }
}
