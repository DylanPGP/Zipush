package com.zipush.app.data.upload

import com.zipush.app.core.Limits
import com.zipush.app.data.github.CommitIdentity
import com.zipush.app.data.github.CommitResult
import com.zipush.app.data.github.GitHubApi
import com.zipush.app.data.github.GitHubException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicInteger

class UploadFile(val path: String, val open: () -> InputStream)

enum class Phase { Preparing, Blobs, Trees, Committing, Sending }

data class Progress(val phase: Phase, val done: Int, val total: Int)

object GitUploader {
    private fun readCapped(input: InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > Limits.MAX_FILE_BYTES) throw IOException("File exceeds ${Limits.MAX_FILE_BYTES / (1024 * 1024)} MB")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    suspend fun readFile(f: UploadFile): ByteArray = withContext(Dispatchers.IO) { f.open().use { readCapped(it) } }

    private fun blobEntry(path: String, sha: String): JSONObject =
        JSONObject().put("path", path).put("mode", "100644").put("type", "blob").put("sha", sha)

    fun deleteEntry(path: String): JSONObject =
        JSONObject().put("path", path).put("mode", "100644").put("type", "blob").put("sha", JSONObject.NULL)

    fun deleteEntries(folder: String, content: List<com.zipush.app.core.git.RemoteEntry>): List<JSONObject> =
        content.filter { it.type != "tree" }.map {
            JSONObject().put("path", "$folder/${it.path}").put("mode", it.mode).put("type", it.type).put("sha", JSONObject.NULL)
        }

    fun addEntry(path: String, blobSha: String): JSONObject = blobEntry(path, blobSha)

    suspend fun upload(
        api: GitHubApi, owner: String, repo: String, branch: String, defaultBranch: String,
        files: List<UploadFile>, message: String, identity: CommitIdentity,
        onProgress: (Progress) -> Unit
    ): CommitResult {
        require(files.isNotEmpty())
        onProgress(Progress(Phase.Preparing, 0, files.size))

        var emptyRepo = false
        var head: String? = try {
            api.branchHead(owner, repo, branch)
        } catch (e: GitHubException) {
            if (e.isEmptyRepository) { emptyRepo = true; null } else throw e
        }
        if (head == null && !emptyRepo) {
            if (branch == defaultBranch) {
                emptyRepo = true
            } else {
                val base = try {
                    api.branchHead(owner, repo, defaultBranch)
                } catch (e: GitHubException) {
                    if (e.isEmptyRepository) null else throw e
                }
                if (base == null) emptyRepo = true else {
                    api.createBranch(owner, repo, branch, base)
                    head = base
                }
            }
        }

        var target = branch
        var remaining = files
        if (emptyRepo) {
            val first = files.first()
            api.putFile(owner, repo, first.path, readFile(first), message, null, null, identity)
            target = defaultBranch
            remaining = files.drop(1)
            head = api.branchHead(owner, repo, target)
            if (remaining.isEmpty() || head == null) {
                return CommitResult(head.orEmpty(), "https://github.com/$owner/$repo/commit/${head.orEmpty()}")
            }
        }
        val headSha = head ?: throw GitHubException(com.zipush.app.data.github.ErrorKind.Other, 0, "Branch not found")

        val total = remaining.size
        val done = AtomicInteger(0)
        val gate = Semaphore(3)
        val entries = coroutineScope {
            remaining.map { f ->
                async {
                    gate.withPermit {
                        val sha = api.createBlob(owner, repo, readFile(f))
                        onProgress(Progress(Phase.Blobs, done.incrementAndGet(), total))
                        blobEntry(f.path, sha)
                    }
                }
            }.awaitAll()
        }
        return finish(api, owner, repo, target, headSha, entries, message, identity, onProgress)
    }

    suspend fun commitEntries(
        api: GitHubApi, owner: String, repo: String, branch: String, entries: List<JSONObject>,
        message: String, identity: CommitIdentity, onProgress: (Progress) -> Unit = {}
    ): CommitResult {
        val head = api.branchHead(owner, repo, branch)
            ?: throw GitHubException(com.zipush.app.data.github.ErrorKind.NotFound, 404, "Branch not found")
        return finish(api, owner, repo, branch, head, entries, message, identity, onProgress)
    }

    private suspend fun finish(
        api: GitHubApi, owner: String, repo: String, branch: String, head: String, entries: List<JSONObject>,
        message: String, identity: CommitIdentity, onProgress: (Progress) -> Unit
    ): CommitResult {
        var tree = api.commitTreeSha(owner, repo, head)
        val chunks = entries.chunked(100)
        chunks.forEachIndexed { i, chunk ->
            tree = api.createTree(owner, repo, tree, chunk)
            onProgress(Progress(Phase.Trees, i + 1, chunks.size))
        }
        onProgress(Progress(Phase.Committing, 0, 1))
        val commit = api.createCommit(owner, repo, message, tree, head, identity)
        api.updateBranch(owner, repo, branch, commit)
        onProgress(Progress(Phase.Committing, 1, 1))
        return CommitResult(commit, "https://github.com/$owner/$repo/commit/$commit")
    }
}
