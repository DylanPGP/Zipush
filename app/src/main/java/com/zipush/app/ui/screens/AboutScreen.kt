package com.zipush.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.zipush.app.AppContainer
import com.zipush.app.R
import com.zipush.app.ui.AppCard
import com.zipush.app.ui.Avatar
import com.zipush.app.ui.Load
import com.zipush.app.ui.ScreenScaffold
import com.zipush.app.ui.SectionTitle
import com.zipush.app.ui.Support
import com.zipush.app.ui.describeError
import com.zipush.app.ui.openUrl
import com.zipush.app.ui.rememberLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun AboutScreen(c: AppContainer, nav: NavHostController) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    val creator = rememberLoader("creator") { JSONObject(c.api.call("GET", "/users/${Support.CREATOR_LOGIN}").body) }
    ScreenScaffold(title = stringResource(R.string.about_title), onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val j = (creator.state as? Load.Ok)?.value
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Avatar(null, Support.CREATOR_LOGIN, 64.dp, login = Support.CREATOR_LOGIN)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.about_created_by), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(j?.optString("name")?.takeIf { it.isNotBlank() && it != "null" } ?: Support.CREATOR_LOGIN, style = MaterialTheme.typography.titleLarge)
                        Text("@" + Support.CREATOR_LOGIN, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                j?.optString("bio")?.takeIf { it.isNotBlank() && it != "null" }?.let { Text(it, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(10.dp))
                Button(onClick = { openUrl(context, Support.CREATOR_URL) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.OpenInBrowser, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.about_open_github), Modifier.padding(start = 8.dp))
                }
                Text(stringResource(R.string.settings_version, version), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            SupportHero()

            SectionTitle(stringResource(R.string.about_stars))
            ProjectRepoCard(c)

            SectionTitle(stringResource(R.string.about_donate))
            val copiedMsg = stringResource(R.string.about_address_copied)
            com.zipush.app.ui.CoinCard(com.zipush.app.ui.Coin.Monero, Support.MONERO) { Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show() }
            com.zipush.app.ui.CoinCard(com.zipush.app.ui.Coin.Bitcoin, Support.BITCOIN) { Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show() }
            Text(stringResource(R.string.about_verify_address), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text(
                stringResource(R.string.about_thanks), Modifier.fillMaxWidth().padding(top = 4.dp),
                style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ProjectRepoCard(c: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val details = rememberLoader("project") { c.api.getRepo(Support.CREATOR_LOGIN, Support.PROJECT_REPO) }
    val starred = rememberLoader("project-star") { c.api.isStarred(Support.CREATOR_LOGIN, Support.PROJECT_REPO) }
    var changed by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    val isStarred = changed ?: (starred.value == true)
    AppCard {
        Text("${Support.CREATOR_LOGIN}/${Support.PROJECT_REPO}", style = MaterialTheme.typography.titleMedium)
        Text(Support.PROJECT_URL, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant)
        details.value?.let { r ->

            val delta = if (starred.value != null && changed != null && changed != starred.value) (if (changed == true) 1 else -1) else 0
            Text("★ ${r.stars + delta}", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                busy = true
                scope.launch {
                    try { c.api.setStarred(Support.CREATOR_LOGIN, Support.PROJECT_REPO, !isStarred); changed = !isStarred }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Toast.makeText(context, describeError(context, e), Toast.LENGTH_LONG).show() }
                    finally { busy = false }
                }
            }) {
                Icon(if (isStarred) Icons.Default.Star else Icons.Default.StarBorder, null, Modifier.size(18.dp))
                Text(stringResource(if (isStarred) R.string.repo_unstar else R.string.repo_star), Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = { openUrl(context, Support.PROJECT_URL) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.OpenInBrowser, null, Modifier.size(18.dp))
                Text(stringResource(R.string.open_on_github), Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun SupportHero() {
    val bg = MaterialTheme.colorScheme.primary
    val fg = MaterialTheme.colorScheme.onPrimary
    Column(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp)).background(bg).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Default.Favorite, null, tint = fg, modifier = Modifier.size(26.dp))
            Text(stringResource(R.string.about_support), style = MaterialTheme.typography.titleLarge, color = fg)
        }
        Text(stringResource(R.string.about_support_body), style = MaterialTheme.typography.bodyMedium, color = fg)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.zipush.app.ui.Tag("★ " + stringResource(R.string.about_stars), fg)
            com.zipush.app.ui.Tag(stringResource(R.string.about_donate), fg)
        }
    }
}
