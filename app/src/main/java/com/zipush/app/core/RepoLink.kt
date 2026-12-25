package com.zipush.app.core

data class RepoLink(val owner: String, val repo: String, val rest: String?) {
    companion object {
        private val OWNER = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$")
        private val REPO = Regex("^[A-Za-z0-9._-]{1,100}$")

        fun parse(input: String): RepoLink? {
            var s = input.trim().substringBefore('#').substringBefore('?')
            if (s.isEmpty() || s.any { it.isWhitespace() }) return null
            when {
                s.startsWith("git@github.com:") -> s = s.removePrefix("git@github.com:")
                s.startsWith("https://") -> s = s.removePrefix("https://").let { hostAndPath(it) ?: return null }
                s.contains("://") -> return null
                s.startsWith("github.com/") || s.startsWith("www.github.com/") -> s = hostAndPath(s) ?: return null
            }
            val parts = s.trim('/').split('/').filter { it.isNotEmpty() }
            if (parts.size < 2) return null
            val owner = parts[0]
            val repo = parts[1].removeSuffix(".git")
            if (!OWNER.matches(owner) || !REPO.matches(repo) || repo == "." || repo == "..") return null
            var rest: String? = null
            if (parts.size >= 4 && (parts[2] == "tree" || parts[2] == "blob")) {
                val tail = parts.drop(3)
                if (tail.any { it == "." || it == ".." }) return null
                rest = tail.joinToString("/")
            }
            return RepoLink(owner, repo, rest)
        }

        private fun hostAndPath(s: String): String? {
            val host = s.substringBefore('/').lowercase()
            if (host != "github.com" && host != "www.github.com") return null
            return s.substringAfter('/', "")
        }
    }

    fun resolve(branches: Collection<String>): Pair<String?, String?> {
        val r = rest ?: return null to null
        val best = branches.filter { r == it || r.startsWith("$it/") }.maxByOrNull { it.length }
        val ref = best ?: r.substringBefore('/')
        val folder = r.removePrefix(ref).trim('/').ifEmpty { null }
        return ref to folder
    }
}

object Heat {
    const val FUTURE = -1

    fun firstDay(today: java.time.LocalDate, weeks: Int): java.time.LocalDate =
        today.minusDays((today.dayOfWeek.value % 7).toLong()).minusWeeks((weeks - 1).toLong())

    fun daily(dates: List<java.time.LocalDate>, today: java.time.LocalDate, weeks: Int): List<Int> {
        val start = firstDay(today, weeks)
        val per = dates.groupingBy { it }.eachCount()
        return List(weeks * 7) { i -> start.plusDays(i.toLong()).let { d -> if (d.isAfter(today)) FUTURE else per[d] ?: 0 } }
    }

    fun fillOlder(days: List<Int>, start: java.time.LocalDate, counted: java.time.LocalDate?, statsStart: java.time.LocalDate, stats: List<Int>): List<Int> =
        days.mapIndexed { i, v ->
            val d = start.plusDays(i.toLong())
            if (v < 0 || counted != null && d.isAfter(counted)) v
            else stats.getOrNull(java.time.temporal.ChronoUnit.DAYS.between(statsStart, d).toInt())?.let { maxOf(it, v) } ?: v
        }

    fun levels(counts: List<Int>): List<Int> {
        val max = counts.maxOrNull() ?: 0
        if (max <= 0) return counts.map { 0 }
        return counts.map { c -> if (c <= 0) 0 else (1 + (c - 1) * 4 / max).coerceIn(1, 4) }
    }
}
