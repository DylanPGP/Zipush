package com.zipush.app.data.upload

import com.zipush.app.core.git.GitTransport
import com.zipush.app.data.github.ErrorKind
import com.zipush.app.data.github.GitHubException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.io.OutputStream
import java.util.Base64

class HttpGitTransport(
    private val client: OkHttpClient,
    owner: String,
    repo: String,
    private val token: () -> String?
) : GitTransport {
    private val base: String

    init {
        require(NAME.matches(owner) && NAME.matches(repo)) { "Invalid repository name" }
        base = "https://github.com/$owner/$repo.git"
    }

    private fun auth(): String {
        val t = token() ?: throw GitHubException(ErrorKind.Unauthorized, 401, "No token")
        return "Basic " + Base64.getEncoder().encodeToString("x-access-token:$t".toByteArray(Charsets.UTF_8))
    }

    private fun fail(code: Int, body: String): GitHubException {
        val kind = when (code) {
            401 -> ErrorKind.Unauthorized
            403 -> ErrorKind.Forbidden
            404 -> ErrorKind.NotFound
            else -> ErrorKind.Other
        }
        return GitHubException(kind, code, body.take(300).ifBlank { "HTTP $code" })
    }

    override fun advertise(): ByteArray {
        val req = Request.Builder().url("$base/info/refs?service=git-receive-pack")
            .header("Authorization", auth())
            .header("User-Agent", "git/2.45.0 (zipush)")
            .header("Accept", "application/x-git-receive-pack-advertisement")
            .header("Git-Protocol", "version=0")
            .build()
        try {
            client.newCall(req).execute().use { r ->
                val bytes = r.body?.bytes() ?: ByteArray(0)
                if (!r.isSuccessful) throw fail(r.code, String(bytes, Charsets.UTF_8))
                return bytes
            }
        } catch (e: IOException) {
            throw GitHubException(ErrorKind.Network, 0, e.message ?: "I/O error")
        }
    }

    override fun receivePack(length: Long, body: (OutputStream) -> Unit): ByteArray {
        val payload = object : RequestBody() {
            override fun contentType() = "application/x-git-receive-pack-request".toMediaType()
            override fun contentLength() = length
            override fun writeTo(sink: BufferedSink) { body(sink.outputStream()) }
        }
        val req = Request.Builder().url("$base/git-receive-pack")
            .header("Authorization", auth())
            .header("User-Agent", "git/2.45.0 (zipush)")
            .header("Accept", "application/x-git-receive-pack-result")
            .post(payload).build()
        try {
            client.newCall(req).execute().use { r ->
                val bytes = r.body?.bytes() ?: ByteArray(0)
                if (!r.isSuccessful) throw fail(r.code, String(bytes, Charsets.UTF_8))
                return bytes
            }
        } catch (e: IOException) {
            throw GitHubException(ErrorKind.Network, 0, e.message ?: "I/O error")
        }
    }

    private companion object { val NAME = Regex("[A-Za-z0-9_.-]{1,100}") }
}
