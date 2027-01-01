package com.zipush.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.core.RepoLink
import com.zipush.app.core.ZipPaths
import com.zipush.app.data.github.Repo
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.ErrorBox
import com.zipush.app.ui.LocalBottomBarSpace
import com.zipush.app.ui.ScreenScaffold
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun CloneScreen(c: AppContainer, nav: NavHostController, initialLink: String = "", nested: Boolean = false) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val transfer by c.transfer.state.collectAsState()

    var input by rememberSaveable { mutableStateOf(initialLink) }
    var invalid by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var repo by remember { mutableStateOf<Repo?>(null) }
    var branches by remember { mutableStateOf<List<String>>(emptyList()) }
    var ref by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf<String?>(null) }
    var onlyFolder by remember { mutableStateOf(false) }
    var branchMenu by remember { mutableStateOf(false) }

    fun lookup() {
        val link = RepoLink.parse(input)
        invalid = link == null
        if (link == null) return
        looking = true; error = null; repo = null
        scope.launch {
            try {
                val r = c.api.getRepo(link.owner, link.repo)
                val bs = runCatching { c.api.branches(r.owner, r.name) }.getOrDefault(emptyList())
                val (want, path) = link.resolve(bs)
                repo = r
                branches = bs
                ref = want ?: r.defaultBranch
                folder = path
                onlyFolder = path != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e
            } finally {
                looking = false
            }
        }
    }

    var pendingRef by remember { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(0) }

    var found by rememberSaveable { mutableStateOf(initialLink.isNotBlank()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (found && repo == null) lookup() }
    androidx.compose.runtime.LaunchedEffect(repo) { if (repo != null) found = true }

    val zipSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val r = repo
        if (uri != null && r != null) {
            val f = folder
            val want = pendingRef.ifEmpty { ref }
            if (onlyFolder && f != null && pendingRef.isEmpty()) c.transfer.saveFolderZip(r.owner, r.name, want, f, uri)
            else c.transfer.saveZip(r.owner, r.name, want, uri)
        }
    }
    val cloneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val r = repo
        if (uri != null && r != null) c.transfer.clone(r.owner, r.name, ref, uri)
    }

    ScreenScaffold(title = stringResource(R.string.clone_title), onBack = if (nested) ({ nav.popBackStack() }) else null) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp + LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(stringResource(R.string.clone_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = input, onValueChange = { input = it; invalid = false },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.clone_hint)) },
                placeholder = { Text("https://github.com/owner/repo") },
                singleLine = true, isError = invalid,
                supportingText = { if (invalid) Text(stringResource(R.string.clone_invalid)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search, autoCorrect = false),
                keyboardActions = KeyboardActions(onSearch = { lookup() }),
                trailingIcon = {
                    IconButton(onClick = { clipboard.getText()?.text?.let { input = it.trim(); invalid = false; lookup() } }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = stringResource(R.string.clone_paste))
                    }
                }
            )
            Button(onClick = { lookup() }, enabled = input.isNotBlank() && !looking, modifier = Modifier.fillMaxWidth()) {
                if (looking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Search, null, Modifier.size(18.dp))
                Text(stringResource(R.string.clone_find), Modifier.padding(start = 8.dp))
            }
            error?.let { ErrorBox(it, onRetry = { lookup() }) }

            repo?.let { r ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (r.isPrivate) Icons.Default.Lock else Icons.Default.Public, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(r.fullName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                    if (!r.description.isNullOrBlank()) {
                        Text(r.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    }
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.clone_branch), style = MaterialTheme.typography.labelLarge)
                        Column {
                            OutlinedButton(onClick = { branchMenu = true }, enabled = branches.isNotEmpty()) { Text(ref) }
                            DropdownMenu(expanded = branchMenu, onDismissRequest = { branchMenu = false }) {
                                branches.forEach { b -> DropdownMenuItem(text = { Text(b) }, onClick = { ref = b; branchMenu = false }) }
                            }
                        }
                    }
                    folder?.let { f ->
                        FilterChip(
                            selected = onlyFolder, onClick = { onlyFolder = !onlyFolder },
                            label = { Text(stringResource(R.string.clone_only_folder, f)) },
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { pendingRef = ""; zipSaver.launch(ZipPaths.zipName(r.name, ref, if (onlyFolder) folder.orEmpty() else "")) },
                        enabled = !transfer.busy, modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FolderZip, null, Modifier.size(18.dp))
                        Text(stringResource(R.string.clone_zip), Modifier.padding(start = 8.dp))
                    }
                    OutlinedButton(onClick = { cloneLauncher.launch(null) }, enabled = !transfer.busy && !onlyFolder, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Download, null, Modifier.size(18.dp))
                        Text(stringResource(R.string.clone_folder), Modifier.padding(start = 8.dp))
                    }
                }
            }
            repo?.let { r ->
                val titles = listOf(R.string.insp_overview, R.string.insp_files, R.string.insp_releases, R.string.insp_issues)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(titles.size) { i ->
                        FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(stringResource(titles[i])) })
                    }
                }
                when (tab) {
                    0 -> OverviewTab(c, r, ref)
                    1 -> FilesTab(c, nav, r, ref)
                    2 -> ReleasesTab(c, r) { tag -> pendingRef = tag; zipSaver.launch(ZipPaths.zipName(r.name, tag)) }
                    else -> IssuesTab(c, r)
                }
            }
            if (transfer.kind != null) TransferCard(transfer, onCancel = { c.transfer.cancel() }, onDismiss = { c.transfer.dismiss() })
        }
    }
}

