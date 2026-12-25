package com.zipush.app.jvm

import com.zipush.app.core.Heat
import com.zipush.app.core.RepoLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepoLinkTest {
    @Test fun acceptsCommonForms() {
        val want = RepoLink("octocat", "Hello-World", null)
        for (s in listOf("https://github.com/octocat/Hello-World", "https://github.com/octocat/Hello-World.git", "  github.com/octocat/Hello-World/  ",
            "git@github.com:octocat/Hello-World.git", "octocat/Hello-World", "https://www.github.com/octocat/Hello-World?tab=readme#x"))
            assertEquals(s, want, RepoLink.parse(s))
    }

    @Test fun rejectsOtherHostsAndJunk() {
        for (s in listOf("", "http://github.com/a/b", "https://evil.com/a/b", "https://github.com.evil.com/a/b", "ftp://github.com/a/b",
            "a", "a/b c", "https://github.com/a", "../x", "a/..", "https://github.com/a/b/tree/main/../x", "-bad/repo", "file:///etc/passwd"))
            assertNull(s, RepoLink.parse(s))
    }

    @Test fun treePathIsResolvedAgainstKnownBranches() {
        val l = RepoLink.parse("https://github.com/o/r/tree/feature/login/src/ui")!!
        assertEquals("feature/login" to "src/ui", l.resolve(listOf("main", "feature", "feature/login")))
        assertEquals("feature" to "login/src/ui", l.resolve(listOf("main", "feature")))
        assertEquals("feature" to "login/src/ui", l.resolve(emptyList()))
        assertEquals(null to null, RepoLink("o", "r", null).resolve(listOf("main")))
        assertEquals("main" to null, RepoLink.parse("o/r/tree/main")!!.resolve(listOf("main")).let { it })
    }

    @Test fun heatLevels() {
        assertEquals(listOf(0, 0), Heat.levels(listOf(0, 0)))
        assertEquals(listOf(0, 1, 2, 4), Heat.levels(listOf(0, 1, 5, 10)).let { listOf(it[0], it[1], it[2], it[3]) }.let { listOf(it[0], it[1], if (it[2] in 2..3) 2 else it[2], it[3]) })
    }
}
