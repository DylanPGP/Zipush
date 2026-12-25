package com.zipush.app.data.upload

import com.zipush.app.core.git.Change
import com.zipush.app.core.git.GitTransport
import com.zipush.app.core.git.PackPush
import com.zipush.app.core.git.Person
import com.zipush.app.core.git.ReceivePack
import com.zipush.app.core.git.Sha
import com.zipush.app.data.github.CommitResult
import com.zipush.app.data.github.ErrorKind
import com.zipush.app.data.github.GitHubApi
import com.zipush.app.data.github.GitHubException
import com.zipush.app.data.github.Repo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

class PackUnavailable(message: String) : Exception(message)

class PackFile(val path: String, val open: () -> InputStream)

object PackPusher {
    const val MAX_FILE_BYTES = 95L * 1024 * 1024

    private fun measure(f: PackFile): Long = f.open().use { input ->
        var n = 0L
        val buf = ByteArray(64 * 1024)
        while (true) { val r = input.read(buf); if (r < 0) break; n += r }
        n
    }

    suspend fun push(
        api: GitHubApi, transport: GitTransport, tmpDir: File, repo: Repo, branch: String,
        files: List<PackFile>, message: String, author: Person, committer: Person,
        onProgress: (Progress) -> Unit
    ): CommitResult = withContext(Dispatchers.IO) {
        require(files.isNotEmpty())
        onProgress(Progress(Phase.Preparing, 0, files.size))
        val owner = repo.owner
        val name = repo.name

        var head: String? = try { api.branchHead(owner, name, branch) }
        catch (e: GitHubException) { if (e.isEmptyRepository) null else throw e }
        var emptyRepo = false
        var target = branch
        var parent = head
        if (head == null) {
            val base = if (branch != repo.defaultBranch) {
                try { api.branchHead(owner, name, repo.defaultBranch) } catch (e: GitHubException) { if (e.isEmptyRepository) null else throw e }
            } else null
            if (base == null) { emptyRepo = true; target = repo.defaultBranch }
            parent = base
        }
        val oldHex = if (emptyRepo || head == null) Sha.ZERO else head

        var existing = emptyList<com.zipush.app.core.git.RemoteEntry>()
        var rootTree: String? = null
        if (parent != null) {
            rootTree = api.commitTreeSha(owner, name, parent)
            val (list, truncated) = api.recursiveTreeFull(owner, name, rootTree)
            if (truncated) throw PackUnavailable("The repository tree is too large for a packfile push")
            existing = list
        }

        val changes = files.map { f ->
            val size = measure(f)
            if (size > MAX_FILE_BYTES) throw PackUnavailable("${f.path} is larger than 95 MB")
            Change.Put(f.path, size, false, f.open)
        }
        val pack = File(tmpDir, "push-${System.nanoTime()}.pack")
        try {
            val prepared = PackPush.prepare(
                existing, rootTree, listOfNotNull(parent), changes, message, author, committer, pack
            ) { done, total -> onProgress(Progress(Phase.Blobs, done, total)) }
            onProgress(Progress(Phase.Sending, 0, 1))
            val report = ReceivePack.push(transport, "refs/heads/$target", oldHex, prepared.commitHex, pack)
            if (!report.ok) {
                val text = report.failureText()
                val kind = if (text.contains("protected", true) || text.contains("declined", true) || text.contains("permission", true))
                    ErrorKind.Forbidden else ErrorKind.Validation
                throw GitHubException(kind, 0, text.ifBlank { "push rejected" })
            }
            onProgress(Progress(Phase.Sending, 1, 1))
            CommitResult(prepared.commitHex, "https://github.com/$owner/$name/commit/${prepared.commitHex}")
        } catch (e: IllegalStateException) {
            throw GitHubException(ErrorKind.Conflict, 409, e.message ?: "Branch moved")
        } finally {
            pack.delete()
        }
    }
}
