package com.zipush.app.data.transfer

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.zipush.app.core.ZipPaths
import com.zipush.app.data.github.GitHubApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class TransferKind { SaveZip, SaveFolderZip, Clone }

sealed interface TransferOutcome {
    data class Done(val files: Int, val bytes: Long) : TransferOutcome
    data class Failed(val error: Throwable) : TransferOutcome
    object Cancelled : TransferOutcome
}

data class TransferState(
    val kind: TransferKind? = null,
    val label: String = "",
    val busy: Boolean = false,
    val bytes: Long = 0,
    val files: Int = 0,
    val outcome: TransferOutcome? = null
)

class RepoTransfer(private val context: Context, private val api: GitHubApi) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(TransferState())
    val state: StateFlow<TransferState> = _state.asStateFlow()
    private var job: Job? = null
    private val tmpDir get() = File(context.cacheDir, "transfer_tmp")

    fun cancel() { job?.cancel() }
    fun dismiss() { if (!_state.value.busy) _state.value = TransferState() }

    private fun run(kind: TransferKind, label: String, block: suspend () -> TransferOutcome.Done) {
        job?.cancel()
        tmpDir.deleteRecursively()
        _state.value = TransferState(kind = kind, label = label, busy = true)
        job = scope.launch {
            val outcome: TransferOutcome = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                TransferOutcome.Cancelled
            } catch (e: Throwable) {
                TransferOutcome.Failed(e)
            } finally {
                tmpDir.deleteRecursively()
            }
            _state.update { it.copy(busy = false, outcome = outcome) }
        }
    }

    private fun progress(bytes: Long, files: Int) = _state.update { it.copy(bytes = bytes, files = files) }

    fun saveZip(owner: String, repo: String, ref: String, dest: Uri) =
        run(TransferKind.SaveZip, "$repo@$ref") {
            val out = context.contentResolver.openOutputStream(dest) ?: throw IOException("Cannot open destination")
            var total = 0L
            out.use { api.downloadTo(api.zipballPath(owner, repo, ref), it) { b -> total = b; progress(b, 0) } }
            TransferOutcome.Done(0, total)
        }

    fun saveFolderZip(owner: String, repo: String, ref: String, folder: String, dest: Uri) =
        run(TransferKind.SaveFolderZip, "$repo/$folder@$ref") {
            val src = downloadToTemp(owner, repo, ref)
            val out = context.contentResolver.openOutputStream(dest) ?: throw IOException("Cannot open destination")
            var files = 0
            var bytes = 0L
            ZipOutputStream(out.buffered()).use { zout ->
                forEachEntry(src) { rel, input ->
                    val name = ZipPaths.relative(rel, folder) ?: return@forEachEntry
                    zout.putNextEntry(ZipEntry(name))
                    bytes += copy(input) { buf, n -> zout.write(buf, 0, n) }
                    zout.closeEntry()
                    files++
                    progress(bytes, files)
                }
            }
            if (files == 0) throw IOException("Folder not found in the archive")
            TransferOutcome.Done(files, bytes)
        }

    fun clone(owner: String, repo: String, ref: String, treeUri: Uri) =
        run(TransferKind.Clone, "$repo@$ref") {
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: throw IOException("Cannot open folder")
            val src = downloadToTemp(owner, repo, ref)
            val folderName = uniqueName(root, "$repo-${ZipPaths.zipName("", ref).removeSuffix(".zip").trim('-')}".trim('-'))
            val base = root.createDirectory(folderName) ?: throw IOException("Cannot create folder")
            val dirs = HashMap<String, DocumentFile>()
            dirs[""] = base
            var files = 0
            var bytes = 0L
            forEachEntry(src) { rel, input ->
                val path = ZipPaths.relative(rel) ?: return@forEachEntry
                val parts = path.split('/')
                var parent = base
                var acc = ""
                for (i in 0 until parts.size - 1) {
                    acc = if (acc.isEmpty()) parts[i] else "$acc/${parts[i]}"
                    parent = dirs.getOrPut(acc) { parent.createDirectory(parts[i]) ?: throw IOException("Cannot create ${parts[i]}") }
                }
                val file = parent.createFile("application/octet-stream", parts.last()) ?: throw IOException("Cannot create ${parts.last()}")
                val out = context.contentResolver.openOutputStream(file.uri) ?: throw IOException("Cannot write ${parts.last()}")
                out.use { o -> bytes += copy(input) { buf, n -> o.write(buf, 0, n) } }
                files++
                if (files % 10 == 0) progress(bytes, files)
                if (bytes > MAX_BYTES || files > MAX_FILES) throw IOException("Repository is too large to clone on the phone")
            }
            TransferOutcome.Done(files, bytes)
        }

    private fun uniqueName(dir: DocumentFile, wanted: String): String {
        val base = wanted.ifEmpty { "repo" }
        var name = base
        var i = 1
        while (dir.findFile(name) != null) name = "$base-${i++}"
        return name
    }

    private suspend fun downloadToTemp(owner: String, repo: String, ref: String): File {
        tmpDir.mkdirs()
        val f = File(tmpDir, "repo.zip")
        f.outputStream().use { out -> api.downloadTo(api.zipballPath(owner, repo, ref), out) { b -> progress(b, 0) } }
        return f
    }

    private inline fun copy(input: java.io.InputStream, write: (ByteArray, Int) -> Unit): Long {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            write(buf, n)
            total += n
        }
        return total
    }

    private suspend fun forEachEntry(zip: File, block: suspend (String, java.io.InputStream) -> Unit) {
        ZipInputStream(BufferedInputStream(zip.inputStream())).use { zin ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val e = zin.nextEntry ?: break
                if (e.isDirectory) continue

                block(e.name, zin)
            }
        }
    }

    private companion object {
        const val MAX_BYTES = 2L * 1024 * 1024 * 1024
        const val MAX_FILES = 100_000
    }
}
