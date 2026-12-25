package com.zipush.app.data.github

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) else response.close()
        }
    })
}

internal fun encPath(path: String): String =
    path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

internal fun encQuery(s: String): String = URLEncoder.encode(s, "UTF-8")

private class StreamBody(
    private val type: MediaType?,
    private val length: Long,
    private val open: () -> InputStream,
    private val onProgress: (Long) -> Unit
) : RequestBody() {
    override fun contentType() = type
    override fun contentLength() = length
    override fun writeTo(sink: BufferedSink) {
        open().use { input ->
            val buf = ByteArray(32 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                sink.write(buf, 0, n)
                total += n
                onProgress(total)
            }
        }
    }
}

class GitHubApi(private val client: OkHttpClient, private val tokenProvider: () -> String?) {
    @Volatile var onChange: ((String) -> Unit)? = null

    class Resp(val code: Int, val headers: Headers, val body: String)

    companion object {
        const val BASE = "https://api.github.com"
        const val UPLOADS = "https://uploads.github.com"
        const val ACCEPT_JSON = "application/vnd.github+json"
        const val ACCEPT_BINARY = "application/octet-stream"
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private fun builder(url: String, token: String?): Request.Builder {
        require(url.startsWith("$BASE/") || url.startsWith("$UPLOADS/")) { "Blocked non-GitHub URL" }

        require(url.substringBefore('?').split('/').none { it == ".." || it == "." }) { "Blocked path traversal in URL" }
        val b = Request.Builder().url(url)
            .header("Accept", ACCEPT_JSON)
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Zipush-Android")
        if (token != null) b.header("Authorization", "Bearer $token")
        return b
    }

    private suspend fun execute(call: Call): Response {
        try {
            return call.await()
        } catch (e: IOException) {
            throw GitHubException(ErrorKind.Network, 0, e.message ?: "I/O error")
        }
    }

    private fun mapError(r: Response, text: String): GitHubException {
        val msg = runCatching { JSONObject(text).optString("message") }.getOrDefault("")
            .ifBlank { r.message.ifBlank { "HTTP ${r.code}" } }
        val remaining = r.header("x-ratelimit-remaining")
        val reset = r.header("x-ratelimit-reset")?.toLongOrNull()
        val kind = when (r.code) {
            401 -> ErrorKind.Unauthorized
            403, 429 ->
                if (r.code == 429 || remaining == "0" || r.header("retry-after") != null ||
                    msg.contains("rate limit", ignoreCase = true)
                ) ErrorKind.RateLimited else ErrorKind.Forbidden
            404 -> ErrorKind.NotFound
            409 -> ErrorKind.Conflict
            422 -> ErrorKind.Validation
            else -> ErrorKind.Other
        }
        return GitHubException(kind, r.code, msg, r.header("x-accepted-github-permissions"), reset)
    }

    suspend fun call(
        method: String,
        path: String,
        json: JSONObject? = null,
        token: String? = tokenProvider()
    ): Resp = withContext(Dispatchers.IO) {
        val body: RequestBody? = when {
            json != null -> json.toString().toRequestBody(JSON_TYPE)
            method == "GET" || method == "DELETE" -> null
            else -> ByteArray(0).toRequestBody(null)
        }
        val req = builder(BASE + path, token).method(method, body).build()
        execute(client.newCall(req)).use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw mapError(r, text)
            if (method != "GET") onChange?.invoke(path)
            Resp(r.code, r.headers, text)
        }
    }

