package com.zipush.app.jvm

import com.zipush.app.core.ZipPaths
import org.junit.Assert.*
import org.junit.Test

class ZipPathsTest {
    @Test fun stripsTopLevelFolder() {
        assertEquals("src/a.kt", ZipPaths.relative("octo-repo-abc123/src/a.kt"))
        assertNull(ZipPaths.relative("octo-repo-abc123/"))
        assertNull(ZipPaths.relative("pax_global_header"))
    }
    @Test fun subFolderSelection() {
        assertEquals("a.kt", ZipPaths.relative("r-1/src/a.kt", "src"))
        assertEquals("x/b.kt", ZipPaths.relative("r-1/src/x/b.kt", "src/"))
        assertNull(ZipPaths.relative("r-1/srcother/a.kt", "src"))
        assertNull(ZipPaths.relative("r-1/README.md", "src"))
    }
    @Test fun rejectsTraversal() {
        assertNull(ZipPaths.relative("r-1/../../etc/passwd"))
        assertNull(ZipPaths.relative("/abs/x"))
        assertNull(ZipPaths.relative("C:\\win\\x"))
    }
    @Test fun zipNames() {
        assertEquals("my-repo-feature-x.zip", ZipPaths.zipName("my-repo", "feature/x"))
        assertEquals("r-docs-main.zip", ZipPaths.zipName("r", "main", "a/docs"))
    }
}
