package com.zipush.app.ui.screens

import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.core.CodeSearch
import com.zipush.app.core.Highlighter
import com.zipush.app.core.PathSafety
import com.zipush.app.core.formatSize
import com.zipush.app.data.github.ErrorKind
import com.zipush.app.data.github.FileData
import com.zipush.app.data.github.GitHubException
import com.zipush.app.data.upload.GitUploader
import com.zipush.app.ui.CodeView
import com.zipush.app.ui.ConfirmDialog
import com.zipush.app.ui.ErrorBox
import com.zipush.app.ui.Load
import com.zipush.app.ui.LoadingBox
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.SyntaxTransformation
import com.zipush.app.ui.WarningBox
import com.zipush.app.ui.describeError
import com.zipush.app.ui.openUrl
import com.zipush.app.ui.rememberCodeDoc
import com.zipush.app.ui.rememberFileSaver
import com.zipush.app.ui.rememberLoader
import com.zipush.app.ui.theme.LocalCodeColors
import kotlinx.coroutines.launch

private const val MAX_EDIT_BYTES = 1_000_000L
private const val MAX_HIGHLIGHT_EDIT_CHARS = 200_000
private const val MAX_SAVED_DRAFT_CHARS = 50_000
private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp")

private const val WORKFLOW_TEMPLATE = """name: CI

on:
  push:
    branches: [main]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Say hello
        run: echo "Hello from GitHub Actions"
"""

// Borrador sin guardar. Va en un ViewModel y no en rememberSaveable porque aquí se editan archivos
// de hasta 1 MB y Android cierra la app si el estado guardado ronda ese tamaño. Así el texto aguanta
// el giro de pantalla con cualquier tamaño; al Bundle solo van los borradores pequeños, por si el
// sistema mata el proceso en segundo plano.
private class FileDraft(handle: SavedStateHandle) : ViewModel() {
    var text by mutableStateOf<String?>(null)
        private set
    var baseSha: String? = null
        private set

    init {
        handle.get<Bundle>("draft")?.let { text = it.getString("text"); baseSha = it.getString("sha") }
        handle.setSavedStateProvider("draft") {
            Bundle().apply {
                text?.takeIf { it.length <= MAX_SAVED_DRAFT_CHARS }?.let { putString("text", it); putString("sha", baseSha) }
            }
        }
    }

    fun update(value: String, initial: String, sha: String?) {
        if (text == null) baseSha = sha
        text = value.takeIf { it != initial }
    }
}

@Composable
fun FileEditorScreen(
    c: AppContainer, nav: NavHostController, owner: String, repo: String, branch: String,
    path: String, isNew: Boolean, template: String
) {
    val loader = rememberLoader(owner, repo, branch, path, isNew) {
        if (isNew) null else c.api.getFile(owner, repo, path, branch)
    }
    when (val st = loader.state) {
        is Load.Loading -> ScreenScaffold(title = path.substringAfterLast('/'), onBack = { nav.popBackStack() }) { pad ->
            Box(Modifier.padding(pad)) { LoadingBox() }
        }
        is Load.Fail -> ScreenScaffold(title = path.substringAfterLast('/'), onBack = { nav.popBackStack() }) { pad ->
            Column(Modifier.padding(pad).padding(16.dp)) { ErrorBox(st.error, onRetry = { loader.reload() }) }
        }
        is Load.Ok -> FileBody(c, nav, owner, repo, branch, path, isNew, template, st.value)
    }
}

