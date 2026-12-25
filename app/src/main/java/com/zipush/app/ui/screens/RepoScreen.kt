package com.zipush.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.collectAsState
import com.zipush.app.data.transfer.TransferKind
import com.zipush.app.data.transfer.TransferOutcome
import com.zipush.app.data.transfer.TransferState
import com.zipush.app.ui.ConfirmDialog
import com.zipush.app.ui.rememberFileSaver
import com.zipush.app.ui.staggeredEntrance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.core.formatSize
import com.zipush.app.data.github.Entry
import com.zipush.app.data.github.GitHubException
import com.zipush.app.data.github.Repo
import com.zipush.app.data.upload.GitUploader
import com.zipush.app.data.upload.UploadFile
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.Dropdown
import com.zipush.app.ui.EmptyState
import com.zipush.app.ui.ErrorBox
import com.zipush.app.ui.Load
import com.zipush.app.ui.LoadingBox
import com.zipush.app.ui.Routes
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.Tag
import com.zipush.app.ui.describeError
import com.zipush.app.ui.rememberLoader
import com.zipush.app.ui.openUrl
import com.zipush.app.ui.theme.StatusColors
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

private class Removal(val entry: Entry, val branch: String, val changes: List<org.json.JSONObject>, val lastOne: Boolean)

