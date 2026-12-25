package com.zipush.app.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { System, Light, Dark }

data class NotifyRuns(val success: Boolean = false, val failure: Boolean = false)

data class Appearance(val mode: ThemeMode = ThemeMode.System)

class SettingsStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("zipush_prefs", Context.MODE_PRIVATE)

    private val _appearance = MutableStateFlow(loadAppearance())
    val appearance: StateFlow<Appearance> = _appearance.asStateFlow()

    private val _identity = MutableStateFlow(loadIdentity())
    val identity: StateFlow<GitIdentity> = _identity.asStateFlow()

    var lastRepo: String?
        get() = prefs.getString("last_repo", null)
        set(v) { prefs.edit().putString("last_repo", v).apply() }

    private val _notifyRuns = MutableStateFlow(NotifyRuns(prefs.getBoolean("notify_ok", false), prefs.getBoolean("notify_fail", false)))
    val notifyRuns: StateFlow<NotifyRuns> = _notifyRuns.asStateFlow()

    fun saveNotifyRuns(n: NotifyRuns) {
        val old = _notifyRuns.value
        val e = prefs.edit().putBoolean("notify_ok", n.success).putBoolean("notify_fail", n.failure)

        if ((n.success && !old.success) || (n.failure && !old.failure)) e.putLong("notify_since", System.currentTimeMillis())
        e.apply()
        _notifyRuns.value = n
    }

    val notifySince: Long get() = prefs.getLong("notify_since", 0L)
    var notifyLastCheck: Long
        get() = prefs.getLong("notify_last", 0L)
        set(v) { prefs.edit().putLong("notify_last", v).apply() }
    val notifyAnnounced: Set<String> get() = prefs.getString("notify_done", "").orEmpty().split(',').toSet()
    fun addAnnounced(key: String) {
        val next = (prefs.getString("notify_done", "").orEmpty().split(',').filter { it.isNotEmpty() } + key).takeLast(300)
        prefs.edit().putString("notify_done", next.joinToString(",")).apply()
    }

    private fun loadAppearance(): Appearance = Appearance(
        mode = runCatching { ThemeMode.valueOf(prefs.getString("mode", "System")!!) }.getOrDefault(ThemeMode.System)
    )

    fun saveAppearance(a: Appearance) {
        prefs.edit().putString("mode", a.mode.name).apply()
        _appearance.value = a
    }

    private fun loadIdentity() = GitIdentity(
        authorName = prefs.getString("id_author_name", "").orEmpty(),
        authorEmail = prefs.getString("id_author_email", "").orEmpty(),
        committerName = prefs.getString("id_committer_name", "").orEmpty(),
        committerEmail = prefs.getString("id_committer_email", "").orEmpty(),
        authorDate = prefs.getString("id_author_date", "").orEmpty(),
        committerDate = prefs.getString("id_committer_date", "").orEmpty(),
        defaultMessage = prefs.getString("id_default_message", "").orEmpty()
    )

    fun saveIdentity(i: GitIdentity) {
        prefs.edit()
            .putString("id_author_name", i.authorName)
            .putString("id_author_email", i.authorEmail)
            .putString("id_committer_name", i.committerName)
            .putString("id_committer_email", i.committerEmail)
            .putString("id_author_date", i.authorDate)
            .putString("id_committer_date", i.committerDate)
            .putString("id_default_message", i.defaultMessage)
            .apply()
        _identity.value = i
    }
}