    private suspend fun paged(path: String, key: String? = null, maxPages: Int = 10): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        val sep = if (path.contains("?")) "&" else "?"
        for (page in 1..maxPages) {
            val body = call("GET", "${path}${sep}per_page=100&page=$page").body
            val arr = if (key == null) JSONArray(body) else (JSONObject(body).optJSONArray(key) ?: JSONArray())
            out += arr.objects()
            if (arr.length() < 100) break
        }
        return out
    }

    suspend fun getUser(token: String? = null): Pair<GhUser, Headers> {
        val r = call("GET", "/user", token = token ?: tokenProvider())
        return GhUser.from(JSONObject(r.body)) to r.headers
    }

    suspend fun updateProfile(u: ProfileUpdate): GhUser {
        val body = JSONObject()
            .put("name", u.name).put("bio", u.bio).put("company", u.company).put("location", u.location)
            .put("blog", u.blog).put("twitter_username", u.twitter).put("email", u.publicEmail).put("hireable", u.hireable)
        return GhUser.from(JSONObject(call("PATCH", "/user", body).body))
    }

    suspend fun listRepos(): List<Repo> =
        paged("/user/repos?sort=pushed&affiliation=owner,collaborator,organization_member").map { Repo.from(it) }

    suspend fun getRepo(owner: String, repo: String): Repo =
        Repo.from(JSONObject(call("GET", "/repos/$owner/$repo").body))

    suspend fun commitDates(owner: String, repo: String, since: java.time.Instant, maxPages: Int = 4): Pair<List<java.time.Instant>, Boolean> {
        val out = ArrayList<java.time.Instant>()
        for (page in 1..maxPages) {
            val arr = try {
                JSONArray(call("GET", "/repos/$owner/$repo/commits?since=${encQuery(since.truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString())}&per_page=100&page=$page").body)
            } catch (e: GitHubException) { if (e.isEmptyRepository) JSONArray() else throw e }
            arr.objects().forEach { j -> CommitInfo.from(j).date?.let { d -> runCatching { java.time.Instant.parse(d) }.getOrNull() }?.let { out += it } }
            if (arr.length() < 100) return out to true
        }
        return out to false
    }

    suspend fun commitActivity(owner: String, repo: String): Pair<java.time.LocalDate, List<Int>>? {
        val r = call("GET", "/repos/$owner/$repo/stats/commit_activity")
        if (r.code != 200 || r.body.isBlank()) return null
        val weeks = JSONArray(r.body).objects()
        val first = weeks.firstOrNull()?.optLong("week")?.takeIf { it > 0 } ?: return null
        val days = weeks.flatMap { w -> w.optJSONArray("days").let { d -> List(7) { d?.optInt(it) ?: 0 } } }
        return java.time.Instant.ofEpochSecond(first).atZone(java.time.ZoneOffset.UTC).toLocalDate() to days
    }

    suspend fun recentlyPushed(count: Int): List<Repo> =
        JSONArray(call("GET", "/user/repos?sort=pushed&per_page=$count&affiliation=owner,collaborator,organization_member").body).objects().map { Repo.from(it) }

    suspend fun languages(owner: String, repo: String): Map<String, Long> {
        val o = JSONObject(call("GET", "/repos/$owner/$repo/languages").body)
        return o.keys().asSequence().associateWith { o.optLong(it) }.entries.sortedByDescending { it.value }.associate { it.key to it.value }
    }

    suspend fun labels(owner: String, repo: String): List<Label> =
        JSONArray(call("GET", "/repos/$owner/$repo/labels?per_page=100").body).objects().map { Label.from(it) }

    suspend fun openIssues(owner: String, repo: String, perPage: Int = 50): List<Issue> =
        JSONArray(call("GET", "/repos/$owner/$repo/issues?state=open&per_page=$perPage").body).objects()
            .filter { !it.has("pull_request") }.map { Issue.from(it) }

    private suspend fun countOf(path: String): Int {
        val r = call("GET", path + (if ('?' in path) "&" else "?") + "per_page=1")
        return com.zipush.app.core.LinkHeader.lastPage(r.headers["link"]) ?: JSONArray(r.body).length()
    }

    suspend fun repoCounts(r: Repo, ref: String): RepoCounts = kotlinx.coroutines.coroutineScope {
        val base = "/repos/${r.owner}/${r.name}"
        fun <T> soft(block: suspend () -> T) = async {
            try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
        }
        val branches = soft { countOf("$base/branches") }
        val tags = soft { countOf("$base/tags") }
        val releases = soft { countOf("$base/releases") }
        val pulls = soft { countOf("$base/pulls?state=open") }
        val workflows = soft { JSONObject(call("GET", "$base/actions/workflows?per_page=1").body).optInt("total_count") }
        val files = soft {
            val tree = JSONArray(call("GET", "$base/commits?sha=${encQuery(ref)}&per_page=1").body)
                .getJSONObject(0).getJSONObject("commit").getJSONObject("tree").getString("sha")
            recursiveTree(r.owner, r.name, tree).let { (map, cut) -> map.size to cut }
        }
        val f = files.await()
        RepoCounts(
            branches = branches.await(), tags = tags.await(), files = f?.first, filesTruncated = f?.second == true,
            releases = releases.await(), workflows = workflows.await(),

            openIssues = pulls.await()?.let { (r.openIssues - it).coerceAtLeast(0) }
        )
    }

    suspend fun createRepo(name: String, description: String, isPrivate: Boolean, autoInit: Boolean): Repo {
        val body = JSONObject().put("name", name).put("private", isPrivate).put("auto_init", autoInit)
        if (description.isNotBlank()) body.put("description", description)
        return Repo.from(JSONObject(call("POST", "/user/repos", body).body))
    }

    suspend fun updateDescription(owner: String, repo: String, description: String): Repo =
        Repo.from(JSONObject(call("PATCH", "/repos/$owner/$repo", JSONObject().put("description", description)).body))

    suspend fun updateRepo(owner: String, repo: String, name: String? = null, isPrivate: Boolean? = null, archived: Boolean? = null): Repo {
        val body = JSONObject()
        name?.let { body.put("name", it) }
        isPrivate?.let { body.put("private", it) }
        archived?.let { body.put("archived", it) }
        return Repo.from(JSONObject(call("PATCH", "/repos/$owner/$repo", body).body))
    }

    suspend fun isStarred(owner: String, repo: String): Boolean = try {
        call("GET", "/user/starred/$owner/$repo"); true
    } catch (e: GitHubException) { if (e.kind == ErrorKind.NotFound) false else throw e }

    suspend fun setStarred(owner: String, repo: String, starred: Boolean) {
        call(if (starred) "PUT" else "DELETE", "/user/starred/$owner/$repo")
    }

    suspend fun forkRepo(owner: String, repo: String): Repo =
        Repo.from(JSONObject(call("POST", "/repos/$owner/$repo/forks", JSONObject()).body))

    suspend fun commits(owner: String, repo: String, branch: String, perPage: Int = 40): List<CommitInfo> =
        JSONArray(call("GET", "/repos/$owner/$repo/commits?sha=${encQuery(branch)}&per_page=$perPage").body).objects().map { CommitInfo.from(it) }

    suspend fun deleteBranch(owner: String, repo: String, branch: String) {
        call("DELETE", "/repos/$owner/$repo/git/refs/heads/${encPath(branch)}")
    }

    suspend fun deleteRepo(owner: String, repo: String) {
        call("DELETE", "/repos/$owner/$repo")
    }

    suspend fun branches(owner: String, repo: String): List<String> =
        paged("/repos/$owner/$repo/branches", maxPages = 3).map { it.optString("name") }

    suspend fun listContents(owner: String, repo: String, path: String, ref: String): List<Entry> {
        val p = if (path.isEmpty()) "" else "/" + encPath(path)
        val body = call("GET", "/repos/$owner/$repo/contents$p?ref=${encQuery(ref)}").body
        return if (body.trimStart().startsWith("[")) JSONArray(body).objects().map { Entry.from(it) }
        else listOf(Entry.from(JSONObject(body)))
    }

    suspend fun getFile(owner: String, repo: String, path: String, ref: String): FileData {
        val meta = JSONObject(call("GET", "/repos/$owner/$repo/contents/${encPath(path)}?ref=${encQuery(ref)}").body)
        if (meta.optString("type") != "file") throw GitHubException(ErrorKind.Validation, 422, "Not a regular file")
        val sha = meta.optString("sha")
        return FileData(sha, meta.optLong("size"), blob(owner, repo, sha))
    }

    suspend fun blob(owner: String, repo: String, sha: String): ByteArray {
        val j = JSONObject(call("GET", "/repos/$owner/$repo/git/blobs/$sha").body)
        return Base64.decode(j.optString("content"), Base64.DEFAULT)
    }

    suspend fun putFile(
        owner: String, repo: String, path: String, bytes: ByteArray, message: String,
        branch: String?, sha: String?, identity: CommitIdentity
    ): CommitResult {
        val body = JSONObject().put("message", message)
            .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
        if (branch != null) body.put("branch", branch)
        if (sha != null) body.put("sha", sha)
        identity.author?.let { body.put("author", it) }
        identity.committer?.let { body.put("committer", it) }
        val r = JSONObject(call("PUT", "/repos/$owner/$repo/contents/${encPath(path)}", body).body)
        val commit = r.optJSONObject("commit")
        return CommitResult(commit?.optString("sha").orEmpty(), commit?.optString("html_url").orEmpty())
    }

    suspend fun deleteFile(
        owner: String, repo: String, path: String, sha: String, message: String,
        branch: String, identity: CommitIdentity
    ): CommitResult {
        val body = JSONObject().put("message", message).put("sha", sha).put("branch", branch)
        identity.author?.let { body.put("author", it) }
        identity.committer?.let { body.put("committer", it) }
        val r = JSONObject(call("DELETE", "/repos/$owner/$repo/contents/${encPath(path)}", body).body)
        val commit = r.optJSONObject("commit")
        return CommitResult(commit?.optString("sha").orEmpty(), commit?.optString("html_url").orEmpty())
    }

    suspend fun branchHead(owner: String, repo: String, branch: String): String? = try {
        JSONObject(call("GET", "/repos/$owner/$repo/git/ref/heads/${encPath(branch)}").body)
            .getJSONObject("object").getString("sha")
    } catch (e: GitHubException) {
        if (e.kind == ErrorKind.NotFound) null else throw e
    }

    suspend fun createBranch(owner: String, repo: String, branch: String, fromSha: String) {
        call("POST", "/repos/$owner/$repo/git/refs", JSONObject().put("ref", "refs/heads/$branch").put("sha", fromSha))
    }

    suspend fun commitTreeSha(owner: String, repo: String, commitSha: String): String =
        JSONObject(call("GET", "/repos/$owner/$repo/git/commits/$commitSha").body).getJSONObject("tree").getString("sha")

    suspend fun recursiveTree(owner: String, repo: String, treeSha: String): Pair<Map<String, String>, Boolean> {
        val j = JSONObject(call("GET", "/repos/$owner/$repo/git/trees/$treeSha?recursive=1").body)
        val map = HashMap<String, String>()
        (j.optJSONArray("tree") ?: JSONArray()).objects().forEach {
            if (it.optString("type") == "blob") map[it.optString("path")] = it.optString("sha")
        }
        return map to j.optBoolean("truncated")
    }

    suspend fun recursiveTreeFull(owner: String, repo: String, treeSha: String): Pair<List<com.zipush.app.core.git.RemoteEntry>, Boolean> {
        val j = JSONObject(call("GET", "/repos/$owner/$repo/git/trees/$treeSha?recursive=1").body)
        val list = (j.optJSONArray("tree") ?: JSONArray()).objects().map {
            com.zipush.app.core.git.RemoteEntry(it.optString("path"), it.optString("mode"), it.optString("type"), it.optString("sha"))
        }
        return list to j.optBoolean("truncated")
    }

    suspend fun createBlob(owner: String, repo: String, bytes: ByteArray): String {
        val body = JSONObject().put("content", Base64.encodeToString(bytes, Base64.NO_WRAP)).put("encoding", "base64")
        return JSONObject(call("POST", "/repos/$owner/$repo/git/blobs", body).body).getString("sha")
    }

    suspend fun createTree(owner: String, repo: String, baseTree: String, entries: List<JSONObject>): String {
        val body = JSONObject().put("base_tree", baseTree).put("tree", JSONArray(entries))
        return JSONObject(call("POST", "/repos/$owner/$repo/git/trees", body).body).getString("sha")
    }

    suspend fun createCommit(
        owner: String, repo: String, message: String, tree: String, parent: String, identity: CommitIdentity
    ): String {
        val body = JSONObject().put("message", message).put("tree", tree).put("parents", JSONArray().put(parent))
        identity.author?.let { body.put("author", it) }
        identity.committer?.let { body.put("committer", it) }
        return JSONObject(call("POST", "/repos/$owner/$repo/git/commits", body).body).getString("sha")
    }

    suspend fun updateBranch(owner: String, repo: String, branch: String, sha: String) {
        call("PATCH", "/repos/$owner/$repo/git/refs/heads/${encPath(branch)}", JSONObject().put("sha", sha).put("force", false))
    }

    suspend fun workflows(owner: String, repo: String): List<Workflow> =
        paged("/repos/$owner/$repo/actions/workflows", "workflows", 3).map { Workflow.from(it) }

    suspend fun runs(owner: String, repo: String, perPage: Int = 30): List<Run> {
        val body = call("GET", "/repos/$owner/$repo/actions/runs?per_page=$perPage").body
        return (JSONObject(body).optJSONArray("workflow_runs") ?: JSONArray()).objects().map { Run.from(it) }
    }

    suspend fun run(owner: String, repo: String, id: Long): Run =
        Run.from(JSONObject(call("GET", "/repos/$owner/$repo/actions/runs/$id").body))

    suspend fun jobs(owner: String, repo: String, runId: Long): List<Job> {
        val body = call("GET", "/repos/$owner/$repo/actions/runs/$runId/jobs?per_page=100").body
        return (JSONObject(body).optJSONArray("jobs") ?: JSONArray()).objects().map { Job.from(it) }
    }

    suspend fun jobLog(owner: String, repo: String, jobId: Long): String =
        call("GET", "/repos/$owner/$repo/actions/jobs/$jobId/logs").body

    suspend fun artifacts(owner: String, repo: String, runId: Long): List<Artifact> {
        val body = call("GET", "/repos/$owner/$repo/actions/runs/$runId/artifacts?per_page=100").body
        return (JSONObject(body).optJSONArray("artifacts") ?: JSONArray()).objects().map { Artifact.from(it) }
    }

    suspend fun dispatchWorkflow(owner: String, repo: String, workflowId: Long, ref: String) {
        call("POST", "/repos/$owner/$repo/actions/workflows/$workflowId/dispatches", JSONObject().put("ref", ref))
    }

    suspend fun setWorkflowEnabled(owner: String, repo: String, workflowId: Long, enabled: Boolean) {
        call("PUT", "/repos/$owner/$repo/actions/workflows/$workflowId/" + if (enabled) "enable" else "disable")
    }

    suspend fun releases(owner: String, repo: String): List<Release> =
        paged("/repos/$owner/$repo/releases", maxPages = 3).map { Release.from(it) }

    suspend fun createRelease(
        owner: String, repo: String, tag: String, target: String, name: String, notes: String,
        draft: Boolean, prerelease: Boolean
    ): Release {
        val body = JSONObject().put("tag_name", tag).put("target_commitish", target)
            .put("name", name).put("body", notes).put("draft", draft).put("prerelease", prerelease)
        return Release.from(JSONObject(call("POST", "/repos/$owner/$repo/releases", body).body))
    }

    suspend fun deleteRelease(owner: String, repo: String, id: Long) {
        call("DELETE", "/repos/$owner/$repo/releases/$id")
    }

    suspend fun deleteAsset(owner: String, repo: String, id: Long) {
        call("DELETE", "/repos/$owner/$repo/releases/assets/$id")
    }

    suspend fun uploadReleaseAsset(
        owner: String, repo: String, releaseId: Long, name: String, mime: String, length: Long,
        open: () -> InputStream, onProgress: (Long) -> Unit
    ): Asset = withContext(Dispatchers.IO) {
        val url = "$UPLOADS/repos/$owner/$repo/releases/$releaseId/assets?name=${encQuery(name)}"
        val body = StreamBody(mime.toMediaTypeOrNull(), length, open, onProgress)
        val req = builder(url, tokenProvider()).post(body).build()
        execute(client.newCall(req)).use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw mapError(r, text)
            Asset.from(JSONObject(text))
        }
    }

    suspend fun downloadAsset(owner: String, repo: String, id: Long, out: OutputStream) =
        downloadTo("/repos/$owner/$repo/releases/assets/$id", out, ACCEPT_BINARY)

    suspend fun downloadArtifact(owner: String, repo: String, id: Long, out: OutputStream) =
        downloadTo("/repos/$owner/$repo/actions/artifacts/$id/zip", out)

    fun zipballPath(owner: String, repo: String, ref: String) = "/repos/$owner/$repo/zipball/${encPath(ref)}"

    suspend fun downloadTo(path: String, out: OutputStream, accept: String = ACCEPT_JSON, onBytes: (Long) -> Unit = {}) = withContext(Dispatchers.IO) {
        val req = builder(BASE + path, tokenProvider()).header("Accept", accept).get().build()
        execute(client.newCall(req)).use { r ->
            if (!r.isSuccessful) throw mapError(r, r.body?.string().orEmpty())
            val input = r.body?.byteStream() ?: throw GitHubException(ErrorKind.Other, r.code, "Empty response")
            input.use {
                val buf = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = it.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    total += n
                    onBytes(total)
                }
            }
        }
    }
}
