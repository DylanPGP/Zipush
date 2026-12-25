package com.zipush.app.core

import com.zipush.app.data.github.CommitInfo
import com.zipush.app.data.github.Issue
import com.zipush.app.data.github.Job
import com.zipush.app.data.github.Release
import com.zipush.app.data.github.Repo
import com.zipush.app.data.github.Run

object Reports {
    private fun date(s: String?) = s?.take(10) ?: "-"

    fun repo(
        r: Repo, languages: Map<String, Long>, latestRelease: Release?, commits: List<CommitInfo>,
        issues: List<Issue>, labels: List<String>, files: List<String>
    ): String = buildString {
        appendLine("# ${r.fullName}")
        appendLine()
        r.description?.takeIf { it.isNotBlank() }?.let { appendLine("> $it"); appendLine() }
        appendLine("- URL: ${r.htmlUrl}")
        appendLine("- Visibility: ${if (r.isPrivate) "private" else "public"}${if (r.archived) " (archived)" else ""}${if (r.fork) " (fork)" else ""}")
        appendLine("- Default branch: ${r.defaultBranch}")
        appendLine("- Last push: ${date(r.pushedAt ?: r.updatedAt)}  |  Created: ${date(r.createdAt)}")
        appendLine("- Size: ${formatSize(r.sizeKb * 1024)}  |  Stars: ${r.stars}  |  Forks: ${r.forks}  |  Open issues: ${r.openIssues}")
        r.license?.let { appendLine("- License: $it") }
        if (r.topics.isNotEmpty()) appendLine("- Topics: ${r.topics.joinToString(", ")}")
        r.homepage?.let { appendLine("- Homepage: $it") }
        if (languages.isNotEmpty()) {
            val total = languages.values.sum().coerceAtLeast(1)
            appendLine("- Languages: " + languages.entries.joinToString(", ") { "${it.key} ${"%.1f".format(it.value * 100.0 / total)}%" })
        } else r.language?.let { appendLine("- Language: $it") }
        latestRelease?.let { appendLine("- Latest release: ${it.tag}${it.name?.let { n -> " ($n)" } ?: ""} on ${date(it.date)}") }
        if (files.isNotEmpty()) { appendLine(); appendLine("## Files (root)"); files.forEach { appendLine("- $it") } }
        if (labels.isNotEmpty()) { appendLine(); appendLine("## Labels"); appendLine(labels.joinToString(", ")) }
        if (issues.isNotEmpty()) {
            appendLine(); appendLine("## Open issues (${issues.size}${if (issues.size >= 50) "+" else ""})")
            issues.take(15).forEach { appendLine("- #${it.number} ${it.title}${if (it.labels.isNotEmpty()) " [${it.labels.joinToString(", ")}]" else ""}") }
        }
        if (commits.isNotEmpty()) {
            appendLine(); appendLine("## Recent commits")
            commits.take(10).forEach { appendLine("- ${it.sha.take(7)} ${it.title} (${it.author}, ${date(it.date)})") }
        }
    }.trimEnd()

    fun release(repoFullName: String, r: Release): String = buildString {
        appendLine("# $repoFullName ${r.tag}${r.name?.takeIf { it.isNotBlank() && it != r.tag }?.let { " - $it" } ?: ""}")
        appendLine()
        appendLine("- Published: ${date(r.date)}${if (r.prerelease) "  (pre-release)" else ""}${if (r.draft) "  (draft)" else ""}")
        appendLine("- URL: ${r.htmlUrl}")
        if (r.assets.isNotEmpty()) {
            appendLine("- Assets:")
            r.assets.forEach { appendLine("  - ${it.name} (${formatSize(it.size)}, ${it.downloads} downloads)") }
        }
        r.body?.takeIf { it.isNotBlank() }?.let { appendLine(); appendLine("## Notes"); appendLine(it.trim()) }
    }.trimEnd()

    private val ANSI = Regex("\u001B\\[[0-9;]*[A-Za-z]")
    private val STAMP = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z ?")
    private val ERROR_LINE = Regex("(##\\[error\\]|\\berror\\b|\\bfailed\\b|\\bfailure\\b|exception|cannot find|unresolved reference|could not resolve|\\bFAILED\\b)", RegexOption.IGNORE_CASE)

    fun failureExcerpt(log: String, maxChars: Int = 5000, context: Int = 6): String {
        val lines = log.replace("\r", "").lineSequence().map { STAMP.replace(ANSI.replace(it, ""), "") }.toList()
        val hits = lines.indices.filter { ERROR_LINE.containsMatchIn(lines[it]) }
        val keep = sortedSetOf<Int>()

        val strong = hits.filter { lines[it].contains("##[error]") }
        val seeds = (if (strong.isNotEmpty()) strong else hits).take(8)
        for (i in seeds) for (j in (i - context)..(i + 2)) if (j in lines.indices) keep += j
        val picked = if (keep.isEmpty()) lines.takeLast(40) else keep.map { lines[it] }
        val text = picked.joinToString("\n").trim()
        return if (text.length <= maxChars) text else "...\n" + text.takeLast(maxChars)
    }

    fun failure(repoFullName: String, run: Run, jobs: List<Job>, logs: Map<Long, String>): String = buildString {
        appendLine("# Workflow failure: $repoFullName")
        appendLine()
        appendLine("- Workflow: ${run.workflowName} #${run.number}")
        appendLine("- Title: ${run.title}")
        appendLine("- Branch: ${run.branch}  |  Event: ${run.event}")
        appendLine("- Result: ${run.conclusion ?: run.status}  |  Date: ${date(run.createdAt)}")
        appendLine("- Run: ${run.htmlUrl}")
        val failed = jobs.filter { it.conclusion == "failure" || it.conclusion == "timed_out" || it.conclusion == "cancelled" }
        if (failed.isEmpty()) { appendLine(); appendLine("No failed jobs were reported.") }
        for (j in failed) {
            appendLine(); appendLine("## Job: ${j.name} (${j.conclusion})")
            val bad = j.steps.filter { it.conclusion == "failure" }
            if (bad.isNotEmpty()) appendLine("Failed step: " + bad.joinToString(", ") { it.name })
            val log = logs[j.id]
            if (log.isNullOrBlank()) appendLine("(log not available)")
            else { appendLine("```"); appendLine(failureExcerpt(log)); appendLine("```") }
        }
    }.trimEnd()
}
