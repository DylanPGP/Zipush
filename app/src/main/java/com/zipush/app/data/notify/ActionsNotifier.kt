package com.zipush.app.data.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zipush.app.MainActivity
import com.zipush.app.R
import com.zipush.app.core.RunWatch
import com.zipush.app.data.github.ErrorKind
import com.zipush.app.data.github.GitHubApi
import com.zipush.app.data.github.GitHubException
import com.zipush.app.data.github.Repo
import com.zipush.app.data.github.Run
import com.zipush.app.data.prefs.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

data class RunRef(val owner: String, val repo: String, val id: Long) {
    companion object {
        private val NAME = Regex("[A-Za-z0-9._-]{1,100}")

        fun from(i: Intent?): RunRef? {
            val o = i?.getStringExtra("run_owner") ?: return null
            val r = i.getStringExtra("run_repo") ?: return null
            val id = i.getLongExtra("run_id", 0L)
            val ok = id > 0 && NAME.matches(o) && NAME.matches(r) && r != "." && r != ".." && o != "." && o != ".."
            return if (ok) RunRef(o, r, id) else null
        }
    }
}

class ActionsNotifier(private val context: Context, private val api: GitHubApi, private val settings: SettingsStore, private val hasToken: () -> Boolean) {
    private val lock = Mutex()
    private val jobs get() = context.getSystemService(JobScheduler::class.java)
    private val enabled get() = settings.notifyRuns.value.let { it.success || it.failure }

    fun canNotify(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun sync() {
        if (!enabled) { jobs.cancel(PERIODIC); jobs.cancel(SOON); return }
        if (jobs.getPendingJob(PERIODIC) == null) {
            jobs.schedule(builder(PERIODIC).setPeriodic(15 * 60_000L).setPersisted(true).build())
        }
    }

    fun checkSoon(seconds: Long) {
        if (enabled) jobs.schedule(builder(SOON).setMinimumLatency(seconds * 1000).setOverrideDeadline(seconds * 1000 + 60_000).build())
    }

    private fun builder(id: Int) = JobInfo.Builder(id, ComponentName(context, ActionsJobService::class.java))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)

    suspend fun check(): Boolean = lock.withLock {
        val want = settings.notifyRuns.value
        if (!enabled || !hasToken()) return@withLock false
        val now = Instant.now()

        val since = maxOf(Instant.ofEpochMilli(settings.notifySince), Instant.ofEpochMilli(settings.notifyLastCheck).minusSeconds(600))
        val repos = api.recentlyPushed(REPOS).filter { !it.archived }
        var complete = true
        val found: List<Pair<Repo, List<Run>>> = coroutineScope {
            repos.map { r ->
                async {
                    try { r to api.runs(r.owner, r.name, 15) }
                    catch (e: CancellationException) { throw e }
                    catch (e: GitHubException) {
                        if (e.kind != ErrorKind.Forbidden && e.kind != ErrorKind.NotFound) complete = false
                        r to emptyList()
                    }
                }
            }.awaitAll()
        }
        for ((repo, runs) in found) {
            for (run in RunWatch.finished(runs, since, settings.notifyAnnounced, want.success, want.failure)) {
                settings.addAnnounced(RunWatch.key(run))
                show(repo, run)
            }
        }
        if (complete) settings.notifyLastCheck = now.toEpochMilli()
        found.any { RunWatch.anyRunning(it.second, now) }
    }

    private fun show(repo: Repo, run: Run) {
        if (!canNotify()) return

        val ctx = ContextCompat.getContextForLanguage(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.notify_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(context, MainActivity::class.java)
            .setAction("run:${run.id}")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("run_owner", repo.owner).putExtra("run_repo", repo.name).putExtra("run_id", run.id)
        val tap = PendingIntent.getActivity(context, run.id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = ctx.getString(if (RunWatch.isFailure(run)) R.string.notify_failed else R.string.notify_ok, run.workflowName)
        val text = "${repo.fullName} · ${run.title}"
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + if (run.branch.isNotEmpty()) "\n${run.branch} · #${run.number}" else ""))
            .setContentIntent(tap).setAutoCancel(true).build()
        manager.notify(run.id.hashCode(), n)
    }

    companion object {
        private const val CHANNEL = "actions"
        private const val PERIODIC = 1
        private const val SOON = 2
        private const val REPOS = 12
        const val RUNNING_SECONDS = 120L
    }
}
