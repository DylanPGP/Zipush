package com.zipush.app.core

object ZipPaths {
    fun relative(entryName: String, prefix: String = ""): String? {
        val safe = PathSafety.normalizeEntry(entryName) ?: return null
        val inner = safe.substringAfter('/', "")
        if (inner.isEmpty()) return null
        if (prefix.isEmpty()) return inner
        val p = prefix.trim('/')
        if (inner == p) return null
        if (!inner.startsWith("$p/")) return null
        return inner.removePrefix("$p/").ifEmpty { null }
    }

    fun zipName(repo: String, ref: String, folder: String = ""): String {
        fun clean(s: String) = s.replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-', '.').ifEmpty { "x" }
        val parts = listOf(repo, folder.substringAfterLast('/'), ref).filter { it.isNotEmpty() }.map(::clean)
        return parts.joinToString("-") + ".zip"
    }
}