@Composable
private fun KeyValue(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, Modifier.weight(0.5f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(v, Modifier.weight(0.5f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun OverviewTab(c: AppContainer, r: Repo, ref: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val langs = com.zipush.app.ui.rememberLoader(r.fullName, "langs") { c.api.languages(r.owner, r.name) }
    val counts = com.zipush.app.ui.rememberLoader(r.fullName, ref, "counts") { c.api.repoCounts(r, ref) }
    val n = counts.value
    val waiting = counts.state is com.zipush.app.ui.Load.Loading
    fun num(v: Int?) = v?.toString() ?: if (waiting) "…" else "—"
    AppCard {
        KeyValue(stringResource(R.string.insp_license), r.license ?: "—")
        KeyValue(stringResource(R.string.insp_stars), "${r.stars} / ${r.forks}")
        KeyValue(stringResource(R.string.insp_size), com.zipush.app.core.formatSize(r.sizeKb * 1024))
        KeyValue(stringResource(R.string.insp_created), com.zipush.app.core.shortDate(r.createdAt))
        KeyValue(stringResource(R.string.insp_last), com.zipush.app.core.shortDate(r.pushedAt ?: r.updatedAt))
        KeyValue(stringResource(R.string.insp_branches_tags), "${num(n?.branches)} / ${num(n?.tags)}")
        KeyValue(stringResource(R.string.insp_files), num(n?.files) + if (n?.filesTruncated == true) "+" else "")
        KeyValue(stringResource(R.string.insp_releases), num(n?.releases))
        KeyValue(stringResource(R.string.insp_workflows), num(n?.workflows))
        KeyValue(stringResource(R.string.insp_issues_open), num(n?.openIssues))
        KeyValue(stringResource(R.string.insp_status), stringResource(if (r.archived) R.string.insp_archived else R.string.insp_active))
    }
    AppCard {
        Text(stringResource(R.string.insp_languages), style = MaterialTheme.typography.titleSmall)
        when (val st = langs.state) {
            is com.zipush.app.ui.Load.Loading -> com.zipush.app.ui.LoadingBox()
            is com.zipush.app.ui.Load.Fail -> Text(r.language ?: "-", color = MaterialTheme.colorScheme.onSurfaceVariant)
            is com.zipush.app.ui.Load.Ok -> {
                val total = st.value.values.sum().coerceAtLeast(1)
                if (st.value.isEmpty()) Text("-", color = MaterialTheme.colorScheme.onSurfaceVariant)
                st.value.entries.take(8).forEach { (name, bytes) ->
                    val frac = bytes.toFloat() / total
                    Column(Modifier.padding(top = 8.dp)) {
                        Row { Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("%.1f%%".format(frac * 100), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        androidx.compose.material3.LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
                    }
                }
            }
        }
    }
    var busy by remember { mutableStateOf(false) }
    OutlinedButton(
        enabled = !busy, modifier = Modifier.fillMaxWidth(),
        onClick = {
            busy = true
            scope.launch {
                try {
                    com.zipush.app.ui.copyText(context, c.reports.repoReport(r.owner, r.name))
                    android.widget.Toast.makeText(context, R.string.report_copied, android.widget.Toast.LENGTH_SHORT).show()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { android.widget.Toast.makeText(context, com.zipush.app.ui.describeError(context, e), android.widget.Toast.LENGTH_LONG).show() }
                finally { busy = false }
            }
        }
    ) { Text(stringResource(if (busy) R.string.report_working else R.string.report_copy_repo)) }
}

@Composable
private fun FilesTab(c: AppContainer, nav: NavHostController, r: Repo, ref: String) {
    var path by remember(r.fullName, ref) { mutableStateOf("") }
    val list = com.zipush.app.ui.rememberLoader(r.fullName, ref, path) { c.api.listContents(r.owner, r.name, path, ref) }
    AppCard {
        if (path.isNotEmpty()) {
            androidx.compose.material3.TextButton(onClick = { path = path.substringBeforeLast('/', "") }) { Text("..  /$path") }
        }
        when (val st = list.state) {
            is com.zipush.app.ui.Load.Loading -> com.zipush.app.ui.LoadingBox()
            is com.zipush.app.ui.Load.Fail -> ErrorBox(st.error, onRetry = { list.reload() })
            is com.zipush.app.ui.Load.Ok -> {
                if (st.value.isEmpty()) Text("-", color = MaterialTheme.colorScheme.onSurfaceVariant)
                st.value.sortedWith(compareBy<com.zipush.app.data.github.Entry> { !it.isDir }.thenBy(com.zipush.app.core.NaturalOrder) { it.name }).forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (e.isDir) path = e.path else nav.navigate(com.zipush.app.ui.Routes.file(r.owner, r.name, ref, e.path))
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(if (e.isDir) Icons.Default.Folder else Icons.Default.Description, null, Modifier.size(20.dp), tint = if (e.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(e.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (e.isFile) Text(com.zipush.app.core.formatSize(e.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleasesTab(c: AppContainer, r: Repo, onZip: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val rels = com.zipush.app.ui.rememberLoader(r.fullName, "rels2") { c.api.releases(r.owner, r.name) }
    com.zipush.app.ui.RefreshOnReturn(rels)
    when (val st = rels.state) {
        is com.zipush.app.ui.Load.Loading -> com.zipush.app.ui.LoadingBox()
        is com.zipush.app.ui.Load.Fail -> ErrorBox(st.error, onRetry = { rels.reload() })
        is com.zipush.app.ui.Load.Ok -> {
            if (st.value.isEmpty()) Text(stringResource(R.string.insp_no_releases), color = MaterialTheme.colorScheme.onSurfaceVariant)
            st.value.forEach { rel ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(rel.tag, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (rel.prerelease) com.zipush.app.ui.Tag("pre", com.zipush.app.ui.theme.StatusColors.warn)
                        if (rel.draft) com.zipush.app.ui.Tag("draft", com.zipush.app.ui.theme.StatusColors.neutral)
                    }
                    rel.name?.takeIf { it.isNotBlank() && it != rel.tag }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    Text(
                        com.zipush.app.core.shortDate(rel.date) + "  ·  " + stringResource(R.string.insp_assets, rel.assets.size) +
                            if (rel.assets.isEmpty()) "" else "  ·  " + androidx.compose.ui.res.pluralStringResource(R.plurals.release_downloads, rel.downloads, rel.downloads),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    rel.body?.takeIf { it.isNotBlank() }?.let {
                        Text(it.trim(), style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            com.zipush.app.ui.copyText(context, com.zipush.app.core.Reports.release(r.fullName, rel))
                            android.widget.Toast.makeText(context, R.string.report_copied, android.widget.Toast.LENGTH_SHORT).show()
                        }) { Text(stringResource(R.string.insp_copy_release)) }
                        OutlinedButton(onClick = { onZip(rel.tag) }) { Text(stringResource(R.string.insp_zip_tag)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun IssuesTab(c: AppContainer, r: Repo) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val issues = com.zipush.app.ui.rememberLoader(r.fullName, "issues") { c.api.openIssues(r.owner, r.name) }
    when (val st = issues.state) {
        is com.zipush.app.ui.Load.Loading -> com.zipush.app.ui.LoadingBox()
        is com.zipush.app.ui.Load.Fail -> ErrorBox(st.error, onRetry = { issues.reload() })
        is com.zipush.app.ui.Load.Ok -> {
            if (st.value.isEmpty()) Text(stringResource(R.string.insp_no_issues), color = MaterialTheme.colorScheme.onSurfaceVariant)
            st.value.forEach { i ->
                AppCard(onClick = { com.zipush.app.ui.openUrl(context, i.htmlUrl) }) {
                    Text("#${i.number}  ${i.title}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${i.author} · ${com.zipush.app.core.shortDate(i.date)} · ${i.comments} ${stringResource(R.string.insp_comments)}" +
                            if (i.labels.isNotEmpty()) " · " + i.labels.joinToString(", ") else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
