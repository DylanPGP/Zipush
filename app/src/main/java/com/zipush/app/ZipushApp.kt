package com.zipush.app

import android.app.Application
import android.content.Context
import com.zipush.app.data.Session
import com.zipush.app.data.github.GitHubApi
import com.zipush.app.data.github.HostGuard
import com.zipush.app.data.prefs.SettingsStore
import com.zipush.app.data.secure.TokenStore
import com.zipush.app.data.transfer.RepoTransfer
import com.zipush.app.data.upload.UploadController
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val settings = SettingsStore(context)
    val tokens = TokenStore(context)
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .dns(com.zipush.app.core.Ipv4First())
        .followSslRedirects(false)
        .addNetworkInterceptor(HostGuard())
        .build()
    val api = GitHubApi(http) { tokens.read() }
    val session = Session(api, tokens)
    val upload = UploadController(context.applicationContext, api, http) { tokens.read() }
    val transfer = RepoTransfer(context.applicationContext, api)
    val heat = com.zipush.app.data.HeatStore(api)
    val reports = com.zipush.app.data.ReportService(api)
    val notifier = com.zipush.app.data.notify.ActionsNotifier(context.applicationContext, api, settings) { tokens.hasToken() }

    val openRun = kotlinx.coroutines.flow.MutableStateFlow<com.zipush.app.data.notify.RunRef?>(null)

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    init { api.onChange = { path -> main.post { changed(path) } } }

    private fun changed(path: String) {
        val commits = CHANGES_COMMITS.containsMatchIn(path)
        if (commits) { heat.invalidate(); session.refreshSoon() }
        if (commits || path.endsWith("/dispatches") || "/rerun" in path) notifier.checkSoon(45)
    }

    fun refreshAll() { com.zipush.app.ui.AvatarRefresh.recheckAll(); heat.invalidate(); session.refreshReposAsync() }

    private companion object { val CHANGES_COMMITS = Regex("^/repos/[^/]+/[^/]+/(contents/|git/refs|git-receive-pack)") }
}

class ZipushApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.session.start()
        container.notifier.sync()
        watchNetwork()
    }

    private fun watchNetwork() {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        runCatching {
            getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    container.http.connectionPool.evictAll()
                    main.post { com.zipush.app.ui.AvatarRefresh.retryFailed() }
                }
            })
        }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient {
            container.http.newBuilder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(25, TimeUnit.SECONDS).build()
        }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("avatars")).maxSizeBytes(20L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        .crossfade(120)
        .build()
}
