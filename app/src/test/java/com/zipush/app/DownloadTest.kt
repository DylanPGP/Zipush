package com.zipush.app

import com.zipush.app.data.github.GitHubApi
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class DownloadTest {
    private val seen = ArrayList<Pair<String, String?>>()

    private val api = GitHubApi(OkHttpClient.Builder().addInterceptor { chain ->
        val req = chain.request()
        val accept = req.header("Accept")
        seen += req.url.encodedPath to accept
        val isAsset = "/releases/assets/" in req.url.encodedPath
        val ok = isAsset == (accept == "application/octet-stream")
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(if (ok) 200 else 415).message("")
            .body((if (ok) "data" else "{\"message\":\"Unsupported 'Accept' header\"}").toResponseBody(null)).build()
    }.build()) { "t" }

    private fun check(path: String, download: suspend (ByteArrayOutputStream) -> Unit) = runBlocking {
        val out = ByteArrayOutputStream()
        download(out)
        assertEquals("data", out.toString())
        assertEquals(path, seen.single().first)
    }

    @Test fun artifactIsNotAskedAsOctetStream() = check("/repos/o/r/actions/artifacts/7/zip") { api.downloadArtifact("o", "r", 7, it) }

    @Test fun releaseAssetIsAskedAsOctetStream() = check("/repos/o/r/releases/assets/7") { api.downloadAsset("o", "r", 7, it) }

    @Test fun repositoryZipIsNotAskedAsOctetStream() = check("/repos/o/r/zipball/main") { api.downloadTo(api.zipballPath("o", "r", "main"), it) }
}
