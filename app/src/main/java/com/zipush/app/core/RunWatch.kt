package com.zipush.app.core

import com.zipush.app.data.github.Run
import java.time.Duration
import java.time.Instant

object RunWatch {
    private val failed = setOf("failure", "timed_out", "startup_failure")

    fun key(r: Run) = "${r.id}:${r.attempt}"
    fun isFailure(r: Run) = r.conclusion in failed

    fun finished(runs: List<Run>, since: Instant, announced: Set<String>, onSuccess: Boolean, onFailure: Boolean): List<Run> = runs.filter { r ->
        r.status == "completed" && key(r) !in announced &&
            ((onFailure && isFailure(r)) || (onSuccess && r.conclusion == "success")) &&
            time(r.updatedAt)?.let { !it.isBefore(since) } == true
    }

    fun anyRunning(runs: List<Run>, now: Instant): Boolean = runs.any { r ->
        r.status in setOf("queued", "in_progress", "requested", "pending") &&
            time(r.updatedAt ?: r.createdAt)?.let { Duration.between(it, now) < Duration.ofHours(2) } == true
    }

    private fun time(s: String?): Instant? = s?.let { runCatching { Instant.parse(it) }.getOrNull() }
}
