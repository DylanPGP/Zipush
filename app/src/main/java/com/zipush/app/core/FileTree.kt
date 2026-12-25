package com.zipush.app.core

data class TreeRow<T>(val key: String, val depth: Int, val name: String, val item: T?, val files: Int = 0, val flagged: Int = 0)

object FileTree {
    const val AUTO_CLOSE = 20

    fun <T> rows(items: List<T>, id: (T) -> String, path: (T) -> String, flagged: (T) -> Boolean): List<TreeRow<T>> {
        val total = HashMap<String, Int>()
        val marks = HashMap<String, Int>()
        val sorted = items.map { it to path(it) }.sortedWith(compareBy(NaturalOrder) { it.second })
        for ((item, p) in sorted) folders(p).forEach { d ->
            total[d] = (total[d] ?: 0) + 1
            if (flagged(item)) marks[d] = (marks[d] ?: 0) + 1
        }
        val out = ArrayList<TreeRow<T>>()
        val seen = HashSet<String>()
        for ((item, p) in sorted) {
            folders(p).forEachIndexed { i, d ->
                if (seen.add(d)) out += TreeRow(d, i, d.trimEnd('/').substringAfterLast('/'), null, total[d] ?: 0, marks[d] ?: 0)
            }
            out += TreeRow("f:" + id(item), p.count { it == '/' }, p.substringAfterLast('/'), item)
        }
        return out
    }

    private fun folders(path: String): List<String> = path.indices.filter { path[it] == '/' }.map { path.substring(0, it + 1) }

    fun isOpen(row: TreeRow<*>, toggled: Set<String>): Boolean = (row.files <= AUTO_CLOSE) != (row.key in toggled)

    fun <T> visible(rows: List<TreeRow<T>>, toggled: Set<String>): List<TreeRow<T>> {
        val out = ArrayList<TreeRow<T>>()
        var closedAt = Int.MAX_VALUE
        for (r in rows) {
            if (r.depth > closedAt) continue
            closedAt = Int.MAX_VALUE
            out += r
            if (r.item == null && !isOpen(r, toggled)) closedAt = r.depth
        }
        return out
    }
}
