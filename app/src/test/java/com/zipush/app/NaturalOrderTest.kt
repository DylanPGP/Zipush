package com.zipush.app

import com.zipush.app.core.FileTree
import com.zipush.app.core.NaturalOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class NaturalOrderTest {
    @Test fun twoHundredFilesInCountingOrder() {
        val want = (1..200).map { "$it.txt" }
        assertEquals(want, want.shuffled(java.util.Random(1)).sortedWith(NaturalOrder))
        val rows = FileTree.rows(want.shuffled(java.util.Random(2)).map { "docs/$it" }, { it }, { it }, { false })
        assertEquals(listOf("docs") + want, rows.map { it.name })
    }

    @Test fun mixedNames() {
        val want = listOf("a", "A1", "a2", "a02b", "a10", "b/1", "b/2", "b/10", "b-1", "v1.9", "v1.10", "99999999999999999999999")
        val got = want.shuffled(java.util.Random(3)).sortedWith(NaturalOrder)
        assertEquals(listOf("99999999999999999999999", "a", "A1", "a2", "a02b", "a10", "b/1", "b/2", "b/10", "b-1", "v1.9", "v1.10"), got)
    }

    @Test fun foldersStayTogether() {
        val names = listOf("A/1", "a/1", "A/2", "a/2", "a01/x", "a1/x", "a01/y", "a1/y")
        val folders = names.shuffled(java.util.Random(4)).sortedWith(NaturalOrder).map { it.substringBefore('/') }
        assertEquals(4, folders.zipWithNext().count { it.first != it.second } + 1)
    }
}