@Composable
private fun CodeTopBar(title: String, subtitle: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            actions()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun SearchBar(
    query: String, onQuery: (String) -> Unit, count: Int, current: Int,
    onPrev: () -> Unit, onNext: () -> Unit, onClose: () -> Unit
) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
            TextField(
                query, onQuery, Modifier.weight(1f), singleLine = true,
                placeholder = { Text(stringResource(R.string.search_in_file)) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                )
            )
            Text(
                if (query.isEmpty()) "" else if (count == 0) stringResource(R.string.search_none) else stringResource(R.string.search_count, current + 1, count),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            IconButton(onClick = onPrev, enabled = count > 0) { Icon(Icons.Default.KeyboardArrowUp, null) }
            IconButton(onClick = onNext, enabled = count > 0) { Icon(Icons.Default.KeyboardArrowDown, null) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun FileBody(
    c: AppContainer, nav: NavHostController, owner: String, repo: String, branch: String,
    path: String, isNew: Boolean, template: String, file: FileData?
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val binary = remember(file) { file != null && (0 until minOf(file.bytes.size, 8000)).any { file.bytes[it].toInt() == 0 } }
    val tooBig = file != null && file.size > MAX_EDIT_BYTES
    val isText = file != null && !binary && !tooBig
    val ext = path.substringAfterLast('.', "").lowercase()

    var editing by rememberSaveable { mutableStateOf(isNew) }
    var wrap by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var current by rememberSaveable { mutableStateOf(0) }
    var selectedLine by rememberSaveable { mutableStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }

    val original = remember(file) { if (file != null && isText) String(file.bytes, Charsets.UTF_8) else "" }
    var filePath by rememberSaveable { mutableStateOf(if (isNew && template == "workflow") ".github/workflows/new-workflow.yml" else path) }
    val initial = if (isNew && template == "workflow") WORKFLOW_TEMPLATE else original
    val draft = viewModel { FileDraft(createSavedStateHandle()) }
    val text = draft.text ?: initial
    var message by rememberSaveable { mutableStateOf("") }

    val saver = rememberFileSaver { err ->
        Toast.makeText(context, if (err == null) context.getString(R.string.download_done) else describeError(context, err), Toast.LENGTH_SHORT).show()
    }

    fun run(block: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { block() } catch (e: Exception) { error = describeError(context, e) } finally { busy = false }
        }
    }

    val fileName = (if (isNew) filePath else path).substringAfterLast('/').ifEmpty { stringResource(R.string.file_new) }
    val docState = rememberCodeDoc(original, path)
    val doc = docState.value
    val matches = remember(doc, query) { if (doc == null) emptyList() else CodeSearch.find(doc.lines, query) }
    val listState = rememberLazyListState()
    LaunchedEffect(matches, current) {
        if (matches.isNotEmpty()) listState.animateScrollToItem(maxOf(0, matches[current.coerceIn(0, matches.size - 1)].line - 3))
    }
    LaunchedEffect(query) { current = 0 }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AnimatedContent(searching && !editing, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "topbar") { search ->
            if (search) {
                SearchBar(
                    query, { query = it }, matches.size, current,
                    onPrev = { if (matches.isNotEmpty()) current = (current - 1 + matches.size) % matches.size },
                    onNext = { if (matches.isNotEmpty()) current = (current + 1) % matches.size },
                    onClose = { searching = false; query = "" }
                )
            } else {
                CodeTopBar(
                    title = fileName,
                    subtitle = if (isNew) "" else path,
                    onBack = { if (editing && !isNew) editing = false else nav.popBackStack() }
                ) {
                    if (!editing && isText) {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, stringResource(R.string.action_search)) }
                        IconButton(onClick = { wrap = !wrap }) {
                            Icon(
                                Icons.AutoMirrored.Filled.WrapText, stringResource(R.string.action_wrap),
                                tint = if (wrap) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(original))
                            Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Default.ContentCopy, stringResource(R.string.action_copy)) }
                    }
                    if (!isNew && file != null) {
                        IconButton(onClick = { saver.save(fileName) { out -> out.write(file.bytes) } }) {
                            Icon(Icons.Default.Download, stringResource(R.string.download))
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.action_more)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                if (isText && !editing) DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_edit)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, null) },
                                    onClick = { menu = false; editing = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rename)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, null) },
                                    onClick = { menu = false; renaming = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete)) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null) },
                                    onClick = { menu = false; confirmDelete = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.open_on_github)) },
                                    leadingIcon = { Icon(Icons.Default.OpenInBrowser, null) },
                                    onClick = { menu = false; openUrl(context, "https://github.com/$owner/$repo/blob/${Uri.encode(branch, "/")}/${Uri.encode(path, "/")}") }
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                editing -> EditorPane(
                    isNew = isNew, filePath = filePath, onPath = { filePath = it }, text = text, onText = { draft.update(it, initial, file?.sha) },
                    fileName = fileName
                )
                !isText && file != null && ext in IMAGE_EXT && !tooBig -> ImagePane(file)
                !isText && file != null -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WarningBox(if (binary) stringResource(R.string.file_binary, formatSize(file.size)) else stringResource(R.string.file_too_big))
                    Button(onClick = { saver.save(fileName) { out -> out.write(file.bytes) } }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.download)) }
                }
                doc == null -> LoadingBox()
                else -> CodeView(
                    doc, wrap, matches, current.coerceIn(0, maxOf(0, matches.size - 1)), selectedLine,
                    onSelectLine = { selectedLine = it }, state = listState, modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (editing) {
            val pathClean = PathSafety.normalizeEntry(filePath)
            val pathOk = pathClean != null && !filePath.endsWith("/") && !pathClean.split('/').contains(".git")
            val defaultMsg = if (isNew) stringResource(R.string.commit_create, filePath) else stringResource(R.string.commit_update, path)
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).navigationBarsPadding().imePadding().padding(12.dp)
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    message, { message = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.commit_message)) }, placeholder = { Text(defaultMsg) }
                )
                Text(stringResource(R.string.file_branch_note, branch), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Button(
                    enabled = !busy && pathOk && (file == null || text != original),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (c.settings.identity.value.issues().isNotEmpty()) {
                            error = context.getString(R.string.err_invalid_identity)
                        } else {
                            run {
                                val id = c.settings.identity.value.toCommitIdentity()
                                // Al girar se vuelve a descargar el archivo. Se envía el sha sobre el que se empezó a
                                // editar para que GitHub responda 409 si alguien lo cambió, en vez de pisar su commit.
                                c.api.putFile(owner, repo, pathClean!!, text.toByteArray(Charsets.UTF_8), message.ifBlank { defaultMsg }, branch, draft.baseSha ?: file?.sha, id)
                                Toast.makeText(context, R.string.saved_ok, Toast.LENGTH_SHORT).show()
                                nav.popBackStack()
                            }
                        }
                    }
                ) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.commit_changes)) }
            }
        } else error?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
    }

    if (confirmDelete && file != null) {
        ConfirmDialog(
            title = stringResource(R.string.file_delete_title),
            text = stringResource(R.string.file_delete_body, path),
            confirmLabel = stringResource(R.string.delete), destructive = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                run {
                    val id = c.settings.identity.value.toCommitIdentity()
                    c.api.deleteFile(owner, repo, path, file.sha, context.getString(R.string.commit_delete, path), branch, id)
                    nav.popBackStack()
                }
            }
        )
    }

    if (renaming && file != null) {
        var newPath by remember { mutableStateOf(path) }
        val newClean = PathSafety.normalizeEntry(newPath)
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.rename)) },
            text = { OutlinedTextField(newPath, { newPath = it }, singleLine = true, label = { Text(stringResource(R.string.file_path)) }) },
            confirmButton = {
                Button(enabled = newClean != null && newClean != path && !newPath.endsWith("/"), onClick = {
                    renaming = false
                    run {
                        val exists = try { c.api.listContents(owner, repo, newClean!!, branch); true }
                        catch (e: GitHubException) { if (e.kind == ErrorKind.NotFound) false else throw e }
                        if (exists) throw GitHubException(ErrorKind.Conflict, 409, context.getString(R.string.file_exists))
                        val entries = listOf(GitUploader.addEntry(newClean!!, file.sha), GitUploader.deleteEntry(path))
                        GitUploader.commitEntries(c.api, owner, repo, branch, entries,
                            context.getString(R.string.commit_rename, path, newClean), c.settings.identity.value.toCommitIdentity())
                        nav.popBackStack()
                    }
                }) { Text(stringResource(R.string.rename)) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun ImagePane(file: FileData) {
    val bmp = remember(file) { runCatching { android.graphics.BitmapFactory.decodeByteArray(file.bytes, 0, file.bytes.size)?.asImageBitmap() }.getOrNull() }
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else Text(stringResource(R.string.file_binary, formatSize(file.size)))
    }
}

@Composable
private fun EditorPane(isNew: Boolean, filePath: String, onPath: (String) -> Unit, text: String, onText: (String) -> Unit, fileName: String) {
    val colors = LocalCodeColors.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 21.sp, color = onSurface)
    val lang = remember(filePath, fileName) { Highlighter.langFor(if (isNew) filePath else fileName) }
    val transform = remember(lang, colors, text.length <= MAX_HIGHLIGHT_EDIT_CHARS) {
        if (text.length <= MAX_HIGHLIGHT_EDIT_CHARS) SyntaxTransformation(lang, colors) else androidx.compose.ui.text.input.VisualTransformation.None
    }
    val lineCount = remember(text) { text.count { it == '\n' } + 1 }
    val gutter = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val hScroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        if (isNew) {
            OutlinedTextField(
                filePath, onPath, modifier = Modifier.fillMaxWidth().padding(12.dp), singleLine = true,
                label = { Text(stringResource(R.string.file_path)) }
            )
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val minW = maxWidth
            Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
                Text(
                    gutter, Modifier.padding(start = 8.dp, end = 10.dp, top = 4.dp), style = style.copy(color = muted),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                )
                Box(Modifier.horizontalScroll(hScroll)) {
                    BasicTextField(
                        value = text, onValueChange = onText,
                        textStyle = style, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = transform,
                        modifier = Modifier.widthIn(min = minW - 48.dp).padding(top = 4.dp, end = 24.dp, bottom = 120.dp)
                    )
                }
            }
        }
    }
}