@Composable
fun RepoScreen(c: AppContainer, nav: NavHostController, owner: String, name: String) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val repoLoader = rememberLoader(owner, name) { c.api.getRepo(owner, name) }
    val branchesLoader = rememberLoader(owner, name) { c.api.branches(owner, name) }
    var branch by rememberSaveable { mutableStateOf("") }
    var path by rememberSaveable { mutableStateOf("") }
    val repo = repoLoader.value

    LaunchedEffect(repo) { if (repo != null && branch.isEmpty()) branch = repo.defaultBranch }
    LaunchedEffect(owner, name) { c.settings.lastRepo = "$owner/$name" }

    val listing = rememberLoader(owner, name, branch, path) {
        if (branch.isEmpty()) emptyList() else c.api.listContents(owner, name, path, branch)
    }

    var showInfo by remember { mutableStateOf(false) }
    var fabOpen by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var newBranch by remember { mutableStateOf(false) }
    var deleteBranch by remember { mutableStateOf(false) }
    var removal by remember { mutableStateOf<Removal?>(null) }
    var removing by remember { mutableStateOf(false) }
    var pendingFolder by remember { mutableStateOf("") }
    val transfer by c.transfer.state.collectAsState()

    val mine = com.zipush.app.ui.rememberActiveAccount(c)?.login.equals(owner, ignoreCase = true)
    val starred = rememberLoader(owner, name, mine) { !mine && c.api.isStarred(owner, name) }

    val zipSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) c.transfer.saveZip(owner, name, branch, uri)
    }
    val folderZipSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) c.transfer.saveFolderZip(owner, name, branch, pendingFolder, uri)
    }
    val cloneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) c.transfer.clone(owner, name, branch, uri)
    }
    val fileSaver = rememberFileSaver { err ->
        Toast.makeText(context, if (err == null) context.getString(R.string.download_done) else describeError(context, err), Toast.LENGTH_SHORT).show()
    }
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    BackHandler(enabled = path.isNotEmpty()) { path = path.substringBeforeLast('/', "") }

    ScreenScaffold(
        title = name,
        onBack = { if (path.isNotEmpty()) path = path.substringBeforeLast('/', "") else nav.popBackStack() },
        actions = {
            com.zipush.app.ui.RefreshButton(listing.busy) { listing.reload(); c.heat.invalidate() }
            IconButton(onClick = { showInfo = true }) { Icon(Icons.Default.Info, stringResource(R.string.repo_info)) }
            Box {
                IconButton(onClick = { moreMenu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.action_more)) }
                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.repo_download_zip)) },
                        leadingIcon = { Icon(Icons.Default.FolderZip, null) },
                        enabled = branch.isNotEmpty(),
                        onClick = { moreMenu = false; zipSaver.launch(com.zipush.app.core.ZipPaths.zipName(name, branch)) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.repo_clone)) },
                        leadingIcon = { Icon(Icons.Default.FileDownload, null) },
                        enabled = branch.isNotEmpty(),
                        onClick = { moreMenu = false; cloneLauncher.launch(null) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.repo_commits)) },
                        leadingIcon = { Icon(Icons.Default.History, null) },
                        onClick = { moreMenu = false; nav.navigate(Routes.commits(owner, name, branch)) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.repo_details)) },
                        leadingIcon = { Icon(Icons.Default.Info, null) },
                        onClick = { moreMenu = false; nav.navigate(Routes.clone("$owner/$name")) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.report_copy_repo)) },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                        onClick = {
                            moreMenu = false
                            scope.launch {
                                try { com.zipush.app.ui.copyText(context, c.reports.repoReport(owner, name)); toast(context.getString(R.string.report_copied)) }
                                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (e: Exception) { toast(describeError(context, e)) }
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.report_copy_last_failure)) },
                        leadingIcon = { Icon(Icons.Default.BugReport, null) },
                        onClick = {
                            moreMenu = false
                            scope.launch {
                                try {
                                    val run = c.reports.latestFailedRun(owner, name)
                                    if (run == null) toast(context.getString(R.string.report_no_failure))
                                    else { com.zipush.app.ui.copyText(context, c.reports.failureReport(owner, name, run)); toast(context.getString(R.string.report_copied)) }
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (e: Exception) { toast(describeError(context, e)) }
                            }
                        }
                    )
                    if (!mine) {
                        val isStarred = starred.value == true
                        DropdownMenuItem(
                            text = { Text(stringResource(if (isStarred) R.string.repo_unstar else R.string.repo_star)) },
                            leadingIcon = { Icon(if (isStarred) Icons.Default.Star else Icons.Default.StarBorder, null) },
                            onClick = {
                                moreMenu = false
                                scope.launch {
                                    try { c.api.setStarred(owner, name, !isStarred); starred.reload() }
                                    catch (e: Exception) { toast(describeError(context, e)) }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.repo_fork)) },
                            leadingIcon = { Icon(Icons.Default.CallSplit, null) },
                            onClick = {
                                moreMenu = false
                                scope.launch {
                                    try { c.api.forkRepo(owner, name); toast(context.getString(R.string.repo_fork_started)); c.session.refreshReposAsync() }
                                    catch (e: Exception) { toast(describeError(context, e)) }
                                }
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.repo_branch_new)) },
                        leadingIcon = { Icon(Icons.Default.Add, null) },
                        enabled = branch.isNotEmpty(),
                        onClick = { moreMenu = false; newBranch = true }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.repo_branch_delete)) },
                        leadingIcon = { Icon(Icons.Default.Delete, null) },
                        enabled = repo != null && branch.isNotEmpty() && branch != repo.defaultBranch,
                        onClick = { moreMenu = false; deleteBranch = true }
                    )
                }
            }
        },
        floating = {
            Box {
                FloatingActionButton(onClick = { fabOpen = true }) { Icon(Icons.Default.Add, stringResource(R.string.add)) }
                DropdownMenu(expanded = fabOpen, onDismissRequest = { fabOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.file_new)) },
                        leadingIcon = { Icon(Icons.Default.NoteAdd, null) },
                        onClick = {
                            fabOpen = false
                            nav.navigate(Routes.file(owner, name, branch, if (path.isEmpty()) "" else "$path/", isNew = true))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.folder_new)) },
                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                        onClick = { fabOpen = false; newFolder = true }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.upload_here)) },
                        leadingIcon = { Icon(Icons.Default.CloudUpload, null) },
                        onClick = { fabOpen = false; nav.navigate(Routes.upload("$owner/$name", branch, path)) }
                    )
                }
            }
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "activity") {
                val counts = com.zipush.app.ui.rememberHeat(c, owner, name, c.session.repos.collectAsState().value.firstOrNull { it.fullName.equals("$owner/$name", true) }?.pushedAt)
                if (counts != null) {
                    AppCard {
                        Text(stringResource(R.string.activity_title), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(10.dp))
                        com.zipush.app.ui.HeatGrid(
                            counts, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.surfaceContainerHighest, weeks = 26, height = 92.dp
                        )
                        Text(
                            stringResource(R.string.activity_total, counts.sumOf { it.coerceAtLeast(0) }),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
            if (removing) item(key = "removing") { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (transfer.kind != null) item(key = "transfer") {
                TransferCard(transfer, onCancel = { c.transfer.cancel() }, onDismiss = { c.transfer.dismiss() })
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val branches = branchesLoader.value.orEmpty().ifEmpty { listOfNotNull(branch.ifEmpty { null }) }
                        Dropdown(
                            label = branch.ifEmpty { "…" }, options = branches, optionLabel = { it },
                            onSelect = { branch = it; path = "" }, modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { nav.navigate(Routes.actions("$owner/$name")) }) {
                            Icon(Icons.Default.Bolt, null, Modifier.size(18.dp))
                        }
                        OutlinedButton(onClick = { nav.navigate(Routes.releases("$owner/$name")) }) {
                            Icon(Icons.Default.NewReleases, null, Modifier.size(18.dp))
                        }
                    }
                    Text(
                        "/" + path, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            when (val st = listing.state) {
                is Load.Loading -> item { LoadingBox() }
                is Load.Fail -> item {
                    val e = st.error
                    if (e is GitHubException && e.isEmptyRepository) {
                        EmptyState(Icons.Default.Folder, stringResource(R.string.repo_empty))
                    } else ErrorBox(e, onRetry = { listing.reload() })
                }
                is Load.Ok -> {
                    val sorted = st.value.sortedWith(compareBy<Entry> { !it.isDir }.thenBy(com.zipush.app.core.NaturalOrder) { it.name })
                    if (sorted.isEmpty()) item { EmptyState(Icons.Default.Folder, stringResource(R.string.folder_empty)) }
                    items(sorted, key = { it.path }) { e ->
                        AppCard(Modifier.animateItem(), onClick = {
                            when {
                                e.isDir -> path = e.path
                                e.isFile -> nav.navigate(Routes.file(owner, name, branch, e.path))
                            }
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(
                                    if (e.isDir) Icons.Default.Folder else Icons.Default.Description, null,
                                    tint = if (e.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(e.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (e.isFile) Text(formatSize(e.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!e.isDir && !e.isFile) Tag(e.type, StatusColors.neutral)
                                if (e.isFile || e.isDir) RowMenu(
                                    label = stringResource(if (e.isDir) R.string.repo_folder_zip else R.string.repo_save_file),
                                    icon = if (e.isDir) Icons.Default.FolderZip else Icons.Default.Save,
                                    deleteLabel = stringResource(if (e.isDir) R.string.folder_delete else R.string.file_delete),
                                    onDelete = if (repo?.perms?.push != true || repo.archived || removing) null else ({
                                        scope.launch {
                                            removing = true
                                            try {
                                                val entries = if (e.isDir) {
                                                    val (content, truncated) = c.api.recursiveTreeFull(owner, name, e.sha)
                                                    if (truncated) { toast(context.getString(R.string.folder_delete_too_big)); return@launch }
                                                    GitUploader.deleteEntries(e.path, content)
                                                } else listOf(GitUploader.deleteEntry(e.path))
                                                removal = Removal(e, branch, entries, sorted.size == 1)
                                            } catch (x: kotlinx.coroutines.CancellationException) { throw x }
                                            catch (x: Exception) { toast(describeError(context, x)) }
                                            finally { removing = false }
                                        }
                                    })
                                ) {
                                    if (e.isDir) {
                                        pendingFolder = e.path
                                        folderZipSaver.launch(com.zipush.app.core.ZipPaths.zipName(name, branch, e.path))
                                    } else {
                                        fileSaver.save(e.name) { out -> out.write(c.api.blob(owner, name, e.sha)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInfo && repo != null) {
        RepoInfoDialog(c, repo, onDismiss = { showInfo = false }, onChanged = { repoLoader.reload(); c.session.refreshReposAsync() }, onDeleted = {
            showInfo = false
            c.session.refreshReposAsync()
            nav.popBackStack()
        })
    }

    removal?.let { r ->
        ConfirmDialog(
            title = stringResource(if (r.entry.isDir) R.string.folder_delete_title else R.string.file_delete_title),
            text = if (r.entry.isDir) pluralStringResource(R.plurals.folder_delete_body, r.changes.size, r.entry.path, r.changes.size, r.branch)
            else stringResource(R.string.file_delete_body, r.entry.path),
            confirmLabel = stringResource(R.string.delete), destructive = true,
            onDismiss = { removal = null },
            onConfirm = {
                removal = null
                scope.launch {
                    removing = true
                    try {
                        GitUploader.commitEntries(
                            c.api, owner, name, r.branch, r.changes,
                            context.getString(R.string.commit_delete, r.entry.path), c.settings.identity.value.toCommitIdentity()
                        )
                        toast(context.getString(R.string.deleted_ok, r.entry.name))
                        if (r.lastOne && path.isNotEmpty()) path = "" else listing.reload()
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { toast(describeError(context, e)) }
                    finally { removing = false }
                }
            }
        )
    }

    if (newBranch) {
        var bname by remember { mutableStateOf("") }
        val valid = bname.isNotBlank() && !bname.contains(' ') && !bname.contains("..") && !bname.startsWith("/") && !bname.endsWith("/") && !bname.endsWith(".lock")
        AlertDialog(
            onDismissRequest = { newBranch = false },
            title = { Text(stringResource(R.string.repo_branch_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(bname, { bname = it.trim() }, singleLine = true, label = { Text(stringResource(R.string.upload_branch)) })
                    Text(stringResource(R.string.repo_branch_new_from, branch), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(enabled = valid, onClick = {
                    newBranch = false
                    scope.launch {
                        try {
                            val head = c.api.branchHead(owner, name, branch) ?: throw GitHubException(com.zipush.app.data.github.ErrorKind.NotFound, 404, "Branch not found")
                            c.api.createBranch(owner, name, bname, head)
                            branchesLoader.reload(); branch = bname; path = ""
                        } catch (e: Exception) { toast(describeError(context, e)) }
                    }
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = { TextButton(onClick = { newBranch = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    if (deleteBranch && repo != null) {
        ConfirmDialog(
            title = stringResource(R.string.repo_branch_delete),
            text = stringResource(R.string.repo_branch_delete_body, branch),
            confirmLabel = stringResource(R.string.delete), destructive = true,
            onDismiss = { deleteBranch = false },
            onConfirm = {
                deleteBranch = false
                val gone = branch
                scope.launch {
                    try {
                        c.api.deleteBranch(owner, name, gone)
                        branch = repo.defaultBranch; path = ""; branchesLoader.reload()
                    } catch (e: Exception) { toast(describeError(context, e)) }
                }
            }
        )
    }

    if (newFolder) {
        var folderName by remember { mutableStateOf("") }
        val valid = folderName.isNotBlank() && !folderName.contains('/') && folderName != "." && folderName != ".." && folderName != ".git"
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text(stringResource(R.string.folder_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(folderName, { folderName = it.trim() }, singleLine = true, label = { Text(stringResource(R.string.folder_name)) })
                    Text(stringResource(R.string.folder_gitkeep_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(enabled = valid, onClick = {
                    val target = (if (path.isEmpty()) "" else "$path/") + folderName + "/.gitkeep"
                    newFolder = false
                    scope.launch {
                        try {
                            val id = c.settings.identity.value
                            val entry = GitUploader.addEntry(target, c.api.createBlob(owner, name, ByteArray(0)))
                            GitUploader.commitEntries(
                                c.api, owner, name, branch, listOf(entry),
                                context.getString(R.string.folder_commit_message, folderName), id.toCommitIdentity()
                            )
                            listing.reload()
                        } catch (e: Exception) {
                            Toast.makeText(context, describeError(context, e), Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = { TextButton(onClick = { newFolder = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun RepoInfoDialog(c: AppContainer, repo: Repo, onDismiss: () -> Unit, onChanged: () -> Unit, onDeleted: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var desc by remember { mutableStateOf(repo.description.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmVisibility by remember { mutableStateOf(false) }
    val canAdmin = repo.perms?.admin == true
    val canPush = repo.perms?.push == true

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(repo.fullName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tag(stringResource(if (repo.isPrivate) R.string.visibility_private else R.string.visibility_public), if (repo.isPrivate) StatusColors.warn else StatusColors.info)
                    Tag(stringResource(R.string.repo_default_branch, repo.defaultBranch), StatusColors.neutral)
                    if (repo.archived) Tag(stringResource(R.string.repo_archived), StatusColors.neutral)
                }
                OutlinedTextField(
                    desc, { desc = it }, label = { Text(stringResource(R.string.repo_description)) },
                    enabled = canPush && !busy, modifier = Modifier.fillMaxWidth(), maxLines = 4
                )
                if (!canPush) Text(stringResource(R.string.repo_no_write), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { openUrl(context, repo.htmlUrl) }) { Text(stringResource(R.string.open_on_github)) }
                if (canAdmin) {
                    HorizontalDivider()
                    Text(stringResource(R.string.repo_settings), style = MaterialTheme.typography.titleSmall)
                    var newName by remember { mutableStateOf(repo.name) }
                    val nameOk = Regex("[A-Za-z0-9._-]{1,100}").matches(newName)
                    OutlinedTextField(
                        newName, { newName = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.repo_name)) }, isError = !nameOk, enabled = !busy
                    )
                    OutlinedButton(enabled = nameOk && newName != repo.name && !busy, onClick = {
                        busy = true; error = null
                        scope.launch {
                            try { c.api.updateRepo(repo.owner, repo.name, name = newName); onDeleted() }
                            catch (e: Exception) { error = describeError(context, e) } finally { busy = false }
                        }
                    }) { Text(stringResource(R.string.rename)) }
                    OutlinedButton(enabled = !busy, onClick = { confirmVisibility = true }) {
                        Icon(Icons.Default.Visibility, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                        Text(stringResource(if (repo.isPrivate) R.string.repo_make_public else R.string.repo_make_private))
                    }
                    OutlinedButton(enabled = !busy, onClick = {
                        busy = true; error = null
                        scope.launch {
                            try { c.api.updateRepo(repo.owner, repo.name, archived = !repo.archived); onChanged(); onDismiss() }
                            catch (e: Exception) { error = describeError(context, e) } finally { busy = false }
                        }
                    }) {
                        Icon(Icons.Default.Archive, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                        Text(stringResource(if (repo.archived) R.string.repo_unarchive else R.string.repo_archive))
                    }
                }
                HorizontalDivider()
                Text(stringResource(R.string.repo_danger), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                OutlinedButton(
                    onClick = { confirmDelete = true }, enabled = canAdmin && !busy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.repo_delete)) }
                if (!canAdmin) {
                    Text(stringResource(R.string.repo_delete_unavailable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(stringResource(R.string.repo_delete_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(enabled = canPush && !busy && desc != repo.description.orEmpty(), onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        c.api.updateDescription(repo.owner, repo.name, desc)
                        onChanged(); onDismiss()
                    } catch (e: Exception) {
                        error = describeError(context, e)
                    } finally { busy = false }
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.close)) } }
    )

    if (confirmVisibility) {
        ConfirmDialog(
            title = stringResource(if (repo.isPrivate) R.string.repo_make_public else R.string.repo_make_private),
            text = stringResource(if (repo.isPrivate) R.string.repo_make_public_body else R.string.repo_make_private_body, repo.fullName),
            confirmLabel = stringResource(if (repo.isPrivate) R.string.repo_make_public else R.string.repo_make_private),
            destructive = repo.isPrivate,
            onDismiss = { confirmVisibility = false },
            onConfirm = {
                confirmVisibility = false
                busy = true; error = null
                scope.launch {
                    try { c.api.updateRepo(repo.owner, repo.name, isPrivate = !repo.isPrivate); onChanged(); onDismiss() }
                    catch (e: Exception) { error = describeError(context, e) } finally { busy = false }
                }
            }
        )
    }

    if (confirmDelete) {
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text(stringResource(R.string.repo_delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.repo_delete_confirm_body, repo.fullName))
                    Text(repo.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    OutlinedTextField(typed, { typed = it }, singleLine = true, label = { Text(stringResource(R.string.repo_delete_type)) })
                }
            },
            confirmButton = {
                Button(
                    enabled = typed == repo.name && !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                c.api.deleteRepo(repo.owner, repo.name)
                                onDeleted()
                            } catch (e: Exception) {
                                error = describeError(context, e); confirmDelete = false
                            } finally { busy = false }
                        }
                    }
                ) { Text(stringResource(R.string.repo_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, enabled = !busy) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun RowMenu(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, deleteLabel: String, onDelete: (() -> Unit)?, onClick: () -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.MoreVert, stringResource(R.string.action_more)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, null) }, onClick = { open = false; onClick() })
            if (onDelete != null) DropdownMenuItem(
                text = { Text(deleteLabel, color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { open = false; onDelete() }
            )
        }
    }
}

@Composable
internal fun TransferCard(st: TransferState, onCancel: () -> Unit, onDismiss: () -> Unit) {
    val kind = st.kind ?: return
    AppCard {
        Text(
            stringResource(
                when (kind) {
                    TransferKind.SaveZip -> R.string.tx_zip
                    TransferKind.SaveFolderZip -> R.string.tx_folder_zip
                    TransferKind.Clone -> R.string.tx_clone
                }, st.label
            ),
            style = MaterialTheme.typography.titleSmall
        )
        if (st.busy) {
            Text(stringResource(R.string.tx_progress, formatSize(st.bytes), st.files), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        } else {
            when (val o = st.outcome) {
                is TransferOutcome.Done -> Text(stringResource(R.string.tx_done, formatSize(o.bytes), o.files), color = StatusColors.ok)
                is TransferOutcome.Failed -> ErrorBox(o.error)
                TransferOutcome.Cancelled -> Text(stringResource(R.string.tx_cancelled), color = MaterialTheme.colorScheme.onSurfaceVariant)
                null -> {}
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    }
}
