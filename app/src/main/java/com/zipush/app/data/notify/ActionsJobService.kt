package com.zipush.app.data.notify

import android.app.job.JobParameters
import android.app.job.JobService
import com.zipush.app.ZipushApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ActionsJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = HashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val notifier = (application as ZipushApp).container.notifier
        running[params.jobId] = scope.launch {
            val again = try { notifier.check() } catch (e: CancellationException) { throw e } catch (_: Exception) { false }

            jobFinished(params, false)
            if (again) notifier.checkSoon(ActionsNotifier.RUNNING_SECONDS)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { running.remove(params.jobId)?.cancel(); return true }
}
