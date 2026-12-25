package com.zipush.app

import com.zipush.app.core.FileTree
import com.zipush.app.core.Heat
import com.zipush.app.core.RunWatch
import com.zipush.app.data.github.Run
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class V125Test {
    private val tue = LocalDate.of(2026, 12, 22)

    @Test fun gridIsWholeWeeksEndingThisWeek() {
        val d = Heat.daily(listOf(tue, tue, tue.minusDays(1), tue.minusYears(1)), tue, 26)
        assertEquals(182, d.size)
        val i = 25 * 7 + 2
        assertEquals(2, d[i]); assertEquals(1, d[i - 1]); assertEquals(3, d.filter { it > 0 }.sum())
        assertTrue(d.drop(i + 1).all { it == Heat.FUTURE }); assertEquals(4, d.count { it < 0 })
        assertEquals(java.time.DayOfWeek.SUNDAY, Heat.firstDay(tue, 26).dayOfWeek)
    }

    @Test fun sundayStartsANewColumn() {
        val sun = LocalDate.of(2026, 12, 20)
        val d = Heat.daily(listOf(sun), sun, 2)
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 0, 1, -1, -1, -1, -1, -1, -1), d)
    }

    @Test fun olderDaysComeFromStatistics() {
        val start = Heat.firstDay(tue, 2)
        val days = Heat.daily(listOf(tue, tue), tue, 2)
        val out = Heat.fillOlder(days, start, tue, start.minusDays(7), List(21) { it })
        assertEquals((7..15).toList(), out.take(9))
        assertEquals(16, out[9]); assertEquals(-1, out[10])
    }

    private val t0 = Instant.parse("2026-12-22T10:00:00Z")
    private fun run(id: Long, status: String, conclusion: String?, at: String, attempt: Int = 1) =
        Run(id, "t", "CI", status, conclusion, "push", "main", 1, at, "", at, attempt)

    @Test fun announcesOnlyNewFinishedRunsOfTheWantedKind() {
        val runs = listOf(
            run(1, "completed", "success", "2026-12-22T10:05:00Z"), run(2, "completed", "failure", "2026-12-22T10:06:00Z"),
            run(3, "completed", "failure", "2026-12-22T09:00:00Z"), run(4, "in_progress", null, "2026-12-22T10:06:00Z"),
            run(5, "completed", "cancelled", "2026-12-22T10:06:00Z"), run(6, "completed", "timed_out", "2026-12-22T10:07:00Z")
        )
        fun ids(done: Set<String>, ok: Boolean, bad: Boolean) = RunWatch.finished(runs, t0, done, ok, bad).map { it.id }
        assertEquals(listOf(1L, 2L, 6L), ids(emptySet(), true, true))
        assertEquals(listOf(2L, 6L), ids(emptySet(), false, true))
        assertEquals(listOf(1L), ids(emptySet(), true, false))
        assertEquals(listOf(1L, 6L), ids(setOf("2:1"), true, true))
    }

    @Test fun aRetriedRunIsAnnouncedAgain() {
        assertEquals(1, RunWatch.finished(listOf(run(2, "completed", "success", "2026-12-22T10:06:00Z", 2)), t0, setOf("2:1"), true, true).size)
    }

    @Test fun stuckRunsDoNotKeepPolling() {
        assertTrue(RunWatch.anyRunning(listOf(run(1, "in_progress", null, "2026-12-22T09:30:00Z")), t0))
        assertFalse(RunWatch.anyRunning(listOf(run(1, "queued", null, "2026-12-20T09:30:00Z"), run(2, "completed", "success", "2026-12-22T09:59:00Z")), t0))
    }

    @Test fun bigFoldersStartClosed() {
        val files = (1..200).map { "txt/n$it.txt" } + listOf("src/a.kt", "src/x/.env", "README.md")
        val rows = FileTree.rows(files, { it }, { it }, { it.endsWith(".env") })
        assertEquals(206, rows.size)
        val v = FileTree.visible(rows, emptySet())
        assertEquals(listOf("README.md", "src", "a.kt", "x", ".env", "txt"), v.map { it.name })
        assertEquals(200, v.last().files); assertEquals(1, v[1].flagged)
        assertEquals(206, FileTree.visible(rows, setOf("txt/")).size)
        assertEquals(listOf("README.md", "src", "txt"), FileTree.visible(rows, setOf("src/")).map { it.name })
    }
}
