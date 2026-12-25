package com.zipush.app.data

import com.zipush.app.core.Reports
import com.zipush.app.data.github.GitHubApi
import com.zipush.app.data.github.Run

class ReportService(private val api: GitHubApi) {
    private suspend fun <T> soft(default: T, block: suspend () -> T): T =
        try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { default }

    suspend fun repoReport(owner: String, name: String): String {
        val r = api.getRepo(owner, name)
        val langs = soft(emptyMap()) { api.languages(owner, name) }
        val rel = soft(null) { api.releases(owner, name).firstOrNull { !it.draft } }
        val commits = soft(emptyList()) { api.commits(owner, name, r.defaultBranch, 10) }
        val issues = soft(emptyList()) { api.openIssues(owner, name) }
        val labels = soft(emptyList()) { api.labels(owner, name).map { it.name } }
        val files = soft(emptyList()) { api.listContents(owner, name, "", r.defaultBranch).map { if (it.isDir) it.name + "/" else it.name } }
        return Reports.repo(r, langs, rel, commits, issues, labels, files)
    }

    suspend fun failureReport(owner: String, name: String, run: Run): String {
        val jobs = api.jobs(owner, name, run.id)
        val logs = HashMap<Long, String>()
        for (j in jobs.filter { it.conclusion == "failure" || it.conclusion == "timed_out" }.take(3)) {
            soft(null) { api.jobLog(owner, name, j.id) }?.let { logs[j.id] = it }
        }
        return Reports.failure("$owner/$name", run, jobs, logs)
    }

    suspend fun latestFailedRun(owner: String, name: String): Run? =
        api.runs(owner, name).firstOrNull { it.conclusion == "failure" || it.conclusion == "timed_out" }
}
