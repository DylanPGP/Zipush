package com.zipush.app.jvm

import com.zipush.app.core.Reports
import com.zipush.app.data.github.Job
import com.zipush.app.data.github.Release
import com.zipush.app.data.github.Run
import com.zipush.app.data.github.Step
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsTest {
    private val log = (1..200).joinToString("\n") { "2024-05-01T10:00:%02d.0000000Z step line $it".format(it % 60) } +
        "\n2024-05-01T10:01:00.0000000Z \u001B[31m##[error]Execution failed for task ':app:compileDebugKotlin'.\u001B[0m\n" +
        "2024-05-01T10:01:01.0000000Z e: Unresolved reference: Foo\n" + (1..100).joinToString("\n") { "tail $it" }

    @Test fun excerptKeepsErrorsAndStripsNoise() {
        val x = Reports.failureExcerpt(log)
        assertTrue(x.contains("##[error]Execution failed"))
        assertTrue(x.contains("Unresolved reference: Foo"))
        assertFalse(x.contains("\u001B"))
        assertFalse(x.contains("2024-05-01T"))
        assertFalse(x.contains("step line 3\n"))
        assertTrue(x.length < 1500)
    }

    @Test fun excerptFallsBackToTail() {
        val x = Reports.failureExcerpt((1..100).joinToString("\n") { "line $it" })
        assertTrue(x.endsWith("line 100")); assertFalse(x.contains("line 10\n"))
    }

    @Test fun excerptIsCapped() {
        val big = (1..2000).joinToString("\n") { "##[error] boom number $it with some padding text" }
        assertTrue(Reports.failureExcerpt(big, maxChars = 800).length <= 810)
    }

    @Test fun failureReportListsFailedJobOnly() {
        val run = Run(1, "Fix build", "CI", "completed", "failure", "push", "main", 7, "2024-05-01T10:00:00Z", "https://github.com/o/r/actions/runs/1")
        val jobs = listOf(
            Job(10, "build", "completed", "failure", listOf(Step("Checkout", "completed", "success"), Step("Compile", "completed", "failure"))),
            Job(11, "lint", "completed", "success", emptyList())
        )
        val t = Reports.failure("o/r", run, jobs, mapOf(10L to log))
        assertTrue(t.contains("Job: build")); assertTrue(t.contains("Failed step: Compile")); assertFalse(t.contains("Job: lint"))
        assertTrue(t.contains("```"))
    }

    @Test fun releaseReport() {
        val r = Release(1, "v1.2", "Big one", "- fixed things", false, true, "https://github.com/o/r/releases/tag/v1.2", "2024-05-01T00:00:00Z", emptyList())
        val t = Reports.release("o/r", r)
        assertTrue(t.startsWith("# o/r v1.2 - Big one")); assertTrue(t.contains("pre-release")); assertTrue(t.contains("- fixed things"))
    }
}
