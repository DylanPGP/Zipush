package com.zipush.app.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import coil.decode.DataSource
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.zipush.app.core.Avatars
import kotlinx.coroutines.delay

private val RETRY_MS = longArrayOf(1_000, 3_000, 8_000, 20_000)
private const val RETRY_LATER_MS = 60_000L
private const val RECHECK_MS = 60_000L
private const val FALLBACK_DELAY_MS = 300L

object AvatarRefresh {
    private val checked = HashMap<String, Long>()
    internal val version = mutableStateMapOf<String, Int>()
    internal var pulse by mutableIntStateOf(0)
        private set

    fun retryFailed() { pulse++ }

    fun recheckAll() { checked.clear(); pulse++ }

    internal suspend fun run(context: Context, url: String) {
        val last = checked[url]
        if (last != null && SystemClock.elapsedRealtime() - last < RECHECK_MS) return
        fresh(url)
        var done = false
        try {
            val result = context.imageLoader.execute(
                request(context, url).memoryCachePolicy(CachePolicy.WRITE_ONLY).diskCachePolicy(CachePolicy.WRITE_ONLY).build()
            )
            done = result is SuccessResult
            if (done) version[url] = (version[url] ?: 0) + 1
        } finally {
            if (!done) checked.remove(url)
        }
    }

    internal fun fresh(url: String) { checked[url] = SystemClock.elapsedRealtime() }
}

private fun request(context: Context, url: String) = ImageRequest.Builder(context)
    .data(url).size(Avatars.PX).memoryCacheKey(url).placeholderMemoryCacheKey(url)

@Composable
fun Avatar(
    url: String?, name: String, size: Dp, modifier: Modifier = Modifier,
    contentDescription: String? = null, login: String? = null, fallback: Int? = null
) {
    val context = LocalContext.current
    val model = remember(url, login) { Avatars.of(url, login) }
    var attempt by remember(model) { mutableIntStateOf(0) }
    var failed by remember(model) { mutableStateOf(false) }
    var loaded by remember(model) { mutableStateOf(false) }
    var slow by remember(model) { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (fallback != null) {
            if (slow || failed || model == null) Image(painterResource(fallback), contentDescription, Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            Text(
                Avatars.initial(name), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold,
                fontSize = with(LocalDensity.current) { (size * 0.42f).toSp() }
            )
        }
        if (model != null) {
            val version = AvatarRefresh.version[model] ?: 0
            val pulse = AvatarRefresh.pulse
            val firstPulse = remember(model) { pulse }
            LaunchedEffect(model, failed, attempt) {
                if (failed) { delay(RETRY_MS.getOrElse(attempt) { RETRY_LATER_MS }); failed = false; attempt++ }
            }
            LaunchedEffect(model) { delay(FALLBACK_DELAY_MS); if (!loaded) slow = true }
            LaunchedEffect(model, loaded, owner) {
                if (loaded) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { AvatarRefresh.run(context, model) }
            }
            LaunchedEffect(model, pulse) {
                if (pulse == firstPulse) return@LaunchedEffect
                if (failed) { failed = false; attempt++ } else if (loaded) AvatarRefresh.run(context, model)
            }
            val req = remember(model, attempt, version) {
                request(context, model).setParameter("try", "$attempt/$version", memoryCacheKey = null)
                    .apply { if (attempt > 0) diskCachePolicy(CachePolicy.WRITE_ONLY) }
                    .build()
            }
            AsyncImage(
                model = req, contentDescription = contentDescription, contentScale = ContentScale.Crop, modifier = Modifier.size(size),
                onSuccess = {
                    failed = false
                    loaded = true
                    if (it.result.dataSource == DataSource.NETWORK) AvatarRefresh.fresh(model)
                },
                onError = { failed = true }
            )
        }
    }
}
