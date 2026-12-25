package com.zipush.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.core.formatSize
import com.zipush.app.data.github.Job
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.ErrorBox
import com.zipush.app.ui.Load
import com.zipush.app.ui.LoadingBox
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.SectionTitle
import com.zipush.app.ui.Tag
import com.zipush.app.ui.describeError
import com.zipush.app.ui.openUrl
import com.zipush.app.ui.rememberFileSaver
import com.zipush.app.ui.rememberLoader
import com.zipush.app.ui.theme.StatusColors
import kotlinx.coroutines.launch

@Composable
fun RunScreen(c: AppContainer, nav: NavHostController, owner: String, repo: String, runId: Long) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val run = rememberLoader(owner, repo, runId) { c.api.run(owner, repo, runId) }
    val jobs = rememberLoader(owner, repo, runId) { c.api.jobs(owner, repo, runId) }
    val artifacts = rememberLoader(owner, repo, runId) { c.api.artifacts(owner, repo, runId) }
    var logTitle by remember { mutableStateOf<String?>(null) }
    var logText by remember { mutableStateOf<String?>(null) }
    var logError by remember { mutableStateOf<String?>(null) }
    val saver = rememberFileSaver { err ->
        val msg = if (err == null) context.getString(R.string.download_done) else describeError(context, err)
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    }

    ScreenScaffold(
        title = stringResource(R.string.run_title),
        onBack = { nav.popBackStack() },
        actions = {
            com.zipush.app.ui.RefreshButton(run.busy || jobs.busy || artifacts.busy) { run.reload(); jobs.reload(); artifacts.reload() }
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                when (val st = run.state) {
                    is Load.Loading -> LoadingBox()
                    is Load.Fail -> ErrorBox(st.error, onRetry = { run.reload() })
                    is Load.Ok -> {
                        val r = st.value
                        val (label, color) = statusUi(r.status, r.conclusion)
                        AppCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(r.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Tag(label, color)
                            }
                            Text("#${r.number} · ${r.workflowName} · ${r.branch} · ${r.event}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = { openUrl(context, r.htmlUrl) }) { Text(stringResource(R.string.open_on_github)) }
                            if (r.conclusion == "failure" || r.conclusion == "timed_out") {
                                var copying by remember { mutableStateOf(false) }
                                androidx.compose.material3.OutlinedButton(
                                    enabled = !copying,
                                    onClick = {
                                        copying = true
                                        scope.launch {
                                            try {
                                                com.zipush.app.ui.copyText(context, c.reports.failureReport(owner, repo, r))
                                                Toast.makeText(context, R.string.report_copied, Toast.LENGTH_SHORT).show()
                                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                            catch (e: Exception) { Toast.makeText(context, describeError(context, e), Toast.LENGTH_LONG).show() }
                                            finally { copying = false }
                                        }
                                    }
                                ) { Text(stringResource(if (copying) R.string.report_working else R.string.report_copy_failure)) }
                            }
                        }
                    }
                }
            }
            item { SectionTitle(stringResource(R.string.run_jobs)) }
            when (val st = jobs.state) {
                is Load.Loading -> item { LoadingBox() }
                is Load.Fail -> item { ErrorBox(st.error, onRetry = { jobs.reload() }) }
                is Load.Ok -> items(st.value.size) { i ->
                    val j: Job = st.value[i]
                    val (label, color) = statusUi(j.status, j.conclusion)
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(j.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Tag(label, color)
                        }
                        Spacer(Modifier.height(6.dp))
                        j.steps.forEach { s ->
                            val (_, sc) = statusUi(s.status, s.conclusion)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                Icon(
                                    when {
                                        s.conclusion == "success" -> Icons.Default.CheckCircle
                                        s.conclusion == "failure" -> Icons.Default.Error
                                        else -> Icons.Default.Schedule
                                    }, null, Modifier.size(16.dp), tint = sc
                                )
                                Text(s.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(onClick = {
                            logTitle = j.name; logText = null; logError = null
                            scope.launch {
                                try {
                                    val full = c.api.jobLog(owner, repo, j.id)
                                    logText = if (full.length > 120_000) "…\n" + full.takeLast(120_000) else full
                                } catch (e: Exception) {
                                    logError = describeError(context, e)
                                }
                            }
                        }) { Text(stringResource(R.string.run_view_log)) }
                    }
                }
            }
            item { SectionTitle(stringResource(R.string.run_artifacts)) }
            when (val st = artifacts.state) {
                is Load.Loading -> item { LoadingBox() }
                is Load.Fail -> item { ErrorBox(st.error, onRetry = { artifacts.reload() }) }
                is Load.Ok -> {
                    if (st.value.isEmpty()) item { Text(stringResource(R.string.run_no_artifacts), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(st.value.size) { i ->
                        val a = st.value[i]
                        AppCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(a.name, style = MaterialTheme.typography.titleSmall)
                                    Text(formatSize(a.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (a.expired) Tag(stringResource(R.string.run_expired), StatusColors.neutral)
                                }
                                IconButton(enabled = !a.expired, onClick = {
                                    saver.save(a.name + ".zip") { out -> c.api.downloadTo("/repos/$owner/$repo/actions/artifacts/${a.id}/zip", out) }
                                }) { Icon(Icons.Default.Download, stringResource(R.string.download)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (logTitle != null) {
        AlertDialog(
            onDismissRequest = { logTitle = null },
            title = { Text(logTitle.orEmpty()) },
            text = {
                when {
                    logError != null -> Text(logError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    logText == null -> LoadingBox()
                    else -> Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        Text(logText.orEmpty(), style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { logTitle = null }) { Text(stringResource(R.string.close)) } }
        )
    }
}
