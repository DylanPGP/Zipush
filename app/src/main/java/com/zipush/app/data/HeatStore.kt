package com.zipush.app.data

import com.zipush.app.core.Heat
import com.zipush.app.data.github.GitHubApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

class HeatStore(private val api: GitHubApi) {
    class Entry(val days: List<Int>, val stamp: String?, val version: Int, val date: LocalDate)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun cached(fullName: String): List<Int>? = cache[fullName]?.days

    fun invalidate() = _version.update { it + 1 }

    suspend fun load(owner: String, repo: String, stamp: String?): List<Int>? {
        val key = "$owner/$repo"
        val v = _version.value
        val today = LocalDate.now()
        cache[key]?.let { if (it.stamp == stamp && it.version == v && it.date == today) return it.days }
        return try {
            val zone = ZoneId.systemDefault()
            val start = Heat.firstDay(today, WEEKS)
            val (dates, all) = api.commitDates(owner, repo, start.atStartOfDay(zone).toInstant())
            val local = dates.map { it.atZone(zone).toLocalDate() }
            var days = Heat.daily(local, today, WEEKS)
            if (!all) api.commitActivity(owner, repo)?.let { (firstWeek, stats) -> days = Heat.fillOlder(days, start, local.minOrNull(), firstWeek, stats) }
            cache[key] = Entry(days, stamp, v, today)
            days
        } catch (e: CancellationException) { throw e } catch (_: Exception) { cache[key]?.days }
    }

    companion object { const val WEEKS = 26 }
}
